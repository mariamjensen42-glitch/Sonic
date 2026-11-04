package com.cycling.core.designsystem.apple

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.merge

/**
 * 液态玻璃的两层材质，数值照搬 MeloX（`ui/glass/MeloXBackdropComponents.kt`）：
 * 面板一层、水珠的捕获层一层。**这两层不能互换** —— MeloX 的注释里记了真机排查过程：
 * 拿面板材质当捕获层，水珠会「只有下沿折射正确、顶沿糊、边缘多一圈唇线」。
 */
private const val SURFACE_ALPHA = 0.52f

/**
 * 面板表面色。
 *
 * 不用 MeloX 的 `lerp(White, surface, d)` —— 浅色端是**纯白**，叠在纯白的页面背景上
 * 等于隐形（连带着 52% 的浓度也没意义）。这里直接取 `AppleColors.material`
 * （浅 #F5F5F7 / 深 #262628），本身就比页面底色暗一档，玻璃才有边界。
 */
@Composable
fun liquidGlassSurfaceColor(): Color =
    AppleTheme.colors.material.copy(alpha = SURFACE_ALPHA)

/**
 * 底栏 / 迷你播放器 / 搜索钮的**面板**材质。
 *
 * 照搬 MeloX `meloXLiquidBottomBar`：
 * - `blur(2dp)`：MeloX 从官方 8dp 降到 2dp（要更透、少奶油感），面板与捕获层必须同值；
 * - `lens(24dp, 24dp)` 恒折，不乘按压进度；
 * - 高光 0.48（浅）/ 0.32（深），按压再加 0.30；
 * - shadow / innerShadow 都随按压变深；
 * - `layerBlock` 按压缩放 `1 + 16dp / width`。
 */
@Composable
fun Modifier.liquidBottomBar(
    backdrop: LayerBackdrop,
    shape: Shape,
    pressProgress: () -> Float = { 0f },
    /**
     * 按下时按控件宽度放大的量。底栏胶囊宽 64dp 高，16dp ≈ 25% 是 MeloX 的取值；
     * 40dp 的顶栏圆钮用同样的 16dp 会胀出 40%，把旁边的按钮挤掉，所以单独可调。
     */
    pressScale: Dp = 16.dp
): Modifier {
    val dark = AppleTheme.colors.label.luminance() > 0.5f
    val light = if (dark) 0.32f else 0.48f
    val surface = liquidGlassSurfaceColor()
    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            vibrancy()
            blur(2.dp.toPx())
            lens(24.dp.toPx(), 24.dp.toPx())
        },
        highlight = {
            Highlight.Default.copy(alpha = (light + 0.30f * pressProgress()).coerceAtMost(1f))
        },
        shadow = {
            Shadow(
                radius = 24.dp,
                color = Color.Black.copy(alpha = 0.12f),
                alpha = 0.08f + 0.22f * pressProgress()
            )
        },
        innerShadow = {
            InnerShadow(
                radius = 4.dp + 8.dp * pressProgress(),
                color = Color.Black.copy(alpha = 0.12f),
                alpha = 0.10f + 0.30f * pressProgress()
            )
        },
        layerBlock = {
            val progress = pressProgress()
            if (progress > 0.001f) {
                val scale = 1f + pressScale.toPx() / size.width.coerceAtLeast(1f) * progress
                scaleX = scale
                scaleY = scale
            }
        },
        onDrawSurface = { drawRect(surface) }
    )
}

/**
 * 小圆钮的液态玻璃材质。
 *
 * 底栏那条 64dp 胶囊用 [liquidBottomBar]：52% 实色填充 + 24dp 折射。44dp 的圆钮照搬
 * 会糊成一颗灰药丸 —— 折射半径相对尺寸太大，采到的是远处的深色，再叠上实色填充就是灰的。
 * 这里按小圆钮重做：
 * - `lens(8dp)`：折射半径按圆钮尺寸收，小圆钮只弯一点边；
 * - `blur(4dp)`：磨砂比底栏重一点，圆钮自身才立得住；
 * - **只铺 20% 本色**（不是底栏那种 52% 实色）：玻璃保持通透，质感靠边缘高光和投影撑，
 *   这一层薄霜正好是 iOS 磨砂玻璃的观感；
 * - 高光 0.45（浅）/ 0.32（深）：边缘那圈亮线是「玻璃感」的主要来源。
 */
@Composable
fun Modifier.liquidGlassButton(
    backdrop: LayerBackdrop,
    shape: Shape,
    pressProgress: () -> Float = { 0f }
): Modifier {
    val dark = AppleTheme.colors.label.luminance() > 0.5f
    val highlightAlpha = if (dark) 0.32f else 0.45f
    // 只铺一点点本色（20%）：全透明时圆钮在浅色封面上会「消失」，
    // 这一层薄霜正好是 iOS 那种磨砂玻璃的观感。
    val surfaceTint = AppleTheme.colors.material.copy(alpha = 0.20f)
    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            vibrancy()
            blur(4.dp.toPx())
            lens(8.dp.toPx(), 8.dp.toPx())
        },
        highlight = {
            Highlight.Default.copy(alpha = (highlightAlpha + 0.25f * pressProgress()).coerceAtMost(1f))
        },
        shadow = {
            Shadow(
                radius = 16.dp,
                color = Color.Black.copy(alpha = 0.14f),
                alpha = 0.10f + 0.20f * pressProgress()
            )
        },
        innerShadow = null,
        layerBlock = {
            val progress = pressProgress()
            if (progress > 0.001f) {
                val scale = 1f + 12.dp.toPx() / size.width.coerceAtLeast(1f) * progress
                scaleX = scale
                scaleY = scale
            }
        },
        // 只铺 20% 本色：圆钮有形，又不至于糊成灰药丸。
        onDrawSurface = { drawRect(surfaceTint) }
    )
}

/**
 * 水珠的**捕获层**材质（官方 `LiquidBottomTabs` 的隐形第二层）。
 *
 * 与 [liquidBottomBar] 的差别，就是 MeloX 记下来的那三条：`lens` 两个参数都乘
 * `pressProgress`（静息时是一扇干净的通光窗）、高光乘进度、**不带 shadow / innerShadow**
 * （否则顶沿会压出一条暗带、边缘多一圈唇线）。
 */
@Composable
fun Modifier.liquidCaptureLayer(
    backdrop: LayerBackdrop,
    shape: Shape,
    surfaceColor: Color = liquidGlassSurfaceColor(),
    pressProgress: () -> Float = { 0f },
    layerBlock: (GraphicsLayerScope.() -> Unit)? = null
): Modifier = drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
        val progress = pressProgress()
        vibrancy()
        blur(2.dp.toPx())
        if (progress > 0.001f) {
            lens(24.dp.toPx() * progress, 24.dp.toPx() * progress)
        }
    },
    highlight = { Highlight.Default.copy(alpha = pressProgress()) },
    shadow = null,
    innerShadow = null,
    layerBlock = layerBlock,
    onDrawSurface = { drawRect(surfaceColor) }
)

/**
 * 按压进度 0 → 1，喂给上面两个材质的 `pressProgress`。
 *
 * 返回 lambda 而不是 Float：写进 `layerBlock` / 效果 lambda 后只在绘制阶段读，
 * 不会引起重组。曲线取 MeloX 的 `spring(0.5f, 300f, 0.001f)`。
 */
@Composable
fun rememberGlassPressProgress(vararg interactions: InteractionSource): () -> Float {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(*interactions) {
        merge(*interactions.map { it.interactions }.toTypedArray()).collectLatest { event ->
            when (event) {
                is PressInteraction.Press -> progress.animateTo(1f, PressSpring)
                is PressInteraction.Release, is PressInteraction.Cancel ->
                    progress.animateTo(0f, PressSpring)
            }
        }
    }
    return remember(progress) { { progress.value } }
}

private val PressSpring =
    spring<Float>(dampingRatio = 0.5f, stiffness = 300f, visibilityThreshold = 0.001f)
