package com.cycling.core.designsystem.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cycling.core.designsystem.R

/**
 * Material 3 Expressive 形状标尺。
 *
 * 八档圆角，档位与官方 ShapeTokens 完全一致。这是**唯一**的形状来源：
 * 组件用到的形状全部由官方组件默认值从这个标尺取（如按钮取 CircleShape、
 * 卡片取 12dp、媒体卡取 largeIncreased 20dp），因此项目里不存在
 * "某个组件专属形状"的清单 —— 需要形状时用 `MaterialTheme.shapes.*`。
 */
val SonShapes: Shapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    largeIncreased = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
    extraLargeIncreased = RoundedCornerShape(32.dp),
    extraExtraLarge = RoundedCornerShape(48.dp)
)

/**
 * 字体族（ADR-0002，C 方案；2026-10-22 换字）。
 *
 * 正文与标题统一使用 **MiSans**（小米，官方免费商用），三档静态实例 regular / medium / bold，
 * 已按 GB2312 全量 + Latin-1 + 常用标点做过子集（每档约 1.8 MB）。选它的原因：参考项目
 * （MeloX-Android）的观感来自 MiLanPro / MiSans 这一路的中性黑体，而 Roboto 的字面更窄、
 * 中文全落回设备系统字体，跨设备观感不一致。
 *
 * 子集之外的生僻字（歌名里偶尔会出现）由系统的 CJK fallback 接管，不会缺字。
 *
 * 历史：v1 用 Roboto Flex 静态子集（~120 KB）+ 系统 CJK 回退；换字后这两档不再打包。
 */
object SonFontFamily {

    /**
     * MiSans 的三档静态实例，展示位与正文位共用这一族。
     *
     * 只建一份：同一个字体资源被包装成两个不同的 `FontFamily` 实例时，字体解析与缓存
     * 都要按实例各走一遍。
     */
    val Plain: FontFamily = FontFamily(
        Font(R.font.misans_regular, FontWeight.Normal),
        Font(R.font.misans_medium, FontWeight.Medium),
        Font(R.font.misans_bold, FontWeight.Bold)
    )
}

/**
 * Material 3 Expressive 字阶。
 *
 * 每档都提供标准与"强调"两个变体：强调变体抬高字重（Regular→Medium、Medium→Bold）
 * 并微调字距，用于需要在层级中跳出来的标题、按钮标签与数据强调。
 */
val SonTypography: Typography = Typography(
    // ── Display ────────────────────────────────────────────────────
    displayLarge = sonToken(57, 64, FontWeight.Normal, -0.2f),
    displayMedium = sonToken(45, 52, FontWeight.Normal, 0.0f),
    displaySmall = sonToken(36, 44, FontWeight.Normal, 0.0f),

    // ── Headline ───────────────────────────────────────────────────
    headlineLarge = sonToken(32, 40, FontWeight.Normal, 0.0f),
    headlineMedium = sonToken(28, 36, FontWeight.Normal, 0.0f),
    headlineSmall = sonToken(24, 32, FontWeight.Normal, 0.0f),

    // ── Title ──────────────────────────────────────────────────────
    titleLarge = sonToken(22, 28, FontWeight.Normal, 0.0f),
    titleMedium = sonToken(16, 24, FontWeight.Medium, 0.2f),
    titleSmall = sonToken(14, 20, FontWeight.Medium, 0.1f),

    // ── Body ───────────────────────────────────────────────────────
    bodyLarge = sonToken(16, 24, FontWeight.Normal, 0.5f),
    bodyMedium = sonToken(14, 20, FontWeight.Normal, 0.2f),
    bodySmall = sonToken(12, 16, FontWeight.Normal, 0.4f),

    // ── Label ──────────────────────────────────────────────────────
    labelLarge = sonToken(14, 20, FontWeight.Medium, 0.1f),
    labelMedium = sonToken(12, 16, FontWeight.Medium, 0.5f),
    labelSmall = sonToken(11, 16, FontWeight.Medium, 0.5f),

    // ── Emphasized 变体 ────────────────────────────────────────────
    displayLargeEmphasized = sonToken(57, 64, FontWeight.Medium, 0.0f),
    displayMediumEmphasized = sonToken(45, 52, FontWeight.Medium, 0.0f),
    displaySmallEmphasized = sonToken(36, 44, FontWeight.Medium, 0.0f),

    headlineLargeEmphasized = sonToken(32, 40, FontWeight.Medium, 0.0f),
    headlineMediumEmphasized = sonToken(28, 36, FontWeight.Medium, 0.0f),
    headlineSmallEmphasized = sonToken(24, 32, FontWeight.Medium, 0.0f),

    titleLargeEmphasized = sonToken(22, 28, FontWeight.Medium, 0.0f),
    titleMediumEmphasized = sonToken(16, 24, FontWeight.Bold, 0.15f),
    titleSmallEmphasized = sonToken(14, 20, FontWeight.Bold, 0.1f),

    bodyLargeEmphasized = sonToken(16, 24, FontWeight.Medium, 0.15f),
    bodyMediumEmphasized = sonToken(14, 20, FontWeight.Medium, 0.25f),
    bodySmallEmphasized = sonToken(12, 16, FontWeight.Medium, 0.4f),

    labelLargeEmphasized = sonToken(14, 20, FontWeight.Bold, 0.1f),
    labelMediumEmphasized = sonToken(12, 16, FontWeight.Bold, 0.5f),
    labelSmallEmphasized = sonToken(11, 16, FontWeight.Bold, 0.5f)
)

/** 一档字阶。字族恒定是 [SonFontFamily.Plain]（与 Brand 同族），变化只有字号 / 行高 / 字重 / 字距。 */
private fun sonToken(
    size: Int,
    lineHeight: Int,
    weight: FontWeight,
    tracking: Float
): TextStyle = TextStyle(
    fontFamily = SonFontFamily.Plain,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = tracking.sp
)

/**
 * Material Symbols Rounded 图标字体族（ADR-0002，C 方案）。
 *
 * 符号是码位字体，不是 [androidx.compose.ui.graphics.vector.ImageVector]；
 * 用 [com.cycling.core.designsystem.components.M3SymbolIcon] 渲染，不要直接拿它拼文字。
 *
 * FILL 0/1 在两份静态实例里（`scripts/subset-fonts.py`），而不是运行时可变轴：
 * Compose 1.13 带自定义 FontVariation 的资源字体在 API 33 上会静默回退到系统字体，
 * 图标码位就变成缺字方块。静态实例也把体积压到 11–16 KB。
 */
object SonSymbolFontFamily {

    /** FILL 0：弱化/未选中态。 */
    val Outlined: FontFamily = FontFamily(Font(R.font.material_symbols_rounded))

    /** FILL 1：强调/选中态。 */
    val Filled: FontFamily = FontFamily(Font(R.font.material_symbols_rounded_filled))
}

/**
 * 间距标尺。基于 4dp 栅格；页面级间距只允许从这里取值。
 */
object SonSpacing {
    /** 4dp —— 图标与相邻文字、紧凑标签对。 */
    val extraSmall = 4.dp
    /** 8dp —— 组件内部元素、列表项内图标与文本。 */
    val small = 8.dp
    /** 12dp —— 列表项纵向内边距、卡片内部紧凑间距。 */
    val mediumSmall = 12.dp
    /** 16dp —— 屏幕左右安全边距（紧凑窗口）、卡片内边距。 */
    val medium = 16.dp
    /** 24dp —— 区块之间、屏幕左右安全边距（中大型窗口）。 */
    val large = 24.dp
    /** 32dp —— 页面主要区块分割。 */
    val extraLarge = 32.dp
    /** 48dp —— 空态与英雄区块的呼吸空间。 */
    val extraExtraLarge = 48.dp
    /** 64dp —— 大面积留白（播放页封面与信息之间）。 */
    val huge = 64.dp
}

/**
 * 布局常量，语义化命名，避免在页面里写魔法数字。
 */
object SonLayout {
    /** 屏幕水平安全边距：紧凑窗口。 */
    val screenMargin = 16.dp

    /** 列表底部额外留白，避免被底部导航与迷你播放器遮挡。 */
    val bottomBarClearance = 96.dp

    /** 迷你播放器存在时的额外底部留白（48dp 胶囊 + 8dp 间隙）。 */
    val miniPlayerClearance = 56.dp

    /** 网格间距（专辑/歌手卡片）。 */
    val gridGap = 12.dp

    /** 卡片之间的纵向间距。 */
    val cardGap = 16.dp

    /** 页面首个区块距顶部的距离（App Bar 之下）。 */
    val contentTopPadding = 8.dp

    /** 区块标题与内容间距。 */
    val sectionTitleGap = 12.dp
}

/**
 * 组件尺寸，取自 Material 3 组件 token。
 */
object SonSizes {

    /** 最小触摸目标。 */
    val minTouchTarget = 48.dp

    // ── 按钮高度（XSmall → XLarge） ─────────────────────────────────
    val buttonLargeHeight = 96.dp

    /** 按钮内图标。 */
    val buttonIcon = 18.dp

    /** 通用图标档位。 */
    val iconSmall = 20.dp
    val iconMedium = 24.dp
    val iconLarge = 32.dp
    val iconExtraLarge = 40.dp

    // ── FAB ────────────────────────────────────────────────────────
    val fab = 56.dp
    val fabLarge = 96.dp

    // ── 导航 ───────────────────────────────────────────────────────
    /** 导航栏图标。 */
    val navigationIcon = 24.dp
    /** 导航栏最小高度。 */
    val shortNavigationBarHeight = 64.dp

    // ── 列表 ───────────────────────────────────────────────────────
    /** 列表项左右内边距。 */
    val listItemHorizontalPadding = 16.dp

    // ── 媒体 ───────────────────────────────────────────────────────
    /** 列表中的封面缩略图。 */
    val thumbnail = 48.dp
    /** 列表中的大封面缩略图。 */
    val thumbnailLarge = 56.dp
    /** 顶部应用栏内的封面缩略图（折叠头部的收拢态）。 */
    val appBarArtwork = 32.dp
    /** 媒体卡宽度。 */
    val mediaCardWidth = 160.dp
    /** 歌手圆形头像直径。 */
    val artistCardSize = 104.dp
    /** 详情页头部封面边长。四个详情页共用同一档，保证跨页版式一致。 */
    val headerArtwork = 240.dp
}

/**
 * 时序例外：`MotionScheme` 只提供弹簧，没有时长与缓动。
 *
 * 这里只放三类「必须按固定节奏走」的 token —— 歌词屏的自动滚动与伴奏行进出，
 * 以及动态色面的流动周期 / 帧间隔。物理参数一律来自 `MaterialTheme.motionScheme`，
 * 因此本文件**不得**出现 `dampingRatio` / `stiffness` / `spring`。新增一项须先在
 * `docs/design/motion.md` 的「时序例外」一节登记。
 */
object SonMotionTiming {

    /** 自动滚动到当前高亮行。 */
    const val SCROLL_MS = 300

    /** 伴奏行淡入 / 淡出（同时用于可见性时间窗）。 */
    const val ACCOMPANIMENT_MS = 600

    /**
     * 动态色面一轮完整流动的时长。
     *
     * 16 秒：色场要在这段时间里把 4 格网格的颜色整个走一遍，看起来才像在流。
     * 之前定 32 秒配合 0.05 的扭曲振幅，一秒内采样点只挪不到半个纹素，真机上就是「一张
     * 不动的背景」，所以周期与振幅是一起定的（振幅见 `SonMeshGradient.WARP`）。
     */
    const val BACKDROP_CYCLE_MS = 16_000

    /**
     * 动态色面的帧间隔上限：30fps。
     *
     * 背景是慢速流动，30fps 与 60fps 肉眼无差；省下的一半绘制与电量才是差别。
     */
    const val BACKDROP_FRAME_MS = 33

    /** 强调减速：进入视野。 */
    private val emphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    /** 强调加速：离开视野，比进场更快。 */
    private val emphasizedAccelerate: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    /** 歌词自动滚动：不能换弹簧，过冲会让长列表来回弹。 */
    fun <T> scrollSpec(): FiniteAnimationSpec<T> =
        tween(durationMillis = SCROLL_MS, easing = emphasizedDecelerate)

    /** 伴奏行进出：`entering` 决定用减速还是加速曲线。 */
    fun <T> accompanimentSpec(entering: Boolean): FiniteAnimationSpec<T> =
        tween(
            durationMillis = ACCOMPANIMENT_MS,
            easing = if (entering) emphasizedDecelerate else emphasizedAccelerate
        )
}
