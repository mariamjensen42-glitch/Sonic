@file:OptIn(ExperimentalFoundationStyleApi::class)

package com.cycling.core.designsystem.apple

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
import androidx.compose.foundation.style.selected
import androidx.compose.foundation.style.size
import androidx.compose.foundation.style.then
import androidx.compose.ui.unit.dp

/*
 * Apple 设计系统的 Style 层（Jetpack Compose Styles API，实验性）。
 *
 * 这一层接管的是「容器长什么样」：尺寸、形状、内边距、背景、交互态底色。
 * 文本内容（字号 / 字重 / 前景色）仍留在组件里，原因见文件末尾的说明。
 *
 * 与 AppleTheme 的分工：AppleTheme 是令牌（值），这里是组件样式（怎么用这些值）。
 * 组件不直接写 dp 或颜色，只 `styleable(styleState, AppleStyles.xxx, style)`，
 * 调用方可以传自己的 Style 覆盖 —— 后面的 Style 赢。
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

    /** 四宫格拼图：圆角 corner_radius_m，尺寸同样由调用方给。 */
    val artworkMosaic: Style = Style {
        shape(RoundedCornerShape(AppleDims.cornerM))
        clip(true)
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
