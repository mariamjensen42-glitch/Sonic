package com.cycling.core.designsystem.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.cycling.core.designsystem.apple.AppleColors
import com.cycling.core.designsystem.apple.LocalAppleColors
import com.cycling.core.designsystem.apple.withWallpaperMaterial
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
    val resolved: ColorScheme = remember(darkTheme, dynamicColor, colorScheme, wallpaper.scheme) {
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
            val window = (view.context as Activity).window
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
            motionScheme = MotionScheme.expressive(),
            shapes = SonShapes,
            typography = SonTypography,
            content = content
        )
    }
}

/**
 * 解析最终配色方案。
 *
 * 壁纸染色优先于系统动态取色：本项目的 `SonTonalScheme` 要控制 secondary / tertiary 的
 * 色相旋转，系统给的那 5 个色相满足不了（见 `SonTonalScheme.Expressive`）。壁纸读不到时才回落到
 * Android 12+ 的系统动态取色，再不行用品牌色。
 */
private fun resolveColorScheme(
    context: android.content.Context,
    darkTheme: Boolean,
    dynamicColor: Boolean,
    wallpaperScheme: ColorScheme?
): ColorScheme = when {
    wallpaperScheme != null -> wallpaperScheme

    dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)

    else -> if (darkTheme) SonBrandSchemes.dark() else SonBrandSchemes.light()
}

/**
 * 壁纸种子色展开出的两套方案，只缓存最近一颗种子。
 *
 * 壁纸在进程里只可能变一次两次，用不着 LRU；但**必须**缓存 —— `SonTonalScheme.from` +
 * `toColorScheme` 是上千次 CAM16 迭代，而 `SonicTheme` 每次深色模式切换、每次壁纸重读都会
 * 重新进 [remember]，不缓存就等于每回合都在主线程上重算一遍。
 */
object SonWallpaperSchemes {

    private var lightSeed: Color? = null
    private var darkSeed: Color? = null
    private var lightScheme: ColorScheme? = null
    private var darkScheme: ColorScheme? = null

    @Synchronized
    fun of(seed: Color, darkTheme: Boolean): ColorScheme {
        if (darkTheme) {
            if (darkSeed != seed) {
                darkScheme = sonColorSchemeOf(seed, darkTheme = true)
                darkSeed = seed
            }
            return darkScheme!!
        }
        if (lightSeed != seed) {
            lightScheme = sonColorSchemeOf(seed, darkTheme = false)
            lightSeed = seed
        }
        return lightScheme!!
    }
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

    @Volatile
    private var cachedLight: ColorScheme? = null

    @Volatile
    private var cachedDark: ColorScheme? = null

    fun light(): ColorScheme =
        cachedLight ?: sonColorSchemeOf(SonicSeed, darkTheme = false).also { cachedLight = it }

    fun dark(): ColorScheme =
        cachedDark ?: sonColorSchemeOf(SonicSeed, darkTheme = true).also { cachedDark = it }

    /** 幂等：把两套方案算在后台线程上，供首帧直接命中。 */
    fun prewarm() {
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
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
