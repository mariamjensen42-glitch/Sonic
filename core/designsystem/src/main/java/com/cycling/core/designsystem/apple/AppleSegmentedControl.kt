package com.cycling.core.designsystem.apple

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** 分段控件高度。iOS 是 32dp，这里给到 36dp 照顾中文与 3x 屏。 */
private val SegmentedHeight = 36.dp

/** 选中胶囊相对容器四周的留白。 */
private val SegmentedIndicatorInset = 2.dp

/**
 * Apple 风格的分段控件：横向二选一 / 多选一的切换条。
 *
 * 之前用 Material 的 `SingleChoiceSegmentedButtonRow`，两个毛病：
 * 选中项左边挂一个 ✓ 图标（分类切换不需要「打勾」语义），以及分段之间那条竖分隔线
 * 加未选中段的描边，跟本项目其它 Apple 组件摆在一起时非常跳。
 *
 * 这里按 iOS 的做法重做：整条是一个圆角容器（`secondaryBackground`，明暗两套色板都正好是
 * iOS 分段控件的底色），选中项是一块更亮的胶囊，切换时胶囊滑动过去，文字颜色跟着渐变。
 *
 * @param items 每段的文字，顺序即从左到右。
 * @param selectedIndex 当前选中项下标；越界会被夹到合法范围。
 * @param onSelect 点击某一段时回调它的下标。
 */
@Composable
fun AppleSegmentedControl(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val colors = AppleTheme.colors
    val index = selectedIndex.coerceIn(0, items.lastIndex)

    BoxWithConstraints(
        modifier = modifier
            .height(SegmentedHeight)
            .background(colors.secondaryBackground, CircleShape)
    ) {
        val segmentWidth = maxWidth / items.size
        val segmentWidthPx = with(LocalDensity.current) { segmentWidth.toPx() }
        val animatedIndex by animateFloatAsState(
            targetValue = index.toFloat(),
            animationSpec = spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow),
            label = "segmentedIndicator"
        )

        // 选中胶囊：比容器亮一档的填充 + 一圈极淡的描边（iOS 深色模式也是这个层次）。
        Box(
            modifier = Modifier
                .graphicsLayer { translationX = animatedIndex * segmentWidthPx }
                .width(segmentWidth)
                .fillMaxHeight()
                .padding(SegmentedIndicatorInset)
                .background(colors.secondaryFill, CircleShape)
                .border(AppleDims.hairline, colors.quaternaryLabel, CircleShape)
        )

        Row(modifier = Modifier.fillMaxSize()) {
            items.forEachIndexed { itemIndex, title ->
                val selected = itemIndex == index
                val textColor by animateColorAsState(
                    targetValue = if (selected) colors.label else colors.secondaryLabel,
                    animationSpec = tween(durationMillis = 160),
                    label = "segmentedLabel"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .applePress(onClick = { onSelect(itemIndex) }),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        style = if (selected) AppleType.footnoteEmphasized else AppleType.footnote,
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
