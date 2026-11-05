package com.cycling.core.designsystem.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.cycling.core.designsystem.apple.AppleColors
import com.cycling.core.designsystem.apple.LocalAppleColors
import com.cycling.core.designsystem.apple.withWallpaperMaterial
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * Sonic 的唯一主题入口，完全基于 Material 3 Expressive。
 *
 * 配色来源按优先级解析：
 * 1. [colorScheme] —— 调用方显式给出的方案（**特例**，正常页面不要传）
 * 2. 系统壁纸染色（[wallpaperTint]，Salt 的「主题系统壁纸染色」）—— 取壁纸主色当种子，
 *    交给 [SonTonalScheme] 重新展开；低版本也有，且色阶关系与品牌色路径一致
 * 3. 系统动态取色（Android 12+，[dynamicColor] 默认开启）
 * 4. [SonicSeed] 品牌种子色（低版本或以上都不可用）
 *
 * 四条路径最终都收敛到同一套色调映射（[SonTonalScheme]），因此任意来源下
 * 对比度、色阶关系与色相协调度都保持一致。
 *
 * 封面**不参与**配色：它只通过 [backdropColors] 影响播放页 / 歌词页的动态色面。
 * 早先按封面种子色重建整套方案的做法已移除 —— 换歌时全应用重新着色既没有意义，
 * 也要为每次切歌白跑一遍上千次的 CAM16 迭代。
 *
 * [wallpaperMaterial]（Salt 的「Salt UI 材质」）不改变色相，只做两件事：
 * 经 [LocalSonWallpaperTheme] 下发一张模糊壁纸供根布局铺底，并把 Apple 色板的
 * `pageBackground` 换成半透明。读不到壁纸时它自动失效（[LocalSonMaterialEnabled] 为 false），
 * 否则半透明底色下面只会露出窗口背景。
 *
 * 注意：由种子色生成方案要做上千次颜色空间迭代，调用方应放在后台线程完成
 * （[SonBrandSchemes] 已做进程级缓存与预热），不要把裸种子色直接丢进来。
 */
@Composable
fun SonicTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    colorScheme: ColorScheme? = null,
    wallpaperTint: Boolean = false,
    wallpaperMaterial: Boolean = false,
    backdropColors: List<Color> = emptyList(),
    /** 封面的 4×4 采样，让动态色面带上封面的明暗与构图；空则只用 [backdropColors] 的色相。 */
    backdropArtwork: List<Color> = emptyList(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val wallpaper = rememberWallpaperTheme(
        tint = wallpaperTint,
        material = wallpaperMaterial,
        darkTheme = darkTheme
    )
    val resolved: ColorScheme = remember(context, darkTheme, dynamicColor, colorScheme, wallpaper.scheme) {
        colorScheme ?: resolveColorScheme(
            context = context,
            darkTheme = darkTheme,
            dynamicColor = dynamicColor,
            wallpaperScheme = wallpaper.scheme
        )
    }

    val materialActive = wallpaperMaterial && wallpaper.artwork != null
    val appleColors = remember(darkTheme, materialActive) {
        val base = if (darkTheme) AppleColors.Dark else AppleColors.Light
        if (materialActive) base.withWallpaperMaterial() else base
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            // 不直接 `view.context as Activity`：Compose 可能挂在 ContextThemeWrapper、
            // Dialog 的窗口或测试宿主下，强转会 ClassCastException 把整页带崩。
            val window = view.context.findActivity()?.window ?: return@SideEffect
            window.isNavigationBarContrastEnforced = false
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(
        LocalSonExtendedColors provides if (darkTheme) SonDarkExtendedColors else SonLightExtendedColors,
        LocalSonBackdropColors provides backdropColors,
        LocalSonBackdropArtwork provides backdropArtwork,
        LocalSonWallpaperTheme provides wallpaper,
        LocalSonMaterialEnabled provides materialActive,
        // Apple 色板也要在这里落地：`Modifier.styleable` 里解析 Style 时没有 @Composable
        // 上下文，`AppleTheme.colors` 取不到，只能读这个 local（见 apple/AppleStyles.kt）。
        // SonicTheme 是应用唯一的主题根（MainActivity 直接包住 MainScreen），所以放这里就够。
        LocalAppleColors provides appleColors
    ) {
        MaterialExpressiveTheme(
            colorScheme = resolved,
            motionScheme = SonicMotionScheme,
            shapes = SonShapes,
            typography = SonTypography,
            content = content
        )
    }
}

/**
 * 全应用共用的 MotionScheme。
 *
 * `MotionScheme.expressive()` 每次调用都返回新实例；写在 `MaterialExpressiveTheme(...)` 的
 * 实参位置，等于每次重组都换一个 `LocalMotionScheme` 的值 —— 所有读它的组件（Material 组件的
 * 展开 / 折叠、页面的 `fastSpatialSpec()`）都会因为值变了而失效。提到顶层只构造一次。
 */
private val SonicMotionScheme: MotionScheme = MotionScheme.expressive()

/** 主题层的后台计算作用域：进程级、不随组合销毁。 */
private val ThemeWorkScope: CoroutineScope by lazy {
    CoroutineScope(SupervisorJob() + Dispatchers.Default)
}

/**
 * 解析最终配色方案。
 *
 * 壁纸染色优先于系统动态取色：本项目的 `SonTonalScheme` 要控制 secondary / tertiary 的
 * 色相旋转，系统给的那 5 个色相满足不了（见 `SonTonalScheme.Expressive`）。壁纸读不到时才回落到
 * Android 12+ 的系统动态取色，再不行用品牌色。
 */
private fun resolveColorScheme(
    context: Context,
    darkTheme: Boolean,
    dynamicColor: Boolean,
    wallpaperScheme: ColorScheme?
): ColorScheme = when {
    wallpaperScheme != null -> wallpaperScheme

    dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)

    else -> if (darkTheme) SonBrandSchemes.dark() else SonBrandSchemes.light()
}

/** 从任意 Context 往上找到宿主 Activity；找不到（测试宿主 / 已销毁）返回 null。 */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * 「最近一颗种子」的方案缓存：日 / 夜各存一格。
 *
 * 展开一次方案要做上千次 CAM16 迭代，而壁纸在进程里只可能变一次两次 —— 用不着 LRU，
 * 但**必须**缓存。早先品牌色与壁纸色各写了一份一模一样的缓存逻辑（四份字段、两套
 * if），现在两边共用这一个实现，差异只剩「种子从哪来」。
 *
 * `@Synchronized`：`SonBrandSchemes.prewarm()` 在后台线程写，主线程同时可能在读。
 */
private class ColorSchemeCache {

    private var lightSeed: Color? = null
    private var darkSeed: Color? = null
    private var lightScheme: ColorScheme? = null
    private var darkScheme: ColorScheme? = null

    @Synchronized
    fun of(seed: Color, darkTheme: Boolean): ColorScheme {
        if (darkTheme) {
            if (darkSeed != seed || darkScheme == null) {
                darkScheme = sonColorSchemeOf(seed, darkTheme = true)
                darkSeed = seed
            }
            return darkScheme!!
        }
        if (lightSeed != seed || lightScheme == null) {
            lightScheme = sonColorSchemeOf(seed, darkTheme = false)
            lightSeed = seed
        }
        return lightScheme!!
    }
}

/**
 * 壁纸种子色展开出的两套方案。
 *
 * 壁纸在进程里只可能变一次两次，用不着 LRU；但**必须**缓存 —— `SonTonalScheme.from` +
 * `toDarkColorScheme` / `toLightColorScheme` 是上千次 CAM16 迭代，而 `SonicTheme` 每次深色模式
 * 切换、每次壁纸重读都会重新进 `remember`，不缓存就等于每回合都在主线程上重算一遍。
 */
object SonWallpaperSchemes {

    private val cache = ColorSchemeCache()

    fun of(seed: Color, darkTheme: Boolean): ColorScheme = cache.of(seed, darkTheme)
}

/**
 * 品牌种子色展开的日 / 夜两套方案，进程级缓存。
 *
 * 展开一次要做上千次 CAM16 迭代（见 [Hct]），所以 [sonColorSchemeOf] 的注释写明
 * 「请勿在主线程调用」。但冷启动首帧必然走到这条路径：Android 12 以下的机器、
 * 或系统没提供动态取色时，[SonicTheme] 只能回落到品牌色 —— 于是这条"别在主线程调用"
 * 的路径恰恰每次冷启动都在主线程上跑一遍。
 *
 * 这里把它拆成两步：
 * - [prewarm]：`Application.onCreate` 里在后台线程先把两套都算好（约在首帧之前几十毫秒）；
 * - [light] / [dark]：首帧取用。预热没赶上就当场算一次并缓存 —— 行为与改造前一致，
 *   不会更慢，只是不再每次冷启动都重复付这笔钱。
 */
object SonBrandSchemes {

    private val cache = ColorSchemeCache()

    private val prewarmed = AtomicBoolean(false)

    fun light(): ColorScheme = cache.of(SonicSeed, darkTheme = false)

    fun dark(): ColorScheme = cache.of(SonicSeed, darkTheme = true)

    /**
     * 幂等：把两套方案算在后台线程上，供首帧直接命中。
     *
     * 作用域是进程级的 [ThemeWorkScope]，不再每次调用 new 一个（早先那种写法每调一次就漏
     * 一个永不取消的 `SupervisorJob` 与线程池引用）。
     */
    fun prewarm() {
        if (!prewarmed.compareAndSet(false, true)) return
        ThemeWorkScope.launch {
            runCatching {
                light()
                dark()
            }.onFailure { Timber.w(it, "SonBrandSchemes: prewarm failed") }
        }
    }
}

/** 由任意种子色直接得到一个配色方案。生成开销较大，请勿在主线程调用。 */
fun sonColorSchemeOf(seed: Color, darkTheme: Boolean): ColorScheme =
    SonTonalScheme.from(seed, SonSchemeStyle.Expressive)
        .let { if (darkTheme) it.toDarkColorScheme() else it.toLightColorScheme() }

/**
 * Sonic 品牌种子色。所有静态配色（无动态取色、无封面取色）都由它派生，
 * 因此主题里不存在"手写死"的调色板 —— 只有这一颗种子。
 */
val SonicSeed: Color = Color(0xFF6C4DFF)

/**
 * Material 3 色彩角色之外的补充语义色。
 * 只收那些官方角色确实无法表达、且业务反复需要的东西；
 * 其余一律走 [androidx.compose.material3.MaterialTheme.colorScheme]。
 */
@Immutable
data class SonExtendedColors(
    /** 封面缺失时的占位底色。 */
    val artworkPlaceholder: Color,
    /** 占位底色之上的图标/文字色。 */
    val onArtworkPlaceholder: Color,
    /** 封面之上的内容色（标题、控制按钮）。仅用于真正压在封面图上的内容。 */
    val onArtwork: Color,
    /**
     * 封面底部叠色。作用是在封面图上压出一条足够暗的底，保证 [onArtwork]（白字）
     * 在任意封面图上都可读 —— 因此**两种主题下都必须是深色**，不能跟随页面明暗。
     */
    val artworkScrim: Color,
    /** 歌词当前行高亮。 */
    val lyricsActive: Color,
    /** 歌词非当前行。 */
    val lyricsInactive: Color,
    /** 波形/振幅图形。 */
    val waveform: Color,
    /** 波形已播放部分。 */
    val waveformActive: Color,
    /**
     * 小金标的金色渐变（起 → 止）。
     *
     * 压在封面图上，两种主题下都必须是这一种金色 —— 它表达的是「这枚标志长什么样」，
     * 不是页面的语义层级，所以不参与主题推导。
     */
    val hiResBadgeGold: Color,
    val hiResBadgeGoldDeep: Color,
    /** 无线小金标的银色渐变（起 → 止）。 */
    val hiResBadgeSilver: Color,
    val hiResBadgeSilverDeep: Color,
    /** 小金标之上的文字色。 */
    val onHiResBadge: Color
)

internal val SonDarkExtendedColors = SonExtendedColors(
    artworkPlaceholder = Color(0xFF2B2930),
    onArtworkPlaceholder = Color(0xFF938F99),
    onArtwork = Color(0xFFFFFFFF),
    artworkScrim = Color(0xFF141218),
    lyricsActive = Color(0xFFFFFFFF),
    lyricsInactive = Color(0xFF938F99),
    waveform = Color(0xFF49454F),
    waveformActive = Color(0xFFD0BCFF),
    hiResBadgeGold = Color(0xFFFFD75E),
    hiResBadgeGoldDeep = Color(0xFFE3A008),
    hiResBadgeSilver = Color(0xFFF1F3F5),
    hiResBadgeSilverDeep = Color(0xFFB4BCC6),
    onHiResBadge = Color(0xFF241A00)
)

internal val SonLightExtendedColors = SonExtendedColors(
    artworkPlaceholder = Color(0xFFE6E0E9),
    onArtworkPlaceholder = Color(0xFF79747E),
    onArtwork = Color(0xFFFFFFFF),
    artworkScrim = Color(0xFF1D1B20).copy(alpha = 0.78f),
    lyricsActive = Color(0xFF1D1B20),
    lyricsInactive = Color(0xFF79747E),
    waveform = Color(0xFFCAC4D0),
    waveformActive = Color(0xFF6750A4),
    hiResBadgeGold = Color(0xFFFFD75E),
    hiResBadgeGoldDeep = Color(0xFFE3A008),
    hiResBadgeSilver = Color(0xFFF1F3F5),
    hiResBadgeSilverDeep = Color(0xFFB4BCC6),
    onHiResBadge = Color(0xFF241A00)
)

val LocalSonExtendedColors = staticCompositionLocalOf { SonDarkExtendedColors }

/**
 * 封面派生的动态色面颜色（1~3 个封面上真实存在的颜色）。
 *
 * 与 [SonExtendedColors] 的区别：那个是按明暗固定的语义色，这个是**每首歌**变的，
 * 由 `rememberArtworkBackdrop` 从封面位图取色、`SonicTheme` 注入。空表示当前没有封面
 * （或封面接近灰阶），动态色面回退到配色方案里的 container 角色。
 *
 * 它**只**影响播放页 / 歌词页的动态色面；应用主题的配色跟随系统壁纸，不从这里来。
 * 颜色只能从这个 local 或 `MaterialTheme.colorScheme` 来 —— 页面不自己取封面、不自己拼色。
 */
val LocalSonBackdropColors = compositionLocalOf { emptyList<Color>() }

/**
 * 封面的 4×4 采样（行优先，16 个颜色），给动态色面当控制点用。
 *
 * 与 [LocalSonBackdropColors] 的分工：那个给的是「封面上有哪几种颜色」，色面据此挑色相；
 * 这个给的是「封面每一格长什么样」，色面因此能带上封面的明暗与构图 —— 也就是把封面糊开
 * 的那种观感。空表示没有封面或采样失败，色面自动退回前者。
 */
val LocalSonBackdropArtwork = compositionLocalOf { emptyList<Color>() }
