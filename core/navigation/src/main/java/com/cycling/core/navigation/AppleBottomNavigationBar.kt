@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.cycling.core.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.annotation.DrawableRes
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import com.cycling.core.designsystem.apple.AppleDims
import com.cycling.core.designsystem.apple.AppleTheme
import com.cycling.core.designsystem.apple.AppleType
import com.cycling.core.designsystem.apple.DampedDragAnimation
import com.cycling.core.designsystem.apple.liquidBottomBar
import com.cycling.core.designsystem.apple.liquidCaptureLayer
import com.cycling.core.designsystem.apple.applePress
import com.cycling.core.designsystem.apple.rememberGlassPressProgress
import com.cycling.core.designsystem.components.FlamingoIcon
import com.cycling.core.designsystem.R
import com.kyant.backdrop.backdrops.LayerBackdrop
import kotlin.math.roundToInt

/**
 * 一个顶级导航目标。
 */
data class BottomNavTab(
    val screen: NavKey,
    val label: String,
    /** 选中 / 未选中共用一张图：Apple Music 的 tab 图标本来就是同形，只换颜色。 */
    @DrawableRes val icon: Int
)

/**
 * 顶级目标的标签与图标。
 *
 * 顺序对齐设计稿：首页 / 发现 / 音乐库 / 设置。
 * 搜索不在这里：它是右侧那颗独立的圆形按钮，不是胶囊里的分栏。
 */
@Composable
fun rememberBottomNavTabs(): List<BottomNavTab> {
    val home = stringResource(R.string.nav_home)
    val discover = stringResource(R.string.nav_discover)
    val library = stringResource(R.string.nav_library)
    val settings = stringResource(R.string.nav_settings)
    return remember(home, discover, library, settings) {
        listOf(
            BottomNavTab(Screen.Home, home, R.drawable.ic_nav_home),
            // 发现 = 广场（QQ 音乐推荐歌单 / 榜单），只逛不写库（ADR-0003）。
            BottomNavTab(Screen.Square, discover, R.drawable.ic_nav_discover),
            // 音乐库这颗用的是 Flamingo 自己 tab 栏里的原图，不是手画的。
            BottomNavTab(Screen.Library, library, R.drawable.ic_flamingo_tab_library),
            // 设置升为 tab 后，首页顶部那颗齿轮就不需要了（设计稿里顶栏只有标题）。
            BottomNavTab(SettingsDestination.Main, settings, R.drawable.ic_nav_settings)
        )
    }
}

/** 胶囊高度，也是右侧圆形搜索钮的直径。 */
private val CapsuleHeight = 64.dp

/** 悬浮留白：左右各 16dp，与胶囊和圆形钮之间 8dp。 */
private val CapsuleSide = 16.dp
private val CapsuleGap = 8.dp

/**
 * 底部导航：iOS 26 Liquid Glass 的悬浮胶囊。
 *
 * 结构是「一条胶囊 + 一颗独立圆形按钮」，整体浮在内容之上，不占满整行：
 * ```
 *        ┌──────────────────────────┐  ┌───┐
 *        │  ⌂ 首页    ♪ 音乐库       │  │ 🔍 │
 *        └──────────────────────────┘  └───┘
 * ```
 * 胶囊与圆钮都是 64dp 高、全圆角，材质走 `liquidBottomBar`（高光 + 投影 + 内阴影自带的边缘），
 * 不另画 border。选中项用品牌红，其余压到三级标签色。
 * 迷你播放器在胶囊上方，同样浮着。
 */
@Composable
fun AppleBottomNavigationBar(
    backdrop: LayerBackdrop,
    currentTab: NavKey,
    onTabSelected: (NavKey) -> Unit,
    tabs: List<BottomNavTab>,
    visible: Boolean = true,
    miniPlayerVisible: Boolean = false,
    miniPlayerContent: @Composable () -> Unit = {},
    onSearchClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val motionScheme = MaterialTheme.motionScheme
    val colors = AppleTheme.colors
    val capsuleShape = RoundedCornerShape(percent = 50)

    // 每个 tab 各自一个 interaction，否则共用一个的话按下底色会同时亮起。
    val tabInteractions = remember(tabs.size) {
        List(tabs.size) { MutableInteractionSource() }
    }
    val selectedIndex = tabs.indexOfFirst { it.screen == currentTab }.coerceAtLeast(0)

    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = slideInVertically(animationSpec = motionScheme.slowSpatialSpec()) { it },
        exit = slideOutVertically(animationSpec = motionScheme.fastSpatialSpec()) { it }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            AnimatedVisibility(
                visible = miniPlayerVisible,
                enter = slideInVertically(animationSpec = motionScheme.defaultSpatialSpec()) { it } +
                    fadeIn(animationSpec = motionScheme.fastEffectsSpec()),
                exit = slideOutVertically(animationSpec = motionScheme.fastSpatialSpec()) { it } +
                    fadeOut(animationSpec = motionScheme.fastEffectsSpec())
            ) {
                Column {
                    miniPlayerContent()
                    Spacer(modifier = Modifier.height(CapsuleGap))
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = CapsuleSide, vertical = CapsuleGap),
                horizontalArrangement = Arrangement.spacedBy(CapsuleGap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(CapsuleHeight)
                        .liquidBottomBar(backdrop = backdrop, shape = capsuleShape)
                        .border(AppleDims.hairline, colors.materialStroke, capsuleShape)
                ) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val density = LocalDensity.current
                        val tabWidthPx = with(density) { (maxWidth / tabs.size).toPx() }
                        val scope = rememberCoroutineScope()
                        val currentOnTabSelected by rememberUpdatedState(onTabSelected)
                        val currentIndex by rememberUpdatedState(selectedIndex)

                        // 水珠的状态机：跟手拖动、松手吸到最近的一格（官方 DampedDragAnimation）。
                        val damped = remember(scope, tabs.size, tabWidthPx) {
                            DampedDragAnimation(
                                animationScope = scope,
                                initialValue = currentIndex.toFloat(),
                                valueRange = 0f..(tabs.size - 1).toFloat(),
                                visibilityThreshold = 0.001f,
                                initialScale = 1f,
                                pressedScale = 78f / 56f,
                                onDragStarted = {},
                                onDragStopped = {
                                    val target =
                                        targetValue.roundToInt().coerceIn(0, tabs.size - 1)
                                    animateToValue(target.toFloat())
                                    if (target != currentIndex) {
                                        currentOnTabSelected(tabs[target].screen)
                                    }
                                },
                                onDrag = { _, dragAmount ->
                                    updateValue(targetValue + dragAmount.x / tabWidthPx)
                                }
                            )
                        }
                        // 点击 tab / 路由变化时把水珠挪过去。
                        LaunchedEffect(currentIndex) {
                            damped.animateToValue(currentIndex.toFloat())
                        }

                        // 水珠垫在 tab 行**下面**：52% 的材质色一旦盖在图标上，
                        // 白底页面里选中项的图标和文字就被洗没了（真机实测）。
                        // 它只负责画，拖动/点击都交给上面那行。
                        Box(
                            modifier = Modifier
                                .graphicsLayer { translationX = damped.value * tabWidthPx }
                                .fillMaxWidth(1f / tabs.size)
                                .fillMaxHeight()
                                .padding(4.dp)
                                .liquidCaptureLayer(
                                    backdrop = backdrop,
                                    shape = capsuleShape,
                                    pressProgress = { damped.pressProgress },
                                    layerBlock = {
                                        scaleX = damped.scaleX
                                        scaleY = damped.scaleY
                                    }
                                )
                        )

                        // 拖动手势挂在整行上：任意 tab 上按下都能拖动，而 `inspectDragGestures`
                        // 不消费事件，子项的 clickable 照常收到点击。
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(damped.modifier),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            tabs.forEachIndexed { index, tab ->
                                val selected = tab.screen == currentTab
                                val tint = if (selected) colors.systemRed else colors.secondaryLabel
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(CapsuleHeight)
                                        .applePress(
                                            interaction = tabInteractions[index],
                                            onClick = { onTabSelected(tab.screen) }
                                        ),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    FlamingoIcon(
                                        res = tab.icon,
                                        contentDescription = tab.label,
                                        tint = tint,
                                        size = 22.dp
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = tab.label,
                                        style = AppleType.caption2,
                                        color = tint
                                    )
                                }
                            }
                        }
                    }
                }

                if (onSearchClick != null) {
                    val searchInteraction = remember { MutableInteractionSource() }
                    val searchPress = rememberGlassPressProgress(searchInteraction)
                    Box(
                        modifier = Modifier
                            .size(CapsuleHeight)
                            .liquidBottomBar(
                                backdrop = backdrop,
                                shape = CircleShape,
                                pressProgress = searchPress
                            )
                            .border(AppleDims.hairline, colors.materialStroke, CircleShape)
                            .applePress(onClick = onSearchClick, interaction = searchInteraction),
                        contentAlignment = Alignment.Center
                    ) {
                        FlamingoIcon(
                            res = R.drawable.ic_nav_search,
                            contentDescription = stringResource(R.string.search_icon_desc),
                            tint = colors.label,
                            size = 24.dp
                        )
                    }
                }
            }
        }
    }
}
