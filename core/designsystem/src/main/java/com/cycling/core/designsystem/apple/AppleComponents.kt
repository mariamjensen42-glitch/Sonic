@file:OptIn(ExperimentalFoundationStyleApi::class)

package com.cycling.core.designsystem.apple

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.style.ExperimentalFoundationStyleApi
import androidx.compose.foundation.style.Style
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cycling.core.designsystem.components.M3Artwork
import com.cycling.core.designsystem.components.M3SymbolIcon
import com.cycling.core.designsystem.components.SymbolIconName
import com.kyant.backdrop.backdrops.LayerBackdrop

/*
 * Apple Music 组件集。与 Material 组件不通用：这里的间距、圆角、字阶、按压反馈
 * 全部走 AppleTheme 令牌，不要混用 MaterialTheme 的取值。
 *
 * 容器外观（尺寸 / 形状 / 内边距 / 背景 / 按压态）集中在 AppleStyles，组件只负责内容：
 * `Modifier.appleStyleable(interaction, AppleStyles.xxx, style, onClick = ...)`（见
 * `AppleInteraction.kt`），`style` 参数供调用方覆盖。
 */

/**
 * Apple 式按压：无涟漪，按下时铺一层 `fill`。
 *
 * 按压态由 [AppleStyles.pressedFill] 在绘制阶段解析 —— 不再 `collectIsPressedAsState`，
 * 按下不会引起调用处重组。给还没有独立 `style` 参数的表面用（页面级的一次性容器）；
 * 有 `style: Style = Style` 参数的组件请直接用 `appleStyleable(...)`。
 *
 * [interaction] 传进来时外部可以拿同一份按压态驱动液态玻璃的 `pressProgress`
 * （见 [rememberGlassPressProgress]）。
 */
@Composable
fun Modifier.applePress(
    interaction: MutableInteractionSource = remember { MutableInteractionSource() },
    onClick: () -> Unit
): Modifier = appleStyleable(
    interaction = interaction,
    base = AppleStyles.pressedFill,
    onClick = onClick
)

/** 行内主副标题：标题单行省略 + 可选 13sp 副标题，Apple 各类行组件共用。 */
@Composable
internal fun AppleRowText(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    titleStyle: TextStyle = AppleType.body,
    titleColor: Color? = null
) {
    val colors = AppleTheme.colors
    Column(modifier = modifier) {
        Text(
            text = title,
            style = titleStyle,
            color = titleColor ?: colors.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = AppleType.footnote,
                color = colors.secondaryLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** 行尾尖括号，list_action_icon_width = 26dp。 */
@Composable
fun AppleChevron(tint: Color = AppleTheme.colors.tertiaryLabel) {
    M3SymbolIcon(
        name = SymbolIconName.KeyboardArrowRight,
        contentDescription = null,
        tint = tint,
        size = AppleDims.trailingIcon
    )
}

/**
 * 玻璃圆钮：44dp 圆底 + 22dp 图标，无涟漪，按下只加深一层底色。
 *
 * 版式取自 MeloX 歌单详情页顶栏的 `MeloXGlassCircleButton`：托底不是实色 scrim，而是
 * 「跟着图标明暗走的半透明玻璃」—— 图标浅（压在深封面上）用黑 22%，图标深用白 64%。
 * 这样同一颗按钮在任意封面上都有对比度，又不会像 60% 黑 scrim 那样压出一块死色。
 *
 * [backdrop] 给了就走**真·液态玻璃**：`liquidBottomBar` 的面板材质（vibrancy → blur 2dp →
 * lens 24dp + 高光 + 双层阴影），采样的是页面自己那一层 backdrop。没有 backdrop 时退回
 * 上面那种半透明托底 —— 玻璃控件必须画在**被录制图层之外**才能采样，否则会把自身拍进去
 * 形成递归（所以调用方要把内容层和按钮层分开）。
 *
 * [glassAlpha] 给「顶栏随滚动淡出」的页面用（详情页折叠时托底要退干净）。
 */
@Composable
fun AppleGlassCircleButton(
    icon: SymbolIconName,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = AppleTheme.colors.label,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    glassAlpha: Float = 1f,
    /**
     * 顶栏用：**不透明**托底 + 轻投影。
     *
     * 默认托底是半透明的（压在封面上的歌单页要它能透），叠在纯色顶栏上会直接隐形。
     * 打开这里就换成实色圆片 —— 没有描边，靠投影和底色差异浮起来，和设计稿一致。
     */
    elevated: Boolean = false,
    enabled: Boolean = true,
    /** 页面级 backdrop：给了就渲染成液态玻璃圆钮。 */
    backdrop: LayerBackdrop? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val glassPress = rememberGlassPressProgress(interaction)
    val alpha = when {
        elevated -> if (pressed) 1f else 0.96f
        else -> (glassSurfaceFor(tint).alpha * (if (pressed) 1.35f else 1f) * glassAlpha)
            .coerceIn(0f, 1f)
    }
    val surface = if (elevated) elevationSurface() else glassSurfaceFor(tint)
    Box(
        modifier = modifier
            .size(size)
            .then(
                if (elevated) {
                    Modifier.shadow(3.dp, CircleShape, clip = false, ambientColor = Color.Black, spotColor = Color.Black)
                } else {
                    Modifier
                }
            )
            .clip(CircleShape)
            .then(
                if (backdrop != null && !elevated) {
                    // 真·液态玻璃：小圆钮专用材质（通透、无实色底），不要用底栏那条胶囊材质。
                    Modifier.liquidGlassButton(
                        backdrop = backdrop,
                        shape = CircleShape,
                        pressProgress = glassPress
                    )
                } else {
                    Modifier.background(surface.copy(alpha = alpha))
                }
            )
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        M3SymbolIcon(
            name = icon,
            contentDescription = contentDescription,
            filled = true,
            tint = if (enabled) tint else AppleTheme.colors.tertiaryLabel,
            size = iconSize
        )
    }
}

/** 顶栏圆钮的实底：浅色主题取纯白（压在 #F5F5F7 上能看出圆），深色主题取比页面亮一档的灰。 */
@Composable
private fun elevationSurface(): Color =
    if (AppleTheme.colors.label.luminance() < 0.5f) Color.White else Color(0xFF2C2C2E)

/**
 * 玻璃托底色：前景（图标色）偏亮时垫黑 22%，偏暗时垫白 64%。
 *
 * MeloX 那边是「前景 == 纯白 ? 黑 22% : 白 64%」的硬判断；这边顶栏的图标色是按折叠进度
 * 插值出来的中间色，所以改成按相对亮度分档，插值到一半也不会突然跳色。
 */
private fun glassSurfaceFor(tint: Color): Color =
    if (tint.luminance() > 0.5f) Color.Black.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.64f)

/** 标题栏上的图标按钮，44dp 触达区，无涟漪。 */
@Composable
fun AppleIconButton(
    icon: SymbolIconName,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: Style = Style,
    tint: Color = AppleTheme.colors.key,
    size: Dp = 24.dp,
    enabled: Boolean = true
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier.appleStyleable(
            interaction = interaction,
            base = AppleStyles.iconButton,
            style = style,
            onClick = onClick,
            enabled = enabled,
            role = Role.Button
        ),
        contentAlignment = Alignment.Center
    ) {
        M3SymbolIcon(
            name = icon,
            contentDescription = contentDescription,
            filled = true,
            tint = if (enabled) tint else AppleTheme.colors.tertiaryLabel,
            size = size
        )
    }
}

/**
 * 大标题栏。34sp Bold，右侧动作图标，与 iOS 的 large title 一致。
 */
@Composable
fun AppleLargeTitle(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actions: @Composable () -> Unit = {}
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = AppleDims.padding, end = 8.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppleRowText(
                title = title,
                subtitle = subtitle,
                modifier = Modifier.weight(1f),
                titleStyle = AppleType.largeTitle
            )
            // 玻璃圆钮是实心 40dp，两颗贴在一起会粘成一团；4dp 只补足视觉间距。
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                actions()
            }
        }
    }
}

/**
 * 分区标题。20sp Bold + 可选副标题 + 行尾尖括号，
 * 上下留白取自 header_section_a（paddingTop 13 / paddingBottom 10）。
 */
@Composable
fun AppleSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    style: Style = Style,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null
) {
    val colors = AppleTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier.appleStyleable(
            interaction = interaction,
            base = AppleStyles.sectionHeader,
            style = style,
            onClick = onClick
        ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = AppleType.sectionTitle,
                color = colors.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = AppleType.footnote,
                    color = colors.secondaryLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (onClick != null) AppleChevron()
    }
}

/** 横滑容器：左右留白 16dp，行尾露出 36dp（dynamic_grid_peek）。 */
@Composable
fun AppleCarousel(
    modifier: Modifier = Modifier,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = AppleDims.padding, end = AppleDims.gridPeek),
        horizontalArrangement = Arrangement.spacedBy(AppleDims.gridGutter),
        content = content
    )
}

/**
 * 方形封面卡（专辑 / 歌单）。封面圆角 corner_radius_m = 7dp，
 * 标题 15sp、副标题 13sp，与 swiping grid 卡一致。
 */
@Composable
fun AppleCard(
    artwork: String?,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: Style = Style,
    width: Dp = 148.dp,
    circular: Boolean = false
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .width(width)
            .appleStyleable(
                interaction = interaction,
                base = AppleStyles.card,
                style = style,
                onClick = onClick
            )
    ) {
        M3Artwork(
            artwork = artwork,
            shape = if (circular) CircleShape else RoundedCornerShape(AppleDims.cornerM),
            modifier = Modifier
                .fillMaxWidth()
                .height(width)
        )
        Spacer(modifier = Modifier.height(6.dp))
        AppleRowText(
            title = title,
            subtitle = subtitle,
            modifier = Modifier.padding(horizontal = 2.dp),
            titleStyle = AppleType.subhead
        )
    }
}

/**
 * 大列表行（资料库的「最近添加 / 播放列表」）。封面与行同高 88dp，圆角 7dp。
 */
@Composable
fun AppleLargeListRow(
    artwork: String?,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: Style = Style,
    circular: Boolean = false,
    imageSize: Dp = AppleDims.largeListImage,
    trailing: (@Composable () -> Unit)? = null
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier.appleStyleable(
            interaction = interaction,
            base = AppleStyles.listRow,
            style = style,
            onClick = onClick
        ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        M3Artwork(
            artwork = artwork,
            shape = if (circular) CircleShape else RoundedCornerShape(AppleDims.cornerM),
            modifier = Modifier.size(imageSize)
        )
        Spacer(modifier = Modifier.width(12.dp))
        AppleRowText(title = title, subtitle = subtitle, modifier = Modifier.weight(1f))
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

/**
 * 菜单行（播放列表 / 艺人 / 专辑 / 歌曲…）。
 * 上下留白 13dp、末端 20dp、图标与文字间距 16dp，取自 large_list_a_item。
 */
@Composable
fun AppleMenuRow(
    icon: SymbolIconName,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: Style = Style,
    tint: Color = AppleTheme.colors.systemRed,
    showChevron: Boolean = true
) {
    val colors = AppleTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier.appleStyleable(
            interaction = interaction,
            base = AppleStyles.menuRow,
            style = style,
            onClick = onClick
        ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        M3SymbolIcon(
            name = icon,
            contentDescription = null,
            filled = true,
            tint = tint,
            size = AppleDims.trailingIcon
        )
        Spacer(modifier = Modifier.width(AppleDims.menuRowGap))
        Text(
            text = label,
            style = AppleType.sectionTitle,
            color = colors.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (showChevron) AppleChevron()
    }
}

/** 歌曲行：48dp 封面 + 两行文本，行高由内容决定（≈ 64dp）。 */
@Composable
fun AppleSongRow(
    artwork: String?,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: Style = Style,
    isPlaying: Boolean = false,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = AppleTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier.appleStyleable(
            interaction = interaction,
            base = AppleStyles.listRow,
            style = style,
            onClick = onClick
        ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        M3Artwork(
            artwork = artwork,
            shape = RoundedCornerShape(AppleDims.cornerS),
            modifier = Modifier.size(AppleDims.listItemHeight)
        )
        Spacer(modifier = Modifier.width(12.dp))
        AppleRowText(
            title = title,
            subtitle = subtitle,
            modifier = Modifier.weight(1f),
            titleColor = if (isPlaying) colors.systemRed else colors.label
        )
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

/**
 * 分隔线。iOS 的分隔线不与屏幕同宽，而是从内容起始处起笔，
 * 由 [leadingInset] 控制（菜单行 58dp / 封面行 116dp）。
 */
@Composable
fun AppleSeparator(
    modifier: Modifier = Modifier,
    leadingInset: Dp = AppleDims.padding
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = leadingInset)
            .height(0.5.dp)
            .background(AppleTheme.colors.separator)
    )
}

/*
 * Apple 面板 / 弹窗 / 胶囊控件。替代 Material 的 ModalBottomSheet、AlertDialog、
 * FilterChip、Button 与 OutlinedTextField —— 这几类组件的几何（圆角、内边距、
 * 描边、浮动标签）在 iOS 版式里没有对应物。
 */

/** 品牌红上的文字恒为白色，不随日夜主题变化。 */
private val OnBrandLabel = Color(0xFFFFFFFF)

/** iOS 面板圆角，取 corner_radius_xl。 */
private val SheetShape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)

/** 面板顶部的抓手：36×5dp 的次级标签色横条。 */
@Composable
private fun AppleSheetHandle() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 36.dp, height = 5.dp)
                .background(AppleTheme.colors.tertiaryLabel, CircleShape)
        )
    }
}

/**
 * Apple 式底部面板：底色取 `background_color`，圆角 14dp，抓手用次级标签色。
 *
 * [content] 直接就是列内容，底部已处理系统导航栏 inset 与 16dp 余量。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppleSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = AppleTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        // 面板用自己的窗口，底下是 scrim 而不是壁纸层 —— 底色必须是实色，
        // 半透明会透出那层黑，观感发脏。
        containerColor = colors.background,
        contentColor = colors.label,
        scrimColor = Color.Black.copy(alpha = 0.4f),
        shape = SheetShape,
        dragHandle = { AppleSheetHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
            content = content
        )
    }
}

/** 面板标题：22sp 粗体 + 13sp 副标题。 */
@Composable
fun AppleSheetTitle(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    val colors = AppleTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp)
    ) {
        Text(text = title, style = AppleType.title2Emphasized, color = colors.label)
        if (subtitle != null) {
            Text(text = subtitle, style = AppleType.footnote, color = colors.secondaryLabel)
        }
    }
}

/**
 * 面板里的可点行：17sp 标题 + 13sp 副标题 + 可选行尾。
 *
 * 与 [AppleMenuRow] 的区别是没有图标、行高更矮 —— 面板是"选一项"的场景，
 * 不是资料库的入口列表。
 */
@Composable
fun AppleSheetRow(
    title: String,
    modifier: Modifier = Modifier,
    style: Style = Style,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier.appleStyleable(
            interaction = interaction,
            base = AppleStyles.sheetRow,
            style = style,
            onClick = onClick
        ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) {
            leading()
            Spacer(modifier = Modifier.width(12.dp))
        }
        AppleRowText(title = title, subtitle = subtitle, modifier = Modifier.weight(1f))
        if (trailing != null) {
            Spacer(modifier = Modifier.width(12.dp))
            trailing()
        }
    }
}

/** 胶囊筛选块。选中态用 label 反底，未选中是三级填充。 */
@Composable
fun AppleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: Style = Style,
    enabled: Boolean = true
) {
    val colors = AppleTheme.colors
    // 前景色仍在这里算：Style 的 contentColor 要靠样式继承下传，本轮没打开那个开关
    // （见 AppleStyles.kt 末尾）。容器外观（底色 / 圆角 / 高度 / 内边距）在 style 里。
    val foreground = when {
        !enabled -> colors.tertiaryLabel
        selected -> colors.background
        else -> colors.label
    }
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier.appleStyleable(
            interaction = interaction,
            base = AppleStyles.chip,
            style = style,
            onClick = onClick,
            enabled = enabled,
            selected = selected
        ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = AppleType.subhead,
            color = foreground,
            maxLines = 1
        )
    }
}

/** 胶囊动作按钮：实心为品牌红，否则为三级填充。高度取详情页动作条的 40dp。 */
@Composable
fun AppleActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: Style = Style,
    filled: Boolean = true,
    enabled: Boolean = true,
    icon: SymbolIconName? = null
) {
    val colors = AppleTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val foreground = if (filled) OnBrandLabel else colors.label
    Row(
        modifier = modifier.appleStyleable(
            interaction = interaction,
            base = if (filled) AppleStyles.actionFilled else AppleStyles.actionTonal,
            style = style,
            onClick = onClick,
            enabled = enabled
        ),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            M3SymbolIcon(
                name = icon,
                contentDescription = null,
                filled = true,
                tint = if (enabled) foreground else colors.tertiaryLabel,
                size = 18.dp
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = label,
            style = AppleType.subheadEmphasized,
            color = if (enabled) foreground else colors.tertiaryLabel,
            maxLines = 1
        )
    }
}

/** 圆角填充输入框，替代 OutlinedTextField（iOS 没有描边 + 浮动标签这套）。 */
@Composable
fun AppleTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    minHeight: Dp = 36.dp,
    keyboardType: KeyboardType = KeyboardType.Text,
    visualTransformation: VisualTransformation = VisualTransformation.None
) {
    val colors = AppleTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .clip(RoundedCornerShape(AppleDims.cornerS))
            .background(colors.fill)
            .padding(horizontal = 10.dp, vertical = if (singleLine) 0.dp else 8.dp),
        contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = singleLine,
            textStyle = LocalTextStyle.current.merge(AppleType.body).copy(color = colors.label),
            cursorBrush = SolidColor(colors.key),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            visualTransformation = visualTransformation
        )
        if (value.isEmpty() && placeholder.isNotEmpty()) {
            Text(
                text = placeholder,
                style = AppleType.body,
                color = colors.tertiaryLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** 行内文字动作：17sp + 可选前置图标，默认 key 色（破坏性动作传 systemRed）。 */
@Composable
fun AppleTextAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: SymbolIconName? = null,
    tint: Color = AppleTheme.colors.key
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            M3SymbolIcon(
                name = icon,
                contentDescription = null,
                filled = true,
                tint = tint,
                size = 18.dp
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(text = label, style = AppleType.body, color = tint, maxLines = 1)
    }
}

/**
 * iOS 式居中弹窗：270dp 宽、14dp 圆角、按钮之间用发丝线分隔。
 *
 * 与 AlertDialog 的区别就在这几处 —— Material 的版本是宽幅、圆角 28dp、按钮右对齐。
 */
@Composable
fun AppleAlert(
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    message: String? = null,
    dismissLabel: String? = null,
    confirmEnabled: Boolean = true,
    destructive: Boolean = false,
    content: (@Composable () -> Unit)? = null
) {
    val colors = AppleTheme.colors
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = modifier
                .width(270.dp)
                .clip(RoundedCornerShape(AppleDims.cornerXl))
                .background(colors.tertiaryBackground),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = AppleType.headline,
                color = colors.label,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp)
            )
            if (message != null) {
                Text(
                    text = message,
                    style = AppleType.footnote,
                    color = colors.label,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp)
                )
            }
            if (content != null) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    content()
                }
            } else {
                Spacer(modifier = Modifier.height(20.dp))
            }
            AppleSeparator(leadingInset = 0.dp)
            Row(modifier = Modifier.fillMaxWidth()) {
                if (dismissLabel != null) {
                    AppleAlertButton(
                        label = dismissLabel,
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .width(0.5.dp)
                            .height(44.dp)
                            .background(colors.separator)
                    )
                }
                AppleAlertButton(
                    label = confirmLabel,
                    onClick = onConfirm,
                    enabled = confirmEnabled,
                    destructive = destructive,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun AppleAlertButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    emphasized: Boolean = true,
    destructive: Boolean = false
) {
    val colors = AppleTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .height(44.dp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = if (emphasized) AppleType.headline else AppleType.body,
            color = when {
                !enabled -> colors.tertiaryLabel
                destructive -> colors.systemRed
                else -> colors.key
            },
            maxLines = 1
        )
    }
}
