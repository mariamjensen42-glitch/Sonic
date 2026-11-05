@file:OptIn(ExperimentalFoundationStyleApi::class)

package com.cycling.core.designsystem.apple

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.style.ExperimentalFoundationStyleApi
import androidx.compose.foundation.style.Style
import androidx.compose.foundation.style.StyleScope
import androidx.compose.foundation.style.contentPadding
import androidx.compose.foundation.style.contentPaddingHorizontal
import androidx.compose.foundation.style.disabled
import androidx.compose.foundation.style.fillWidth
import androidx.compose.foundation.style.pressed
import androidx.compose.foundation.style.rememberUpdatedStyleState
import androidx.compose.foundation.style.selected
import androidx.compose.foundation.style.size
import androidx.compose.foundation.style.styleable
import androidx.compose.foundation.style.then
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cycling.core.designsystem.R

/**
 * Apple Music 设计令牌。
 *
 * 全部数值来自 com.apple.android.music 7.0.0-beta (build 1611) 的资源表，逐条标注来源：
 * 颜色取 res/values/colors.xml 的语义色（已按 day/night 配置解析到底），
 * 字号取 res/values/styles.xml 的文本样式，尺寸取 dimens.xml。
 *
 * 这是 AGENTS.md 强制规则的一处**显式例外**：Apple 观感要求独立色板与非 Material 字体，
 * 无法用 MaterialTheme.colorScheme / typography 表达。例外范围限于本包与引用它的页面。
 */
object AppleTheme {

    val colors: AppleColors
        @Composable @ReadOnlyComposable
        get() = LocalAppleColors.current ?: if (isSystemInDarkTheme()) AppleColors.Dark else AppleColors.Light

    val type: AppleType get() = AppleType
}

/**
 * 当前生效的 Apple 色板，由 `SonicTheme` 在应用根注入。
 *
 * 存在的理由只有一个：**Styles 的 lambda 不是 @Composable**，拿不到
 * `AppleTheme.colors`，只能通过 CompositionLocal 读令牌（见 [com.cycling.core.designsystem.apple.AppleStyles]
 * 的 `StyleScope.appleColors`）。@Composable 侧仍走 [AppleTheme.colors]，两条路径最终是同一份
 * 色板；没有 Provider 时回落到按系统明暗判断，行为与引入本 local 之前一致。
 */
val LocalAppleColors = staticCompositionLocalOf<AppleColors?> { null }

/**
 * 壁纸材质下的色板：只把页面底色换成半透明，其余令牌一律不动。
 *
 * 底下的壁纸层已经在 `WallpaperTint` 里按 surface 预混过（暗色 56% / 亮色 46%），
 * 所以这里的 alpha 不用压得很高：压到 0.82 时，页面底色仍是画面主导，
 * 壁纸只从字间与卡片边缘透一点色相出来 —— 再低就该压不住 `secondaryLabel` 这类 60% 的文字了。
 */
fun AppleColors.withWallpaperMaterial(alpha: Float = 0.82f): AppleColors =
    copy(pageBackground = background.copy(alpha = alpha))

/** iOS 语义色板（`label / secondaryLabel / separator / systemBackground` 体系）。 */
@Immutable
data class AppleColors(
    /** color/background_color */
    val background: Color,
    /**
     * 页面底色。
     *
     * 平时与 [background] 同一值；打开「Salt UI 材质」后由 `SonicTheme` 换成半透明版本，
     * 让底下那层模糊壁纸透上来。**只有整页的容器用它**（Scaffold / 页面根 / 顶栏）——
     * 弹窗、面板、列表行仍用 [background]，否则壁纸会从对话框里透出来。
     */
    val pageBackground: Color = background,
    /** color/secondary_background_color */
    val secondaryBackground: Color,
    /** color/tertiary_background_color */
    val tertiaryBackground: Color,
    /** color/label_color */
    val label: Color,
    /** color/secondary_label_color */
    val secondaryLabel: Color,
    /** color/tertiary_label_color */
    val tertiaryLabel: Color,
    /** color/quaternary_label_color */
    val quaternaryLabel: Color,
    /** color/separator_color */
    val separator: Color,
    /** color/translucent_separator_color */
    val translucentSeparator: Color,
    /** color/system_red */
    val systemRed: Color,
    /** color/key_color —— Apple Music 的强调蓝 */
    val key: Color,
    /** color/tertiary_fill_color */
    val fill: Color,
    /** color/secondary_fill_color */
    val secondaryFill: Color,
    /** color/apple_material_background —— 毛玻璃材质的实色替身 */
    val material: Color,
    /** color/apple_material_stroke —— 材质描边，0.5dp */
    val materialStroke: Color
) {
    companion object {
        /** 数值取自 colors.xml 的 default 配置。 */
        val Light = AppleColors(
            background = Color(0xFFFFFFFF),
            secondaryBackground = Color(0xFFF2F2F7),
            tertiaryBackground = Color(0xFFFFFFFF),
            label = Color(0xFF000000),
            secondaryLabel = Color(0x993C3C43),
            tertiaryLabel = Color(0x4D3C3C43),
            quaternaryLabel = Color(0x2E3C3C43),
            separator = Color(0xFFC6C6C8),
            translucentSeparator = Color(0x4A3C3C43),
            systemRed = Color(0xFFFF3B30),
            key = Color(0xFF0088FF),
            fill = Color(0x1F767680),
            secondaryFill = Color(0x29787880),
            material = Color(0xFFF5F5F7),
            materialStroke = Color(0x1A000000)
        )

        /** 数值取自 colors.xml 的 night 配置。 */
        val Dark = AppleColors(
            background = Color(0xFF000000),
            secondaryBackground = Color(0xFF1C1C1E),
            tertiaryBackground = Color(0xFF2C2C2E),
            label = Color(0xFFFFFFFF),
            secondaryLabel = Color(0x99EBEBF5),
            tertiaryLabel = Color(0x4DEBEBF5),
            quaternaryLabel = Color(0x29EBEBF5),
            separator = Color(0xFF38383A),
            translucentSeparator = Color(0xA6545458),
            systemRed = Color(0xFFFF3B30),
            key = Color(0xFF0091FF),
            fill = Color(0x3D767680),
            secondaryFill = Color(0x52787880),
            material = Color(0xFF262628),
            materialStroke = Color(0x33FFFFFF)
        )
    }
}

/**
 * SF Pro 变量字体（res/font/sf_pro_android_ui.ttf）。
 *
 * Apple 的做法是同一个可变字体文件配 77 个字体族 XML，用 fontVariationSettings 的 'wght'
 * 轴切字重。这里同样用 XML（apple_regular/medium/semibold/bold）承载变体设置，
 * 代码侧只做常规的按字重取字族。CJK 无字形，回落系统字体 —— Apple Music 也是如此。
 */
val AppleFontFamily: FontFamily = FontFamily(
    Font(R.font.apple_regular, FontWeight.Normal),
    Font(R.font.apple_medium, FontWeight.Medium),
    Font(R.font.apple_semibold, FontWeight.SemiBold),
    Font(R.font.apple_bold, FontWeight.Bold)
)

/**
 * iOS 字阶。字号取自 styles.xml（Title0 32 / Title1 28 / Title2 20 / ... / Caption2 11），
 * 行高与字距 Apple 未写进资源，按 iOS HIG 的对应值补齐。
 *
 * 每一档都是 [appleStyle] 的一行调用：字族恒定是 [AppleFontFamily]，变化只有字号 / 行高 /
 * 字重 / 字距四项。早先每档都手抄一遍 `TextStyle(fontFamily = ..., fontSize = ..., ...)`，
 * 二十段重复里只要有一处漏写字族，那一档就会静默掉回系统字体。
 */
object AppleType {

    /** SystemFont40dp：34sp Bold */
    val largeTitle = appleStyle(34, 41, FontWeight.Bold, -0.4)

    /** Title0：32sp Bold */
    val title0 = appleStyle(32, 39, FontWeight.Bold, -0.4)

    /** Title2ShortEmphasized：22sp Bold */
    val title2Emphasized = appleStyle(22, 28, FontWeight.Bold, -0.2)

    /** MusicTitle2：20sp Bold —— 分区标题用的就是这一档 */
    val sectionTitle = appleStyle(20, 25, FontWeight.Bold, -0.2)

    /** Headline：17sp Medium */
    val headline = appleStyle(17, 22, FontWeight.Medium, -0.2)

    /** Body：17sp */
    val body = appleStyle(17, 22, tracking = -0.2)

    /** Subhead：15sp */
    val subhead = appleStyle(15, 20, tracking = -0.1)

    /** SubheadEmphasized：15sp Medium */
    val subheadEmphasized = appleStyle(15, 20, FontWeight.Medium, -0.1)

    /** Footnote：13sp */
    val footnote = appleStyle(13, 18)

    /** FootnoteEmphasized：13sp Medium */
    val footnoteEmphasized = appleStyle(13, 18, FontWeight.Medium)

    /** Caption1：12sp */
    val caption1 = appleStyle(12, 16)

    /** Caption1Emphasized：12sp Medium —— 迷你播放器标题用的就是这一档 */
    val caption1Emphasized = appleStyle(12, 16, FontWeight.Medium)

    /** Caption2：11sp */
    val caption2 = appleStyle(11, 13)

    /** ButtonB：18sp Medium —— button_b 的文本样式（parent SubheadEmphasized 覆写 textSize） */
    val button = appleStyle(18, 23, FontWeight.Medium, -0.2)

    /** 设置项标题：`item_preference_title_description` 实测 16sp */
    val settingsTitle = appleStyle(16, 21)

    /** 设置项副标题：`item_preference_switch` 实测 14sp */
    val settingsSubtitle = appleStyle(14, 19)
}

/**
 * 一档 Apple 字阶。
 *
 * [tracking] 为 null 时不写字距（保持 `TextUnit.Unspecified`）：Apple 的资源表里 caption /
 * footnote / 设置项这几档本来就没有字距，显式写 0.sp 会让 `TextStyle.merge` 认为「调用方指定了
 * 字距」，覆盖掉上层段落样式。
 */
private fun appleStyle(
    size: Int,
    lineHeight: Int,
    weight: FontWeight = FontWeight.Normal,
    tracking: Double? = null
): TextStyle = TextStyle(
    fontFamily = AppleFontFamily,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    fontWeight = weight,
    letterSpacing = tracking?.sp ?: TextUnit.Unspecified
)

/** 尺寸令牌，单位 dp，数值取自 dimens.xml。 */
object AppleDims {

    // 圆角：corner_radius_s/m/l/xl/pill
    val cornerS = 5.dp
    val cornerM = 7.dp
    val cornerL = 10.dp
    val cornerXl = 14.dp
    val cornerPill = 80.dp

    /** default_padding */
    val padding = 16.dp

    /** default_top_margin */
    val topMargin = 32.dp

    /** default_list_item_height */
    val listItemHeight = 48.dp

    /** large_list_image_height —— 资料库大列表行与封面同高 */
    val largeListImage = 88.dp

    /** dynamic_grid_item_spacing_gutter */
    val gridGutter = 10.dp

    /** dynamic_grid_peek —— 横滑露出的下一张卡宽度 */
    val gridPeek = 36.dp

    /** 分区标题上下留白，取自 header_section_a 的 paddingTop/paddingBottom */
    val sectionTitleTop = 13.dp
    val sectionTitleBottom = 10.dp

    /** 菜单行上下留白与末端留白，取自 large_list_a_item */
    val menuRowVertical = 13.dp
    val menuRowEnd = 20.dp

    /** default_padding —— 菜单行图标与文字间距 */
    val menuRowGap = 16.dp

    /** list_action_icon_width */
    val trailingIcon = 26.dp

    // ── 迷你播放器（mini_player.xml + 相关 dimens） ──────────────────

    /** miniplayer_height */
    val miniPlayerHeight = 48.dp

    /** mini_player_thumbnail_height */
    val miniPlayerThumbnail = 30.dp

    /** mini_player_button_size */
    val miniPlayerButton = 32.dp

    /** mini_player_horizontal_margin（endMargin） */
    val miniPlayerMargin = 16.dp

    /** apple_material_bg_stroke */
    val hairline = 0.5.dp

    /** search_view_background_height */
    val searchFieldHeight = 48.dp

    /** 详情页动作条胶囊按钮高度 */
    val actionHeight = 40.dp
}

/*
 * Apple 设计系统的 Style 层（Jetpack Compose Styles API，实验性）。
 *
 * 这一层接管的是「容器长什么样」：尺寸、形状、内边距、背景、交互态底色。
 * 文本内容（字号 / 字重 / 前景色）仍留在组件里，原因见文件末尾的说明。
 *
 * 与 AppleTheme 的分工：AppleTheme 是令牌（值），这里是组件样式（怎么用这些值）。
 * 组件不直接写 dp 或颜色，只 `Modifier.appleStyleable(interaction, AppleStyles.xxx, style)`
 * （见 `AppleInteraction.kt`），调用方可以传自己的 Style 覆盖 —— 后面的 Style 赢。
 */

/**
 * Style lambda 里读色板。
 *
 * Style 是在 `Modifier.styleable` 的节点里解析的，不是 @Composable，`AppleTheme.colors`
 * 用不了，只能读 `LocalAppleColors`（由 SonicTheme 注入）。没有 Provider 时回落到深色板 ——
 * 只在 Preview / 单元测试这类没有主题根的场合会走到。
 */
val StyleScope.appleColors: AppleColors
    get() = LocalAppleColors.currentValue ?: AppleColors.Dark

object AppleStyles {

    /**
     * 按压反馈：无涟漪，按下时铺一层 `fill`。
     *
     * 原来 `Modifier.applePress` 用 `collectIsPressedAsState()` 读按压态 —— 每按一下都要
     * 重组调用处的 Composable；Styles 的按压态在绘制阶段解析，不引发重组。
     * 其它样式用 `then pressedFill` 复用这一层。
     */
    val pressedFill: Style = Style {
        pressed { background(appleColors.fill) }
    }

    /** 标题栏图标按钮：44dp 圆形触达区。 */
    val iconButton: Style = Style {
        size(44.dp)
        shape(CircleShape)
        clip(true)
    } then pressedFill

    /** 分区标题：上下留白取自 header_section_a。 */
    val sectionHeader: Style = Style {
        fillWidth()
        contentPadding(
            start = AppleDims.padding,
            top = AppleDims.sectionTitleTop,
            end = AppleDims.padding,
            bottom = AppleDims.sectionTitleBottom
        )
    } then pressedFill

    /** 菜单行，取自 large_list_a_item。 */
    val menuRow: Style = Style {
        fillWidth()
        contentPadding(
            start = AppleDims.padding,
            top = AppleDims.menuRowVertical,
            end = AppleDims.menuRowEnd,
            bottom = AppleDims.menuRowVertical
        )
    } then pressedFill

    /**
     * 方形封面卡。宽度由调用方给（网格 148dp / 自适应），所以只收形状与底部留白。
     */
    val card: Style = Style {
        shape(RoundedCornerShape(AppleDims.cornerM))
        clip(true)
        contentPaddingBottom(2.dp)
    } then pressedFill

    /**
     * 列表行：歌曲行与大列表行（资料库的「最近添加 / 播放列表」）共用同一套几何 ——
     * 左右 16dp、上下 8dp，行高由内容（封面 / 两行文本）决定。
     */
    val listRow: Style = Style {
        fillWidth()
        contentPadding(horizontal = AppleDims.padding, vertical = 8.dp)
    } then pressedFill

    /** 面板里的可点行：行高更矮，左右 16dp、上下 10dp。 */
    val sheetRow: Style = Style {
        fillWidth()
        contentPadding(horizontal = AppleDims.padding, vertical = 10.dp)
    } then pressedFill

    /**
     * 胶囊筛选块。选中态用 label 反底，未选中是三级填充，禁用态填充再压一半透明度。
     *
     * `selected` / `disabled` 是 Styles 的内置交互态，由组件喂进 `StyleState`
     * （`isSelected` / `isEnabled`），不用再写 `when` 分支。
     */
    val chip: Style = Style {
        height(32.dp)
        shape(CircleShape)
        clip(true)
        contentPaddingHorizontal(14.dp)
        background(appleColors.fill)
        selected { background(appleColors.label) }
        disabled { background(appleColors.fill.copy(alpha = 0.5f)) }
    }

    /** 胶囊动作按钮的几何：详情页动作条 40dp。 */
    private val actionShape: Style = Style {
        height(AppleDims.actionHeight)
        shape(CircleShape)
        clip(true)
        contentPaddingHorizontal(20.dp)
    }

    /** 实心动作按钮：品牌红底，文字恒为白色。 */
    val actionFilled: Style = actionShape then Style {
        background(appleColors.systemRed)
    }

    /** 次级动作按钮：三级填充底。 */
    val actionTonal: Style = actionShape then Style {
        background(appleColors.fill)
    }
}

/*
 * 为什么文本前景色没进 Style：
 *
 * `contentColor()` / `textStyle()` 写进 Style 后只对**同一个节点**生效，要下传给子 Text
 * 得打开 `ComposeFoundationFlags.isInheritedTextStyleEnabled`（实验性全局开关）。本轮不打开它：
 * 一个全局行为开关影响的是全应用的 Text 继承，代价远大于把几个前景色挪进样式。
 * 因此组件仍按 `selected` / `enabled` 算出前景色传给 Text，容器外观由上面的 Style 负责。
 */

/*
 * Apple 组件的交互壳。
 *
 * 每个可点组件都要做同一件事：拿一份 InteractionSource → 交给 Styles 解析交互态
 * （按压 / 选中 / 禁用）→ 接 clickable → 把容器样式挂上去。这段顺序在 Apple 组件里有
 * 十几处，且**顺序不能变**（clickable 必须在 styleable 之前，否则按压态拿不到事件）。
 * 收成一个修饰符之后，组件只剩「内容 + 用哪个 Style」，改交互策略时也只有这一处要动。
 *
 * `indication = null`：Apple 的按压反馈是底色变化（[AppleStyles.pressedFill]），
 * 不是 Material 的涟漪。AGENTS.md 的「禁止 indication = null」对 `apple/` 包是显式例外。
 */

/**
 * 把 [interaction] 的交互态解析成 [base] 样式（可被 [style] 覆盖），并按需接上点击。
 *
 * @param base 组件的默认样式，来自 [AppleStyles]
 * @param style 调用方覆盖用的样式，后面的赢
 * @param onClick 为 null 时只渲染样式、不接手势（纯展示行）
 * @param selected 非空时把选中态喂进 `StyleState`，供 `Style` 里的 `selected { }` 分支使用
 * @param role 无障碍角色；`null` 表示不声明（列表行、卡片都不声明，只有图标按钮声明 Button）
 */
@Composable
internal fun Modifier.appleStyleable(
    interaction: MutableInteractionSource,
    base: Style,
    style: Style = Style,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    selected: Boolean? = null,
    role: Role? = null
): Modifier {
    val styleState = rememberUpdatedStyleState(interaction) {
        it.isEnabled = enabled
        if (selected != null) it.isSelected = selected
    }
    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            role = role,
            onClick = onClick
        )
    } else {
        Modifier
    }
    return this.then(clickModifier).styleable(styleState, base, style)
}

/** 悬浮胶囊的高度（与 AppleBottomNavigationBar 的 CapsuleHeight 一致）。 */
private val CapsuleHeight = 64.dp

/** 胶囊上下的浮动留白。 */
private val CapsuleGap = 8.dp

/**
 * 列表底部要让出的高度。
 *
 * 底部导航改成**悬浮胶囊**之后不再占布局高度，页面必须自己把这段留白补进 contentPadding：
 * 胶囊本体 + 上下浮动 + 系统导航栏 inset。少了最后一项，三键导航的机器上最后一行会被压住。
 *
 * 用法：`contentPadding = PaddingValues(bottom = appleBottomBarClearance() + extra)`
 */
@Composable
fun appleBottomBarClearance(extra: Dp = 0.dp): Dp =
    CapsuleHeight + CapsuleGap * 2 +
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
        extra
