package com.cycling.core.designsystem.theme

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.palette.graphics.Palette
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * 系统壁纸的取色与模糊，进程内缓存。
 *
 * 与 `WallpaperTint.kt` 的分工：那个文件只负责「什么时候读壁纸、结果怎么下发到组合里」，
 * 这里是**纯 Android 侧的一次性计算**（解码 → Palette → 模糊 → 预混），不含任何 Compose
 * 运行时。分开的理由和 `SonMeshGradient` / `SonColorField` 一样：这部分逻辑不该为了测一次
 * 像素运算就起一个 Activity。
 *
 * 全部方法都在 IO 线程被调用（`rememberWallpaperTheme` 的 `produceState`），但缓存的读也可能
 * 来自主线程重读，所以入口统一 `@Synchronized`。
 */
internal object WallpaperStore {

    /** 取色源图宽度：Palette 只需要色相分布，512 已经远超需要。 */
    private const val SAMPLE_WIDTH = 512

    /** 模糊层宽度。放大到全屏由 GPU 双线性完成，120 已经看不出像素块。 */
    private const val BLUR_WIDTH = 120

    /** 盒式模糊半径（在 [BLUR_WIDTH] 尺度上），三遍后接近高斯。 */
    private const val BLUR_RADIUS = 4

    /**
     * 壁纸与 surface 的混合比例。
     *
     * 不混合直接铺会把整页对比度交给用户的壁纸：深色壁纸配浅色主题时黑字全糊。
     * 混到接近 surface 之后，文字对比度由主题自己保证，壁纸只剩色相与构图。
     *
     * 混合目标是**近似的** surface，不是 `MaterialTheme.colorScheme.surface`：这一层在
     * `SonicTheme` 里比配色方案更早算出来（配色方案本身还要靠壁纸种子），去读主题会成环。
     * 两档取值贴近 `SonTonalScheme` 的 tone 6 / tone 98，差个一两度在这个模糊尺度上看不出来。
     */
    private val SURFACE_DARK = Color(0xFF101014)
    private val SURFACE_LIGHT = Color(0xFFFDFBFE)
    private const val DARK_MIX = 0.56f
    private const val LIGHT_MIX = 0.46f

    private const val OPAQUE = 0xFF shl 24

    /** 拿不到壁纸位图时（Android 13 起）用系统给的壁纸配色铺一块色面。 */
    private const val FALLBACK_COLOR_COUNT = 3

    /**
     * 一张壁纸的取色结果。
     *
     * [bitmap] 只在 Android 12 及以下（或授予了全盘权限）拿得到 —— 13 起 `getDrawable()` 只返回
     * 系统默认图，14 起直接抛 `SecurityException`，见 `WallpaperManager` 的官方注解。拿不到时
     * 只剩 [colors]（`getWallpaperColors` 的主 / 次 / 第三色，Monet 用的也是它），材质层改用
     * 这几颗颜色铺一块模糊色面。
     */
    class Snapshot(
        val id: Int,
        val seed: Color,
        val colors: List<Color>,
        val bitmap: Bitmap?
    )

    @Volatile
    private var snapshot: Snapshot? = null

    @Volatile
    private var blurredKey: String? = null

    @Volatile
    private var blurred: ImageBitmap? = null

    @Synchronized
    fun load(context: Context): Snapshot? {
        val manager = WallpaperManager.getInstance(context)
        val id = runCatching { manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM) }
            .getOrDefault(-1)
        snapshot?.let { if (it.id == id) return it }

        // 位图只在 Android 12 及以下有意义：13 起 `getDrawable()` 返回的是**系统默认壁纸**，
        // 14 起直接抛 SecurityException（`WallpaperManager.getDrawable` 的官方注解）。
        // 13+ 拿它当用户的壁纸铺底，等于给所有人看同一张系统图，比没有还糟。
        val bitmap = if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) {
            runCatching { manager.drawable }.getOrNull()
                ?.takeIf { it.intrinsicWidth > 0 }
                ?.let(::renderToBitmap)
        } else {
            null
        }
        val bitmapColors = bitmap?.let(::paletteColors)
        // 13+ 上这一步才是真的：getWallpaperColors 不要权限，返回系统算好的主 / 次 / 第三色。
        val systemColors = runCatching { manager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }
            .getOrNull()
            ?.let(::colorsOf)

        val colors = bitmapColors?.takeIf { it.isNotEmpty() }
            ?: systemColors?.takeIf { it.isNotEmpty() }
            ?: return null
        // 有位图就用 Palette 挑出的第一颗（彩度最高），否则用系统主色 —— 两者都是壁纸的颜色。
        val seed = colors.first()
        val previous = snapshot
        return Snapshot(id = id, seed = seed, colors = colors, bitmap = bitmap)
            .also {
                // 换壁纸时旧源图（最长边 512 的 ARGB_8888）等 GC 太慢，主动回收原生内存；
                // 模糊产物是另一张图，仍然可以继续被绘制，不要碰。
                previous?.bitmap?.takeIf { old -> old !== bitmap }?.recycle()
                snapshot = it
            }
    }

    /**
     * 模糊 + 预混。缓存键带上明暗：同一张壁纸在日/夜两套 surface 下混出来的不是同一张图。
     *
     * 两条路径产出的东西形状一样（[BLUR_WIDTH] 宽的小图），所以上层不用关心是哪条：
     * - 有位图：缩样 → 盒式模糊；
     * - 没有位图：用壁纸配色铺一块对角渐变色面 → 再模糊（Android 13+ 走这条）。
     */
    @Synchronized
    fun blurred(snapshot: Snapshot, dark: Boolean): ImageBitmap? {
        val key = "${snapshot.id}-$dark"
        blurred?.let { if (blurredKey == key) return it }

        val source = snapshot.bitmap
        val (pixels, width, height) = if (source != null) {
            blurredWallpaper(source)
        } else {
            wallpaperColorField(snapshot.colors)
        }

        mixWith(
            pixels = pixels,
            over = if (dark) SURFACE_DARK else SURFACE_LIGHT,
            alpha = if (dark) DARK_MIX else LIGHT_MIX
        )

        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        output.setPixels(pixels, 0, width, 0, 0, width, height)
        return output.asImageBitmap().also {
            blurred = it
            blurredKey = key
        }
    }

    /** 位图路线：缩到 [BLUR_WIDTH] 宽再模糊，返回像素与尺寸。 */
    private fun blurredWallpaper(source: Bitmap): Triple<IntArray, Int, Int> {
        val width = min(BLUR_WIDTH, source.width)
        val height = max((source.height.toFloat() * width / source.width).roundToInt(), 1)
        val scaled = Bitmap.createScaledBitmap(source, width, height, true)
        val pixels = IntArray(width * height)
        scaled.getPixels(pixels, 0, width, 0, 0, width, height)
        if (scaled !== source) scaled.recycle()
        boxBlur(pixels, width, height, BLUR_RADIUS)
        return Triple(pixels, width, height)
    }

    /**
     * 没有位图时的色面：三颗壁纸颜色按对角铺开，再模糊。
     *
     * 不是「假装这是壁纸」，而是「壁纸的配色糊开」—— 在 13+ 上这是唯一拿得到的信息，
     * 也足够让材质层带上和壁纸一致的颜色。
     */
    private fun wallpaperColorField(colors: List<Color>): Triple<IntArray, Int, Int> {
        val width = BLUR_WIDTH
        val height = (BLUR_WIDTH * 16 / 9f).roundToInt()
        val stops = colors.take(FALLBACK_COLOR_COUNT).ifEmpty { listOf(SURFACE_DARK) }
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                // 0..1 的对角进度：左上第一颗、右下最后一颗，中间线性插入。
                val progress = (x.toFloat() / width) * 0.6f + (y.toFloat() / height) * 0.4f
                val scaled = progress * (stops.size - 1)
                val index = scaled.toInt().coerceIn(0, stops.lastIndex)
                val left = stops[index]
                val right = stops[(index + 1).coerceAtMost(stops.lastIndex)]
                val fraction = scaled - index
                val red = lerpChannel(left.red, right.red, fraction)
                val green = lerpChannel(left.green, right.green, fraction)
                val blue = lerpChannel(left.blue, right.blue, fraction)
                pixels[y * width + x] = OPAQUE or (red shl 16) or (green shl 8) or blue
            }
        }
        boxBlur(pixels, width, height, BLUR_RADIUS)
        return Triple(pixels, width, height)
    }

    private fun lerpChannel(left: Float, right: Float, fraction: Float): Int =
        ((left * (1f - fraction) + right * fraction) * 255f).roundToInt().coerceIn(0, 255)

    /** 壁纸整幅缩到 [SAMPLE_WIDTH] 宽的位图；画布本身完成缩放，不额外留一份原图。 */
    private fun renderToBitmap(drawable: Drawable): Bitmap? = runCatching {
        val intrinsicWidth = drawable.intrinsicWidth.takeIf { it > 0 } ?: SAMPLE_WIDTH
        val intrinsicHeight = drawable.intrinsicHeight.takeIf { it > 0 } ?: SAMPLE_WIDTH
        val targetWidth = min(SAMPLE_WIDTH, intrinsicWidth)
        val targetHeight = max(
            (intrinsicHeight.toFloat() * targetWidth / intrinsicWidth).roundToInt(),
            1
        )
        Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888).also { bitmap ->
            drawable.setBounds(0, 0, targetWidth, targetHeight)
            drawable.draw(Canvas(bitmap))
        }
    }.getOrNull()

    /** 壁纸位图的颜色，彩度最高的那颗排第一；Palette 一个 swatch 都给不出时返回空。 */
    private fun paletteColors(bitmap: Bitmap): List<Color> {
        val palette = Palette.from(bitmap).maximumColorCount(24).generate()
        val swatches = listOfNotNull(
            palette.vibrantSwatch,
            palette.lightVibrantSwatch,
            palette.darkVibrantSwatch,
            palette.mutedSwatch,
            palette.dominantSwatch
        )
        return swatches.map { Color(it.rgb or OPAQUE) }.distinct()
    }

    /**
     * 系统算好的壁纸配色（13/14 上这是唯一还能拿到的壁纸信息）。
     *
     * 注意返回的是 **`android.graphics.Color`**（框架里那个值类），不是 Compose 的 `Color`，也不是
     * 打包的 int —— `WallpaperColors.getPrimaryColor()` 从 API 27 起就是这个签名（30 / 37 的
     * android.jar 都核对过）。取 ARGB 要走它的实例方法 `toArgb()`，该方法在 API 30 上就有。
     */
    private fun colorsOf(colors: WallpaperColors): List<Color> =
        listOfNotNull(colors.primaryColor, colors.secondaryColor, colors.tertiaryColor)
            .map { Color(it.toArgb() or OPAQUE) }
            .distinct()

    /** 三遍盒式模糊 ≈ 高斯。半径按 [BLUR_WIDTH] 尺度算，所以小图上很快。 */
    private fun boxBlur(pixels: IntArray, width: Int, height: Int, radius: Int) {
        val scratch = IntArray(pixels.size)
        repeat(3) {
            blurPass(pixels, scratch, width, height, radius, horizontal = true)
            blurPass(scratch, pixels, width, height, radius, horizontal = false)
        }
    }

    private fun blurPass(
        source: IntArray,
        target: IntArray,
        width: Int,
        height: Int,
        radius: Int,
        horizontal: Boolean
    ) {
        val lineLength = if (horizontal) width else height
        val lines = if (horizontal) height else width
        val stride = if (horizontal) 1 else width
        val lineStep = if (horizontal) width else 1
        val window = radius * 2 + 1
        for (line in 0 until lines) {
            val base = line * lineStep
            var sumA = 0
            var sumR = 0
            var sumG = 0
            var sumB = 0

            fun indexOf(position: Int): Int = base + position.coerceIn(0, lineLength - 1) * stride

            for (offset in -radius..radius) {
                val color = source[indexOf(offset)]
                sumA += color ushr 24 and 0xFF
                sumR += color ushr 16 and 0xFF
                sumG += color ushr 8 and 0xFF
                sumB += color and 0xFF
            }
            for (position in 0 until lineLength) {
                target[indexOf(position)] = ((sumA / window) shl 24) or
                    ((sumR / window) shl 16) or
                    ((sumG / window) shl 8) or
                    (sumB / window)
                val outgoing = source[indexOf(position - radius)]
                val incoming = source[indexOf(position + radius + 1)]
                sumA += (incoming ushr 24 and 0xFF) - (outgoing ushr 24 and 0xFF)
                sumR += (incoming ushr 16 and 0xFF) - (outgoing ushr 16 and 0xFF)
                sumG += (incoming ushr 8 and 0xFF) - (outgoing ushr 8 and 0xFF)
                sumB += (incoming and 0xFF) - (outgoing and 0xFF)
            }
        }
    }

    /** 把 [pixels] 按 [alpha] 混到 [over] 上（sRGB 逐通道，与 `Color.compositeOver` 同一套）。 */
    private fun mixWith(pixels: IntArray, over: Color, alpha: Float) {
        val a = alpha.coerceIn(0f, 1f)
        val overR = over.red * 255f
        val overG = over.green * 255f
        val overB = over.blue * 255f
        for (i in pixels.indices) {
            val color = pixels[i]
            val r = ((color ushr 16 and 0xFF) * (1f - a) + overR * a).roundToInt().coerceIn(0, 255)
            val g = ((color ushr 8 and 0xFF) * (1f - a) + overG * a).roundToInt().coerceIn(0, 255)
            val b = ((color and 0xFF) * (1f - a) + overB * a).roundToInt().coerceIn(0, 255)
            pixels[i] = OPAQUE or (r shl 16) or (g shl 8) or b
        }
    }
}

/**
 * 系统壁纸派生的主题输入：一颗种子色 + 一张铺底用的模糊壁纸。
 *
 * 对应 Salt Player 的两个 Pro 功能：
 * - **主题系统壁纸染色**：只用 [seed] —— 把它交给 `SonTonalScheme` 重新展开整套配色，
 *   所以低版本也有、色阶关系与品牌色路径一致；
 * - **Salt UI 材质**：还要 [artwork] —— 模糊过、并按当前 surface 预混过的壁纸，
 *   页面底色转半透明压在它上面。
 *
 * 具体的解码 / 取色 / 模糊在 [WallpaperStore]（`WallpaperSource.kt`），这里只负责
 * 「什么时候读、读到的东西怎么下发到组合里」。
 */
@Immutable
data class SonWallpaperTheme(
    val seed: Color? = null,
    val artwork: ImageBitmap? = null,
    /** 由 [seed] 展开的配色方案。在 IO 线程算好，`SonicTheme` 直接取用。 */
    val scheme: ColorScheme? = null
)

/**
 * 壁纸材质是否真的生效。
 *
 * 与「用户打开了材质开关」不是一回事：读不到壁纸（部分 OEM 的锁屏壁纸、系统返回空 drawable）
 * 时 [LocalSonWallpaperTheme] 里没有 artwork，此时如果仍把页面底色改成半透明，露出来的就是
 * 窗口背景那种死黑 —— 所以材质只在有图时才算数。
 */
val LocalSonMaterialEnabled = compositionLocalOf { false }

/** 当前壁纸派生的主题输入。没有开任何壁纸相关开关时是空对象。 */
val LocalSonWallpaperTheme = compositionLocalOf { SonWallpaperTheme() }

/** 壁纸重读的触发条件。`produceState` 的 key 用单个对象，避免多 key 重载在版本之间差异。 */
private data class WallpaperKey(
    val active: Boolean,
    val material: Boolean,
    val darkTheme: Boolean,
    val resumeToken: Int
)

/**
 * 取壁纸的种子色与模糊底图。
 *
 * 只在 [tint] / [material] 至少开一个时才碰 `WallpaperManager`；两者都关就是一次零成本的空返回。
 * 解码、Palette、模糊全在 IO 线程，缓存按 `getWallpaperId(FLAG_SYSTEM)` 命中 —— 换壁纸之后
 * 第一次回到前台才会重算，日常切页不付这笔钱。
 */
@Composable
fun rememberWallpaperTheme(
    tint: Boolean,
    material: Boolean,
    darkTheme: Boolean
): SonWallpaperTheme {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // 换壁纸不是我们能收到的事件：`ACTION_WALLPAPER_CHANGED` 对第三方应用已经不再广播，
    // 而 `addOnColorsChangedListener` 的参数在 24~34 之间改过可空性，硬接会在某些 SDK 上编译不过。
    // 每次回到前台对一次 wallpaperId 最省事，也足够及时。
    var resumeToken by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeToken++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val active = tint || material
    val state by produceState(
        initialValue = SonWallpaperTheme(),
        // 单个复合 key：这些值任一变化才重读壁纸，其余重组不碰 WallpaperManager。
        key1 = WallpaperKey(active, material, darkTheme, resumeToken)
    ) {
        if (!active) {
            value = SonWallpaperTheme()
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            val snapshot = runCatching { WallpaperStore.load(context) }
                .onFailure { Timber.w(it, "壁纸读取失败") }
                .getOrNull()
                ?: return@withContext SonWallpaperTheme()
            SonWallpaperTheme(
                seed = snapshot.seed,
                artwork = if (material) {
                    WallpaperStore.blurred(snapshot, darkTheme)
                } else {
                    null
                },
                // 展开配色要做上千次 CAM16 迭代，必须留在这条 IO 路径上：
                // 丢回组合里算，等于每次深色切换 / 壁纸重读都让主线程卡一下。
                scheme = if (tint) SonWallpaperSchemes.of(snapshot.seed, darkTheme) else null
            )
        }
    }
    return state
}

/**
 * 壁纸层：铺满整屏的模糊壁纸，压在页面内容之下。
 *
 * 只在 [LocalSonMaterialEnabled] 为真时画（页面底色此时是半透明的），否则什么都不做 ——
 * 调用方可以无条件把它放进根布局。
 */
@Composable
fun SonWallpaperBackdrop(modifier: Modifier = Modifier) {
    if (!LocalSonMaterialEnabled.current) return
    val artwork = LocalSonWallpaperTheme.current.artwork ?: return
    Image(
        bitmap = artwork,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier.fillMaxSize()
    )
}
