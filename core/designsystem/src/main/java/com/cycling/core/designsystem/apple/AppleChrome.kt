package com.cycling.core.designsystem.apple

import android.animation.ValueAnimator
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cycling.core.designsystem.R
import com.cycling.core.designsystem.components.FlamingoIcon
import com.cycling.core.designsystem.components.M3Artwork
import com.cycling.core.designsystem.components.SymbolIconName
import com.kyant.backdrop.backdrops.LayerBackdrop

/**
 * 页面顶栏：状态栏间距 + 可选返回键 + 大标题。
 *
 * 直接塞进 `Scaffold(topBar = { ... })`：Scaffold 会用它的实际高度生成 `innerPadding`，
 * 因此页面内容一行都不用改，只换掉 Material 的 `MediumFlexibleTopAppBar` 即可。
 *
 * 与 Material 顶栏的区别：不做折叠（Apple 的 large title 是随内容滚走的，
 * 不是靠顶栏自身收缩），返回键与标题分两行。
 */
@Composable
fun AppleTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onNavigateBack: (() -> Unit)? = null,
    backContentDescription: String? = null,
    /** 返回键字形：多选态常换成关闭图标。 */
    backIcon: SymbolIconName = SymbolIconName.ArrowBack,
    actions: @Composable () -> Unit = {}
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
    ) {
        if (onNavigateBack != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppleGlassCircleButton(
                    elevated = true,
                    icon = backIcon,
                    contentDescription = backContentDescription,
                    onClick = onNavigateBack,
                    modifier = Modifier.padding(start = 4.dp),
                    tint = AppleTheme.colors.label
                )
            }
        }
        AppleLargeTitle(title = title, subtitle = subtitle, actions = actions)
    }
}

/**
 * 紧凑导航栏：44dp 高、返回键在左、标题居中 17sp、动作在右。
 *
 * 用于编辑类与二级页面（歌曲详情、歌词信息、全部歌曲）—— 这些页面主体已经是内容本身，
 * 再放一个 34sp 的大标题就是重复。
 *
 * [subtitle] 非空时标题下方补一行 caption1（如"123 首歌曲"），此时高度按内容自然撑开，
 * 最小仍是 44dp。
 */
@Composable
fun AppleCompactBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onNavigateBack: (() -> Unit)? = null,
    backContentDescription: String? = null,
    /** 返回键字形：多选态常换成关闭图标。 */
    backIcon: SymbolIconName = SymbolIconName.ArrowBack,
    actions: @Composable () -> Unit = {}
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .heightIn(min = 44.dp)
    ) {
        if (onNavigateBack != null) {
            AppleGlassCircleButton(
                elevated = true,
                icon = backIcon,
                contentDescription = backContentDescription,
                onClick = onNavigateBack,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 4.dp),
                tint = AppleTheme.colors.label
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 56.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = AppleType.headline,
                color = AppleTheme.colors.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = AppleType.caption1,
                    color = AppleTheme.colors.secondaryLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(
            modifier = Modifier.align(Alignment.CenterEnd),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            actions()
        }
    }
}

/**
 * 迷你播放器，照 mini_player.xml 还原。
 *
 * 几何全部来自资源：高度 48dp、左右边距 16dp、内边距 16dp、封面 30dp（圆角 5dp）、
 * 控件 32dp、容器是**胶囊**（corner_radius_pill = 80dp）。
 * 底色是 `drawBackdrop` 的液态玻璃（`vibrancy → blur(2dp) → lens(24dp, 24dp)` +
 * 高光 / 投影 / 内阴影，表面 52% 材质色），与底栏共用 `liquidBottomBar`。
 * 边缘不画 `border`：高光和投影已经是那道轮廓，再描一条会变成双线。
 * backdrop 由调用方（根布局）建好传进来 —— 记录范围要覆盖页面内容，不能包含这块玻璃本身。
 *
 * 注意：原布局里**没有进度条**，只有三段文本与两个 32dp 控件，所以这里也不放。
 */
@Composable
fun AppleMiniPlayer(
    backdrop: LayerBackdrop,
    artwork: String?,
    title: String,
    subtitle: String,
    isPlaying: Boolean,
    onPlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** 封面节点的额外修饰：播放页打开时要用它上报位置、并把封面让给飞行中的那一张。 */
    artworkModifier: Modifier = Modifier,
    /** 胶囊本体（不含左右外边距）的额外修饰：播放页收起时外壳要缩到这条胶囊上。 */
    barModifier: Modifier = Modifier
) {
    val colors = AppleTheme.colors
    val shape = RoundedCornerShape(AppleDims.cornerPill)
    val interaction = remember { MutableInteractionSource() }
    val pressProgress = rememberGlassPressProgress(interaction)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AppleDims.miniPlayerMargin)
            .height(AppleDims.miniPlayerHeight)
            .then(barModifier)
            // 玻璃胶囊：与底栏同一层材质，见 `liquidBottomBar`；按下时整条轻轻鼓起来。
            .liquidBottomBar(backdrop = backdrop, shape = shape, pressProgress = pressProgress)
            .border(AppleDims.hairline, colors.materialStroke, shape)
            .applePress(onClick = onClick, interaction = interaction)
            .padding(start = AppleDims.padding, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        M3Artwork(
            artwork = artwork,
            shape = RoundedCornerShape(AppleDims.cornerS),
            modifier = Modifier
                .size(AppleDims.miniPlayerThumbnail)
                .then(artworkModifier)
        )

        Spacer(modifier = Modifier.width(8.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = AppleType.caption1Emphasized,
                color = colors.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = AppleType.caption1,
                color = colors.secondaryLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        MiniPlayerButton(
            // Flamingo 的 mini_* 就是为这条 48dp 胶囊画的：三角与竖条的比例比大播放键粗一档，
            // 缩到 24dp 才不显细。
            icon = if (isPlaying) R.drawable.ic_flamingo_mini_pause else R.drawable.ic_flamingo_mini_play,
            contentDescription = stringResource(
                if (isPlaying) R.string.player_pause_desc else R.string.player_play_desc
            ),
            onClick = onPlayPause
        )
        MiniPlayerButton(
            icon = R.drawable.ic_flamingo_mini_fast_forward,
            contentDescription = stringResource(R.string.player_next_desc),
            onClick = onSkipNext
        )
    }
}

/** 32dp 控件，图标 24dp，与 mini_player_button_size 一致。 */
@Composable
private fun MiniPlayerButton(
    @DrawableRes icon: Int,
    contentDescription: String?,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(AppleDims.miniPlayerButton)
            .clip(RoundedCornerShape(AppleDims.cornerM))
            .applePress(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        FlamingoIcon(
            res = icon,
            contentDescription = contentDescription,
            tint = AppleTheme.colors.label,
            size = 24.dp
        )
    }
}

/**
 * 播放中的音柱，对应 `collection_page_list_item` 里的 `IndexDancingBarView`（最小宽度 24dp）。
 *
 * 只在**当前曲目**那一行渲染，因此常驻动画最多只有一条；暂停时调用方换回静态序号，
 * 不会出现"整页在跑动画"的情况。
 *
 * 系统动画缩放为 0（开发者选项 / 无障碍）时**不建** `rememberInfiniteTransition`，
 * 直接停在静态一帧 —— 常驻动画必须自己收口，见 `docs/design/motion.md`。
 */
@Composable
fun ApplePlayingBars(
    modifier: Modifier = Modifier,
    color: Color = AppleTheme.colors.systemRed,
    barCount: Int = 3
) {
    val flowing = ValueAnimator.getDurationScale() > 0f
    val transition = if (flowing) rememberInfiniteTransition(label = "playingBars") else null
    Row(
        modifier = modifier
            .width(24.dp)
            .height(16.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(barCount) { i ->
            val scale = if (transition != null) {
                // 每根柱子错开周期，避免整齐划一的"呼吸感"
                val animated by transition.animateFloat(
                    initialValue = 0.25f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 520 + i * 130, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "bar$i"
                )
                animated
            } else {
                StaticBarScales[i % StaticBarScales.size]
            }
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(16.dp * scale)
                    .background(color, RoundedCornerShape(1.5.dp))
            )
        }
    }
}

/** 系统关闭动画时停在这一帧：高低错落，仍然看得出是"音柱"。 */
private val StaticBarScales = floatArrayOf(0.55f, 1f, 0.7f)

/**
 * 右侧 A–Z 索引条，照 Apple Music 的 `FastScroller` 复刻。
 *
 * 规格取自 7.0.0-beta 的资源表：拇指 `fastscroller_bubble` 6×30dp（圆角 8dp）、
 * 拖动气泡 `fastscroller_handle` 80×80dp 圆、气泡文字 40sp、触摸带 100dp 宽。
 * 这里把触摸带收到 32dp（100dp 会白吃掉列表一列），视觉与手势区域一致。
 *
 * 字母**按屏高比例自适应**：整条占可用高度的 [IndexHeightFraction]，格高 = 该高度 / 字母数
 * （夹在 12–18dp），字号 = 格高 × 0.8（夹在 9–13sp）。字母少时自动撑开、26 个字母时自动收紧，
 * 不会出现"小屏太长、大屏太小"。
 *
 * 命中计算用 `(y / height × n)`：格子等高等距，与这条线性映射同源，
 * 所以手指在哪、气泡就出现在哪，不会有一格偏差。
 *
 * @param letters 当前曲库里真实存在的分区字母（不含空分区）
 * @param current 高亮的字母，由调用方按首个可见行推算
 * @param onLetterSelected 点到 / 拖到某个字母
 */
@Composable
fun AppleAlphabetIndex(
    letters: List<Char>,
    current: Char?,
    onLetterSelected: (Char) -> Unit,
    modifier: Modifier = Modifier
) {
    if (letters.isEmpty()) return

    val colors = AppleTheme.colors
    val density = LocalDensity.current
    var stripHeightPx by remember { mutableIntStateOf(0) }
    var draggingLetter by remember { mutableStateOf<Char?>(null) }

    BoxWithConstraints(
        modifier = modifier
            .width(IndexTouchWidth)
            .onSizeChanged { stripHeightPx = it.height }
            .pointerInput(letters) {
                // 命中公式与 Column 的等高等距排布一致：(i + 0.5) / n。
                fun letterAt(y: Float): Char? {
                    if (size.height <= 0) return null
                    val index = (y / size.height * letters.size).toInt()
                        .coerceIn(0, letters.lastIndex)
                    return letters[index]
                }

                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        letterAt(offset.y)?.let {
                            draggingLetter = it
                            onLetterSelected(it)
                        }
                    },
                    onDragEnd = { draggingLetter = null },
                    onDragCancel = { draggingLetter = null },
                    onVerticalDrag = { change, _ ->
                        change.consume()
                        letterAt(change.position.y)?.let {
                            if (it != draggingLetter) {
                                draggingLetter = it
                                onLetterSelected(it)
                            }
                        }
                    }
                )
            }
            .pointerInput(letters) {
                detectTapGestures { offset ->
                    val index = (offset.y / size.height * letters.size).toInt()
                        .coerceIn(0, letters.lastIndex)
                    onLetterSelected(letters[index])
                }
            }
    ) {
        // 格高按"整条占多高"反推，再夹在上下界里：字母少时自动撑开，26 个时自动收紧。
        // 字号跟着格高走，所以小屏不会显得太长、大屏也不会显得太小。
        val cellHeight = (maxHeight * (IndexHeightFraction / letters.size))
            .coerceIn(IndexCellMin, IndexCellMax)
        val fontSize = (cellHeight.value * IndexFontRatio).coerceIn(IndexFontMin, IndexFontMax).sp

        Column(
            verticalArrangement = Arrangement.spacedBy(0.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            letters.forEach { letter ->
                Box(
                    modifier = Modifier.height(cellHeight),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = letter.toString(),
                        color = if (letter == current) colors.label else colors.secondaryLabel,
                        fontSize = fontSize,
                        lineHeight = fontSize * 1.15f,
                        fontWeight = if (letter == current) FontWeight.SemiBold else FontWeight.Normal,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // 拖动气泡：贴在手边、跟着当前字母的纵向位置走。
        draggingLetter?.let { letter ->
            val index = letters.indexOf(letter)
            if (index >= 0 && stripHeightPx > 0) {
                val bubblePx = with(density) { BubbleSize.toPx() }
                val y = ((index + 0.5f) / letters.size * stripHeightPx - bubblePx / 2f)
                    .coerceIn(0f, (stripHeightPx - bubblePx).coerceAtLeast(0f))
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(x = -(bubblePx + with(density) { 8.dp.toPx() }).toInt(), y = y.toInt())
                        }
                        .size(BubbleSize)
                        .shadow(elevation = 12.dp, shape = CircleShape)
                        .background(colors.material, CircleShape)
                        .border(AppleDims.hairline, colors.materialStroke, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = letter.toString(),
                        color = colors.label,
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

/** 触摸带宽度。原版 100dp 是"透明命中区"，这里视觉与命中区合一，收到 32dp。 */
private val IndexTouchWidth = 32.dp

/** 单格高度的边界：太小点不中，太大整条又会被撑长。 */
private val IndexCellMin = 12.dp
private val IndexCellMax = 18.dp

/** 整条索引占可用高度的比例（格高 = 该高度 / 字母数，再夹到上面两条边界内）。 */
private const val IndexHeightFraction = 0.42f

/** 字号跟着格高走：字号 = 格高 × 该比例，再夹在 9–13sp。 */
private const val IndexFontRatio = 0.8f
private const val IndexFontMin = 9f
private const val IndexFontMax = 13f

/** 拖动气泡直径：`fastscroller_handle` 的 80×80dp。 */
private val BubbleSize = 80.dp
