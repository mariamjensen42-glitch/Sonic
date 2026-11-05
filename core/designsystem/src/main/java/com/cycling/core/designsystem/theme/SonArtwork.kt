package com.cycling.core.designsystem.theme

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.util.Size
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.palette.graphics.Palette
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * 封面取色结果：一颗种子色 + 一组动态色面用的封面颜色。
 *
 * 两者的用途不同，所以取法也不同：
 * - [seed] 只取一颗 —— 它要展开成整套 M3 配色，原始颜色无法保证对比度与色阶关系；
 * - [backdrop] 取的是**封面上真实存在**的几种颜色（色相彼此拉开），只用于动态色面。
 *   不能用配色方案里的 container 角色代替：`SonTonalScheme.Expressive` 会把
 *   secondary / tertiary 的色相旋转 45°~120°，那两档颜色不在封面上，铺成背景就会「不像封面」。
 */
@Immutable
data class SonArtworkColors(
    val seed: Color,
    /** 1~3 个封面颜色，色相尽量分散；没有可用 swatch 时为空，此时色面回退到种子色。 */
    val backdrop: List<Color>
)

/**
 * 封面取色，全部交给 `androidx.palette` 判断「哪些颜色是封面的主色/鲜明色/柔和色」。
 *
 * 这里刻意**不再自己设彩度门槛**：Palette 的 vibrant / muted / dominant 已经是对整张图
 * 统计后的结论，再拿 HCT 彩度筛一遍只会把淡封面（奶油、灰蓝、莫兰迪色）筛空 —— 筛空之后
 * 色面只能退回配色方案里的 container，那正是「背景是品牌紫而不是封面色」的来源。
 * 彩度不足由色面渲染统一抬高（见 `SonMeshGradient.palette` 的 MIN_ROLE_CHROMA），
 * 所以这里只要保证色相来自封面、彼此不重复。
 */
object ArtColorExtractor {

    /** 种子色最低彩度：低于它的封面接近灰阶，展开成配色前先把彩度抬到可用区间。 */
    private const val MIN_SEED_CHROMA = 12.0

    /** 两个色相至少差这么多度才算「封面上的另一种颜色」。 */
    private const val MIN_HUE_SEPARATION = 32.0

    /** 同色相补位时的最小明度差：铺到色面上要能看出是一深一浅，而不是重复色。 */
    private const val MIN_TONE_SEPARATION = 6.0

    /** 动态色面最多用几种封面颜色。与 `SonMeshGradient` 的三个角色对应。 */
    private const val BACKDROP_COLOR_COUNT = 3

    /** Palette 的量化档数：比默认的 16 多一点，色相才有得挑。 */
    private const val PALETTE_COLOR_COUNT = 24

    private const val COLOR_OPAQUE = 0xFF shl 24

    /** 一次 Palette 分析同时得到种子色与动态色面颜色，避免为同一张封面跑两遍。 */
    suspend fun colorsFromBitmap(bitmap: Bitmap): SonArtworkColors? =
        withContext(Dispatchers.Default) {
            val palette = Palette.from(bitmap)
                .maximumColorCount(PALETTE_COLOR_COUNT)
                .generate()

            val seed = seedOf(palette) ?: return@withContext null
            SonArtworkColors(seed = seed, backdrop = backdropOf(palette))
        }

    /**
     * 封面在 [grid]×[grid] 上的代表性颜色，行优先。
     *
     * 动态色面拿它当 4×4 控制点用：**保留封面的明暗与色相分布**，而不是只用 Palette 挑出的
     * 两三个 swatch —— 后者只会得到一团平滑渐变，看不出「这是那张封面糊开的」。
     *
     * 缩放本身就是盒式平均（一次 `createScaledBitmap` + 16 次取色），不碰 blur / RenderEffect，
     * 所以 API 30 上同样有效。
     */
    fun sampleGrid(bitmap: Bitmap, grid: Int = 4): List<Color> {
        if (grid < 2 || bitmap.width < grid || bitmap.height < grid) return emptyList()
        return runCatching {
            val scaled = Bitmap.createScaledBitmap(bitmap, grid, grid, true)
            val colors = ArrayList<Color>(grid * grid)
            for (y in 0 until grid) {
                for (x in 0 until grid) {
                    colors += Color(scaled.getPixel(x, y) or COLOR_OPAQUE)
                }
            }
            if (scaled !== bitmap) scaled.recycle()
            colors
        }.getOrDefault(emptyList())
    }

    /** 种子色按 CAM16 彩度挑最「有颜色」的那一档，保证展开出的方案有性格。 */
    private fun seedOf(palette: Palette): Color? {
        val candidates = listOfNotNull(
            palette.vibrantSwatch,
            palette.lightVibrantSwatch,
            palette.darkVibrantSwatch,
            palette.mutedSwatch,
            palette.lightMutedSwatch,
            palette.darkMutedSwatch,
            palette.dominantSwatch
        )
        val seed = candidates
            .map { Color(it.rgb or COLOR_OPAQUE) }
            .maxByOrNull { Hct.fromColor(it).chroma }
            ?: return null
        return seed.saturatedForScheme()
    }

    /**
     * 封面上实际存在的几种颜色：先取 Palette 给出的档位顺序，再挑色相彼此拉开的几档，
     * 单色封面用同色相不同明度的 swatch 补足。
     */
    private fun backdropOf(palette: Palette): List<Color> {
        val candidates = listOfNotNull(
            palette.vibrantSwatch,
            palette.dominantSwatch,
            palette.mutedSwatch,
            palette.darkVibrantSwatch,
            palette.lightVibrantSwatch,
            palette.lightMutedSwatch,
            palette.darkMutedSwatch
        ).map { Hct.fromColor(Color(it.rgb or COLOR_OPAQUE)) }
            .distinctBy { it.hue.roundToInt() to it.tone.roundToInt() }
        if (candidates.isEmpty()) return emptyList()

        val picked = mutableListOf<Hct>()
        for (hct in candidates) {
            if (picked.size == BACKDROP_COLOR_COUNT) break
            if (picked.all { hueDistance(it.hue, hct.hue) >= MIN_HUE_SEPARATION }) picked += hct
        }
        // 色相被占满的单色封面：用同色相、明度差得开的档位补足，避免色面只剩一个角色
        for (hct in candidates) {
            if (picked.size == BACKDROP_COLOR_COUNT) break
            if (picked.none { abs(it.tone - hct.tone) < MIN_TONE_SEPARATION }) picked += hct
        }

        return picked.map { it.toColor() }
    }

    /**
     * 把种子色整理成「能撑起一套配色」的状态。
     *
     * 两件事：彩度抬到 [MIN_SEED_CHROMA]，以及**彩度低于灰封面阈值时把色相换成品牌色相** ——
     * 纯灰 / 纯白封面的 CAM16 hue 只是噪声，抬了彩度就会冒出一个跟封面无关的颜色。
     * 阈值与 `SonTonalScheme` 共用同一个常量，所以整理过的种子一定会保留（或被明确换成）方案色相。
     */
    private fun Color.saturatedForScheme(): Color {
        val hct = Hct.fromColor(this)
        val hue = if (hct.chroma < SonTonalScheme.GRAYSCALE_CHROMA_THRESHOLD) {
            Hct.fromColor(SonicSeed).hue
        } else {
            hct.hue
        }
        val chroma = hct.chroma.coerceAtLeast(MIN_SEED_CHROMA)
        if (hue == hct.hue && chroma == hct.chroma) return this
        return Hct.from(hue, chroma, hct.tone).toColor()
    }

    /** 色相是环形的，0° 与 350° 只差 10°。 */
    private fun hueDistance(left: Double, right: Double): Double {
        val distance = abs(left - right) % 360.0
        return if (distance > 180.0) 360.0 - distance else distance
    }
}

/**
 * 封面位图读取：动态取色与桌面小组件共用同一条路径。
 *
 * `Song.albumArt` 是 MediaStore 的 albums 行（`content://media/external/audio/albums/<id>`），
 * 直接 `openInputStream` 会抛 `no such column: _data`（见 `MediaStoreBitmapLoader`），
 * 必须借一首该专辑的曲目走 `ContentResolver.loadThumbnail` —— 这也正是通知栏和小组件
 * 唯一能拿到封面的方式。再不行才退到按图片流读，最后退到音频文件里的内嵌封面。
 *
 * 只读缩略图：取色需要的是「封面上有哪些颜色」，不是原图分辨率，256px 足够且省内存
 * （原图 3000px 解码成 ARGB_8888 要 36 MB，切歌时白付这笔开销）。
 */
object CoverArtworkLoader {

    /** 缩略图边长（像素）。取色与小组件都用它。 */
    const val DEFAULT_SIZE_PX = 256

    /**
     * 依次尝试：albums 行 → 曲目缩略图 / 直接读 URI → 音频文件里的内嵌封面。
     * 全部失败返回 null。
     */
    fun load(
        context: Context,
        albumArt: String?,
        filePath: String? = null,
        sizePx: Int = DEFAULT_SIZE_PX
    ): Bitmap? {
        if (!albumArt.isNullOrBlank()) {
            loadFromUri(context, Uri.parse(albumArt), sizePx)?.let { return it }
        }
        return filePath?.let { loadEmbeddedArtwork(it, sizePx) }
    }

    private fun loadFromUri(context: Context, uri: Uri, sizePx: Int): Bitmap? {
        val resolver = context.contentResolver
        val thumbnailSource = albumArtThumbnailSource(context, uri) ?: uri
        runCatching {
            resolver.loadThumbnail(thumbnailSource, Size(sizePx, sizePx), null)
        }.onFailure {
            Timber.d(it, "CoverArtworkLoader: 缩略图失败，改按图片流读 %s", uri)
        }.getOrNull()?.let { return it }

        // 按图片流读时必须自己降采样：`decodeStream` 不设 `inSampleSize` 会把原图整幅解码成
        // ARGB_8888 —— 一张 3000×3000 的封面就是 36 MB，而这里只需要 256px 的取色样本。
        return runCatching { decodeSampled(resolver, uri, sizePx) }.onFailure {
            Timber.w(it, "CoverArtworkLoader: 封面读取失败 %s", uri)
        }.getOrNull()
    }

    /** 先解边界拿原始尺寸，再按 [sizePx] 折算出 `inSampleSize`（只能是 2 的幂）。 */
    private fun decodeSampled(
        resolver: ContentResolver,
        uri: Uri,
        sizePx: Int
    ): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val longestSide = maxOf(bounds.outWidth, bounds.outHeight)
        if (longestSide <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeFor(longestSide, sizePx)
        }
        return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }

    /**
     * albums 行本身不是媒体行，只能拿一首属于它的曲目去要缩略图；
     * 其它封面（播放列表、歌手图等）原样请求即可。
     */
    private fun albumArtThumbnailSource(context: Context, uri: Uri): Uri? {
        if (uri.scheme != "content") return null
        if (!uri.toString().startsWith("${MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI}/")) return null
        val albumId = runCatching { ContentUris.parseId(uri) }.getOrNull() ?: return null

        return runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Media._ID),
                "${MediaStore.Audio.Media.ALBUM_ID} = ?",
                arrayOf(albumId.toString()),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        cursor.getLong(0)
                    )
                } else {
                    null
                }
            }
        }.onFailure {
            Timber.w(it, "CoverArtworkLoader: 查专辑曲目失败 %s", uri)
        }.getOrNull()
    }

    /** MediaStore 读不到封面时（文件在库外、封面只在标签里）读内嵌图，按目标尺寸降采样。 */
    private fun loadEmbeddedArtwork(filePath: String, sizePx: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(filePath)
            val data = retriever.embeddedPicture ?: return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
            val longestSide = maxOf(bounds.outWidth, bounds.outHeight)
            BitmapFactory.decodeByteArray(
                data,
                0,
                data.size,
                BitmapFactory.Options().apply { inSampleSize = sampleSizeFor(longestSide, sizePx) }
            )
        } catch (e: Exception) {
            Timber.w(e, "CoverArtworkLoader: 读取内嵌封面失败 %s", filePath)
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * 让解码结果落在 [targetSizePx] 的两倍以内。
     *
     * `inSampleSize` 只能是 2 的幂，所以取「再折半一次仍然不小于目标两倍」的最大档：
     * 留一倍余量是为了取色时还有足够像素做 Palette 统计，同时避免比目标大四倍的浪费。
     */
    private fun sampleSizeFor(longestSide: Int, targetSizePx: Int): Int {
        var sample = 1
        while (longestSide / (sample * 2) >= targetSizePx * 2) sample *= 2
        return sample
    }
}
