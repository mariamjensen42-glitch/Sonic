package com.cycling.feature.square

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cycling.core.designsystem.apple.AppleActionButton
import com.cycling.core.designsystem.apple.AppleCompactBar
import com.cycling.core.designsystem.apple.AppleTheme
import com.cycling.core.designsystem.apple.AppleType
import com.cycling.core.designsystem.components.SymbolIconName
import com.cycling.core.designsystem.theme.SonSpacing
import com.cycling.core.model.Song
import com.cycling.core.designsystem.R
import com.cycling.core.ui.components.CollectionDetailScreen
import com.cycling.core.ui.components.CollectionHeroStyle
import com.cycling.core.ui.components.CollectCollectionDetailEffects
import com.cycling.core.ui.components.SonEmptyState
import com.cycling.core.ui.components.SongQueueActions
import com.cycling.core.navigation.SquareDetailKind

/**
 * 广场歌单 / 榜单详情。
 *
 * 版式直接复用集合详情外壳（专辑 / 歌手 / 本地歌单都在用同一套）：
 * 歌单是「封面英雄区 + 封面行曲目」，榜单是「封面英雄区 + 带位次的曲目行」。
 * 本页不提供「播放全部」—— 队列还撑不住未解析的在线曲目（ADR-0003）。
 */
@Composable
fun SquareDetailScreen(
    viewModel: SquareDetailViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToPlayer: (Long) -> Unit,
    onPlayShuffled: (List<Song>) -> Unit,
    onNavigateToPlaylist: (Long) -> Unit,
    queueActions: SongQueueActions? = null,
    bottomPadding: Dp = 0.dp
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val screenState by viewModel.screenState.collectAsStateWithLifecycle()

    CollectCollectionDetailEffects(viewModel.uiEffect, onNavigateToPlayer, onPlayShuffled)

    LaunchedEffect(Unit) {
        viewModel.detailEffect.collect { effect ->
            when (effect) {
                is SquareDetailEffect.NavigateToPlaylist -> onNavigateToPlaylist(effect.playlistId)
            }
        }
    }

    val errorMessage = screenState.errorMessage
    if (errorMessage != null) {
        // 详情整页失败（歌单读不到 / 榜单接口挂了）：只留一条明确的错误 + 重试，
        // 不画一个空壳英雄区让人以为「这歌单本来就没歌」。
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(AppleTheme.colors.pageBackground)
        ) {
            AppleCompactBar(
                title = uiState.title ?: stringResource(R.string.square_detail_unknown),
                onNavigateBack = onNavigateBack,
                backContentDescription = stringResource(R.string.square_detail_back_desc)
            )
            SonEmptyState(
                icon = SymbolIconName.Error,
                title = stringResource(errorMessage),
                subtitle = stringResource(R.string.square_error_hint),
                actionLabel = stringResource(R.string.square_retry),
                onAction = { viewModel.handleIntent(SquareDetailIntent.Retry) }
            )
        }
        return
    }

    val isChart = viewModel.kind == SquareDetailKind.CHART
    CollectionDetailScreen(
        uiState = uiState,
        titleFallback = stringResource(R.string.square_detail_unknown),
        subtitle = uiState.subtitle.orEmpty(),
        // 顶栏换成 MeloX 的 58dp 工具条：不收起、不显大标题（与本地歌单一致）。
        topBarCollapse = false,
        heroStyle = CollectionHeroStyle.CenteredCover,
        // 榜单的位次就是列表顺序；歌单按 MeloX 排版，行首是封面。
        showTrackNumbers = isChart,
        headerMeta = listOf(
            stringResource(R.string.square_detail_song_count, uiState.songs.size)
        ),
        placeholderIcon = if (isChart) SymbolIconName.BarChart else SymbolIconName.QueueMusic,
        backContentDescription = stringResource(R.string.square_detail_back_desc),
        onNavigateBack = onNavigateBack,
        onIntent = viewModel::handleCollectionIntent,
        bottomPadding = bottomPadding,
        queueActions = queueActions,
        // 歌单可混合歌手，副标题保留歌手名；榜单同样需要这一行（展示时长）。
        songSubtitle = { it.artist },
        headerExtra = {
            // 榜单是平台侧的榜单，没有「导入成本地歌单」这回事。
            if (!isChart) {
                ImportRow(
                    isImporting = screenState.isImporting,
                    done = screenState.importDone,
                    total = screenState.importTotal,
                    onImport = { viewModel.handleIntent(SquareDetailIntent.ImportToLibrary) }
                )
            }
        },
        emptyText = stringResource(R.string.square_detail_empty)
    )
}

/** 头部附加区：「导入到本地歌单」+ 进度。 */
@Composable
private fun ImportRow(
    isImporting: Boolean,
    done: Int,
    total: Int,
    onImport: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        AppleActionButton(
            label = stringResource(R.string.square_detail_import),
            onClick = onImport,
            enabled = !isImporting,
            icon = SymbolIconName.PlaylistAdd,
            // 不撑满整行：整条红底横贯屏幕比上面的「播放」胶囊还抢戏，
            // 导入是次级动作 —— 收成内容宽的胶囊，居中放在封面下方。
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        if (isImporting) {
            Spacer(Modifier.height(SonSpacing.small))
            Text(
                text = if (total > 0) {
                    stringResource(R.string.square_detail_importing, done, total)
                } else {
                    stringResource(R.string.mymusic_import_fetching)
                },
                style = AppleType.footnote,
                color = AppleTheme.colors.secondaryLabel,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SonSpacing.extraSmall)
            )
        }
    }
}
