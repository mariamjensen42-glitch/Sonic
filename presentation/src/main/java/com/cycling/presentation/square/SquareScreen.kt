package com.cycling.presentation.square

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cycling.core.ui.apple.AppleCompactBar
import com.cycling.core.ui.apple.AppleDims
import com.cycling.core.ui.apple.AppleTheme
import com.cycling.core.ui.apple.AppleType
import com.cycling.core.ui.apple.appleBottomBarClearance
import com.cycling.core.ui.components.M3Artwork
import com.cycling.core.ui.components.SymbolIconName
import com.cycling.core.ui.theme.SonLayout
import com.cycling.core.ui.theme.SonSpacing
import com.cycling.domain.online.model.ChartUpdateFrequency
import com.cycling.presentation.R
import com.cycling.presentation.components.SonEmptyState
import com.cycling.presentation.components.SonLoadingState
import com.cycling.presentation.navigation.Screen
import java.util.Locale

/**
 * 歌单广场：QQ 音乐的推荐歌单与榜单。
 *
 * 只读页面 —— 浏览不写库（ADR-0001）。点卡片进详情，详情里才有导入动作。
 */
@Composable
fun SquareScreen(
    onNavigateBack: (() -> Unit)? = null,
    onNavigateToDetail: (Screen.SquareDetail) -> Unit,
    viewModel: SquareViewModel = hiltViewModel(),
    bottomPadding: Dp = 0.dp
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.uiEffect.collect { effect ->
            when (effect) {
                is SquareEffect.NavigateToDetail -> onNavigateToDetail(effect.destination)
                is SquareEffect.ShowToast -> Toast.makeText(
                    context,
                    context.getString(effect.message),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppleTheme.colors.pageBackground)
    ) {
        AppleCompactBar(
            title = stringResource(R.string.square_title),
            onNavigateBack = onNavigateBack,
            backContentDescription = stringResource(R.string.square_back_desc)
        )

        if (uiState.categories.size > 1) {
            CategorySwitcher(
                categories = uiState.categories.map { it.id to it.title },
                selectedId = uiState.selectedId,
                onSelect = { viewModel.handleIntent(SquareIntent.SelectCategory(it)) }
            )
        }

        val tab = uiState.selectedTab
        Box(modifier = Modifier.fillMaxSize()) {
            when {
                // 还没成功加载过（首帧 / 正在拉）就是转圈；失败文案优先于转圈。
                tab.errorMessage != null -> SonEmptyState(
                    icon = SymbolIconName.Error,
                    title = stringResource(tab.errorMessage!!),
                    subtitle = stringResource(R.string.square_error_hint),
                    actionLabel = stringResource(R.string.square_retry),
                    onAction = { viewModel.handleIntent(SquareIntent.Retry) }
                )

                !tab.hasLoaded -> SonLoadingState()

                tab.isEmpty -> SonEmptyState(
                    icon = SymbolIconName.QueueMusic,
                    title = stringResource(R.string.square_empty_title),
                    subtitle = stringResource(R.string.square_empty_subtitle)
                )

                else -> SquareGrid(
                    cards = tab.cards,
                    isRefreshing = tab.isRefreshing,
                    bottomPadding = bottomPadding,
                    onRefresh = { viewModel.handleIntent(SquareIntent.Refresh) },
                    onCardClick = { viewModel.handleIntent(SquareIntent.OpenCard(it)) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategorySwitcher(
    categories: List<Pair<String, String>>,
    selectedId: String,
    onSelect: (String) -> Unit
) {
    val selectedIndex = categories.indexOfFirst { it.first == selectedId }.coerceAtLeast(0)
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = SonLayout.screenMargin,
                end = SonLayout.screenMargin,
                top = SonSpacing.small,
                bottom = SonSpacing.mediumSmall
            )
    ) {
        categories.forEachIndexed { index, (id, title) ->
            SegmentedButton(
                selected = index == selectedIndex,
                onClick = { onSelect(id) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = categories.size),
                label = { Text(text = title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SquareGrid(
    cards: List<SquareCard>,
    isRefreshing: Boolean,
    bottomPadding: Dp,
    onRefresh: () -> Unit,
    onCardClick: (SquareCard) -> Unit
) {
    val gridState = rememberLazyGridState()
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = SonLayout.screenMargin,
                end = SonLayout.screenMargin,
                top = SonSpacing.extraSmall,
                // pushed 页面底栏已隐藏，但迷你播放器/手势条仍要留位置。
                bottom = appleBottomBarClearance() + bottomPadding
            ),
            verticalArrangement = Arrangement.spacedBy(SonLayout.gridGap),
            horizontalArrangement = Arrangement.spacedBy(SonLayout.gridGap)
        ) {
            items(cards, key = { it.id }) { card ->
                SquareCardItem(card = card, onClick = { onCardClick(card) })
            }
        }
    }
}

@Composable
private fun SquareCardItem(card: SquareCard, onClick: () -> Unit) {
    val colors = AppleTheme.colors
    Column(modifier = Modifier.clickable(onClick = onClick)) {
        M3Artwork(
            artwork = card.coverUrl,
            shape = RoundedCornerShape(AppleDims.cornerXl),
            placeholderIcon = if (card is SquareCard.Chart) {
                SymbolIconName.BarChart
            } else {
                SymbolIconName.QueueMusic
            },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
        )
        Spacer(Modifier.height(SonSpacing.small))
        Text(
            // 歌单名普遍很长（「2026抖音热歌｜爆款神曲收听破亿」），两行是能读全的上限。
            text = card.title,
            style = AppleType.subhead,
            color = colors.label,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = card.metaText(),
            style = AppleType.caption1,
            color = colors.secondaryLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 卡片的第二行：歌单报播放量，榜单报更新频率。 */
@Composable
private fun SquareCard.metaText(): String = when (this) {
    is SquareCard.Playlist -> stringResource(R.string.square_play_count, formatCount(playCount))
    is SquareCard.Chart -> when (updateFrequency) {
        ChartUpdateFrequency.DAILY -> stringResource(R.string.square_chart_daily)
        ChartUpdateFrequency.WEEKLY -> stringResource(R.string.square_chart_weekly)
        ChartUpdateFrequency.UNKNOWN -> updateTip.ifBlank {
            stringResource(R.string.square_play_count, formatCount(playCount))
        }
    }
}

/**
 * 播放量缩写：一万以上写成「12.3万」。
 *
 * QQ 的 `play_cnt` 常是七位数，整串塞进卡片会把标题挤掉；中文场景「万」比 k/M 更好读。
 */
internal fun formatCount(count: Long): String = when {
    count >= 100_000_000L -> String.format(Locale.CHINA, "%.1f亿", count / 100_000_000.0)
    count >= 10_000L -> String.format(Locale.CHINA, "%.1f万", count / 10_000.0)
    else -> count.toString()
}
