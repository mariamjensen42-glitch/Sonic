@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.cycling.feature.songdetail

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cycling.core.designsystem.apple.appleBottomBarClearance
import com.cycling.core.designsystem.apple.AppleActionButton
import com.cycling.core.designsystem.apple.AppleAlert
import com.cycling.core.designsystem.apple.AppleDims
import com.cycling.core.designsystem.apple.AppleGlassCircleButton
import com.cycling.core.designsystem.apple.AppleGroupedSection
import com.cycling.core.designsystem.apple.AppleSettingsSeparator
import com.cycling.core.designsystem.apple.AppleTextAction
import com.cycling.core.designsystem.apple.AppleTextField
import com.cycling.core.designsystem.apple.AppleTheme
import com.cycling.core.designsystem.apple.AppleType
import com.cycling.core.designsystem.apple.applePress
import com.cycling.core.designsystem.components.M3SymbolIcon
import com.cycling.core.designsystem.components.SymbolIconName
import com.cycling.core.designsystem.components.M3Artwork
import com.cycling.core.designsystem.theme.SonColorFieldFill
import com.cycling.core.designsystem.theme.SonSizes
import com.cycling.core.designsystem.theme.SonLayout
import com.cycling.core.designsystem.theme.SonSpacing
import com.cycling.core.model.AudioMetadata
import com.cycling.core.model.Song
import com.cycling.core.designsystem.R
import com.cycling.core.ui.components.LyricsCandidatesSheet
import com.cycling.core.ui.components.PlaylistPickerDialog
import com.cycling.core.ui.components.SonLoadingState
import com.cycling.core.ui.components.formatDuration
import com.cycling.core.ui.components.rememberLoadingIndicatorVisible
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * 歌曲详情页的版式与专辑 / 歌手 / 歌单详情同源：
 *
 * - 沉浸式头部：色面 + 居中封面 + 标题 + 动作行，全部随内容滚动，顶栏是**透明浮层**。
 *   旧版用实色 AppleCompactBar，会在色面顶端切出一条硬边，看起来不像同一套页面。
 * - 折叠顶栏：滚过 hero 后标题（带封面缩略图）淡入，同时一层页面底色淡入托住白字。
 * - hero 几何取自歌单详情的英雄区（`MeloXPlaylistHero`）：封面 min(屏宽 × 0.68, 300dp)、
 *   圆角 12dp、投影 18dp；动作区是「圆钮 + 胶囊 + 圆钮」，不再是一排等高的矮按钮。
 * - 属性区改用分组卡片（`AppleGroupedSection`）+ 缩进分隔线，与设置类二级页一致。
 */

/** hero 封面宽度占比与上限，与歌单详情英雄区同一组几何。 */
private const val HeroArtworkRatio = 0.68f
private val HeroArtworkMaxSize = 300.dp
private val HeroArtworkCorner = 12.dp
private val HeroArtworkShadow = 18.dp

/** hero 动作区的两种尺寸：圆钮 54dp、播放胶囊 140×50（圆角取高度的一半）。 */
private val HeroActionSize = 54.dp
private val HeroPlayPillWidth = 140.dp
private val HeroPlayPillHeight = 50.dp

/** 歌词折叠时显示的行数：大约一屏，再多就会把下面的信息区推得太远。 */
private const val CollapsedLyricsLines = 12

/** 顶栏标题开始 / 完成显现的折叠进度。 */
private const val TopBarTitleFadeStart = 0.42f
private const val TopBarTitleFadeEnd = 0.72f

/** 顶栏底色加速比：必须早于标题显形，否则白字会落在半透明底上。 */
private const val TopBarBandRamp = 1.6f

@Composable
fun SongDetailScreen(
    onNavigateBack: () -> Unit,
    onNavigateToPlayer: (Long) -> Unit,
    onNavigateToTagEditor: (Long) -> Unit = {},
    onNavigateToApiKeyConfig: () -> Unit = {},
    viewModel: SongDetailViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // The photo picker returns a URI whose read grant only lives as long as this process; the
    // repository copies the bytes into app-private storage right away, so that is enough.
    val coverImagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { viewModel.handleIntent(SongDetailIntent.ApplyLocalCover(it.toString())) }
    }

    LaunchedEffect(Unit) {
        viewModel.uiEffect.collect { effect ->
            when (effect) {
                is SongDetailEffect.NavigateToPlayer -> onNavigateToPlayer(effect.songId)
                is SongDetailEffect.ShowCopiedMessage -> {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val clip = ClipData.newPlainText("Song Path", context.getString(effect.message))
                    clipboard.setPrimaryClip(clip)
                }
                is SongDetailEffect.ShowError -> {
                    Toast.makeText(context, context.getString(effect.message), Toast.LENGTH_LONG).show()
                }
                is SongDetailEffect.ShowToast -> {
                    Toast.makeText(context, context.getString(effect.message), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    if (uiState.showDiscardDialog) {
        DiscardChangesDialog(
            onDiscard = { viewModel.handleIntent(SongDetailIntent.DiscardChanges) },
            onKeepEditing = { viewModel.handleIntent(SongDetailIntent.KeepEditing) }
        )
    }

    val scrollState = rememberScrollState()
    // 折叠进度按 hero 的**实测高度**归一：标题可能一行也可能两行，写死高度会让顶栏提前抢跑。
    // 它只在顶栏与那层底色的绘制阶段被读取 —— 在页面级组合里读会让整页每帧重组。
    var heroHeightPx by remember { mutableIntStateOf(0) }
    val collapse = remember {
        derivedStateOf {
            (scrollState.value.toFloat() / heroHeightPx.coerceAtLeast(1)).coerceIn(0f, 1f)
        }
    }
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Scaffold(
        containerColor = AppleTheme.colors.pageBackground,
        // 内容自行处理状态栏：色面必须一路铺到屏幕顶端，沿用默认 inset 会在封面上面留一条空白带。
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            SongDetailTopBar(
                title = if (uiState.isEditMode) {
                    stringResource(R.string.song_detail_title_edit)
                } else {
                    uiState.song?.title ?: stringResource(R.string.song_detail_title_view)
                },
                artwork = uiState.song?.albumArt,
                isEditMode = uiState.isEditMode,
                collapse = collapse,
                onNavigateBack = {
                    if (uiState.isEditMode) {
                        viewModel.handleIntent(SongDetailIntent.ExitEditMode)
                    } else {
                        onNavigateBack()
                    }
                },
                backContentDescription = stringResource(R.string.song_detail_back_desc),
                actions = {
                    if (uiState.isEditMode) {
                        if (uiState.isSaving) {
                            Box(
                                modifier = Modifier.padding(end = SonSpacing.medium),
                                contentAlignment = Alignment.Center
                            ) {
                                LoadingIndicator(modifier = Modifier.size(SonSizes.iconMedium))
                            }
                        } else {
                            AppleGlassCircleButton(
                                elevated = true,
                                icon = SymbolIconName.Check,
                                contentDescription = stringResource(R.string.song_detail_save_desc),
                                onClick = { viewModel.handleIntent(SongDetailIntent.SaveChanges) },
                                tint = AppleTheme.colors.key,
                                enabled = uiState.hasChanges
                            )
                        }
                    } else if (uiState.song != null) {
                        AppleGlassCircleButton(
                            elevated = true,
                            icon = SymbolIconName.Edit,
                            contentDescription = stringResource(R.string.song_detail_edit_desc),
                            onClick = { viewModel.handleIntent(SongDetailIntent.EnterEditMode) },
                            tint = AppleTheme.colors.key
                        )
                    }
                }
            )
        }
    ) { _ ->
        val song = uiState.song
        Box(modifier = Modifier.fillMaxSize()) {
            when {
                // 歌曲详情来自 Room，几乎瞬间就到：延迟现身，避免每进一次都闪一帧转圈。
                uiState.isLoading -> SonLoadingState()

                song != null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                    ) {
                        if (uiState.isEditMode) {
                            EditModeContent(
                                song = song,
                                uiState = uiState,
                                onIntent = viewModel::handleIntent
                            )
                        } else {
                            ViewModeContent(
                                song = song,
                                uiState = uiState,
                                onPlay = { viewModel.handleIntent(SongDetailIntent.PlaySong) },
                                onFavorite = { viewModel.handleIntent(SongDetailIntent.ToggleFavorite) },
                                onAddToPlaylist = { viewModel.handleIntent(SongDetailIntent.AddToPlaylist) },
                                onEditLyrics = { viewModel.handleIntent(SongDetailIntent.EnterEditMode) },
                                onShowLyricsInfo = { viewModel.handleIntent(SongDetailIntent.OpenLyricsInfo) },
                                onHeroHeightChanged = { heroHeightPx = it }
                            )
                        }
                    }
                }
            }

            // 顶栏底色：滚到 hero 之外时由这层页面底色接管，标题才不会落在色面上。
            // alpha 在绘制阶段读折叠进度，滚动时不触发重组。
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(statusBarTop + SonSizes.shortNavigationBarHeight)
                    .graphicsLayer {
                        alpha = if (uiState.isEditMode) {
                            1f
                        } else {
                            (collapse.value * TopBarBandRamp).coerceIn(0f, 1f)
                        }
                    }
                    .background(AppleTheme.colors.pageBackground)
            )
        }
    }

    PlaylistPickerDialog(
        visible = uiState.showAddToPlaylistDialog,
        playlists = uiState.playlists,
        onDismiss = { viewModel.handleIntent(SongDetailIntent.DismissAddToPlaylistDialog) },
        onPlaylistSelected = { playlistId ->
            viewModel.handleIntent(SongDetailIntent.AddToPlaylistTo(playlistId))
        },
        onCreateNewPlaylist = { viewModel.handleIntent(SongDetailIntent.CreatePlaylistAndAddSong(it)) }
    )

    if (uiState.showLyricsCandidates) {
        LyricsCandidatesSheet(
            candidates = uiState.lyricsCandidates,
            isLoading = uiState.isLoadingLyricsCandidates,
            onSelect = { viewModel.handleIntent(SongDetailIntent.SelectLyricsCandidate(it)) },
            onDismiss = { viewModel.handleIntent(SongDetailIntent.DismissLyricsCandidates) },
            hintRes = R.string.song_detail_lyrics_candidates_hint
        )
    }

    if (uiState.showLyricsInfoDialog) {
        LyricsInfoDialog(
            info = uiState.lyricsInfo,
            editable = uiState.isEditMode,
            onApplyMetadata = { viewModel.handleIntent(SongDetailIntent.ApplyLyricsMetadata(it)) },
            onFillSongInfo = { viewModel.handleIntent(SongDetailIntent.FillSongInfoFromLyricsMetadata(it)) },
            onDismiss = { viewModel.handleIntent(SongDetailIntent.DismissLyricsInfo) }
        )
    }

    if (uiState.showCoverPicker) {
        CoverPickerSheet(
            candidates = uiState.onlineCandidates,
            isLoading = uiState.isLoadingOnlineCandidates,
            isApplying = uiState.isApplyingCover,
            hasCustomCover = uiState.song?.hasCustomAlbumArt == true,
            onPickLocal = {
                coverImagePicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onRetry = { viewModel.handleIntent(SongDetailIntent.RetryOnlineSearch) },
            onClear = { viewModel.handleIntent(SongDetailIntent.ClearCustomCover) },
            onSelectCandidate = { viewModel.handleIntent(SongDetailIntent.SelectCoverCandidate(it)) },
            onDismiss = { viewModel.handleIntent(SongDetailIntent.DismissCoverPicker) }
        )
    }

    if (uiState.showMetadataCandidates) {
        MetadataCandidatesSheet(
            candidates = uiState.onlineCandidates,
            isLoading = uiState.isLoadingOnlineCandidates,
            onSelect = { viewModel.handleIntent(SongDetailIntent.SelectMetadataCandidate(it)) },
            onRetry = { viewModel.handleIntent(SongDetailIntent.RetryOnlineSearch) },
            onDismiss = { viewModel.handleIntent(SongDetailIntent.DismissMetadataCandidates) }
        )
    }
}

/**
 * 透明浮层顶栏：返回 / 动作用实底玻璃圆钮（压在色面上也看得见），
 * 标题（带封面缩略图）随折叠淡入。与合集详情页的浮层顶栏是同一套行为。
 *
 * [collapse] 传 [androidx.compose.runtime.State] 而不是 Float：折叠进度每帧都在变，
 * 只有顶栏这一小块需要重组，页面其余部分不受影响。
 */
@Composable
private fun SongDetailTopBar(
    title: String,
    artwork: String?,
    isEditMode: Boolean,
    collapse: State<Float>,
    onNavigateBack: () -> Unit,
    backContentDescription: String,
    actions: @Composable () -> Unit
) {
    // 编辑态没有 hero：顶栏是常驻实底，标题一直显示。
    val titleAlpha = if (isEditMode) {
        1f
    } else {
        ((collapse.value - TopBarTitleFadeStart) / (TopBarTitleFadeEnd - TopBarTitleFadeStart))
            .coerceIn(0f, 1f)
    }

    CenterAlignedTopAppBar(
        title = {
            if (titleAlpha > 0f) {
                Row(
                    modifier = Modifier.graphicsLayer { alpha = titleAlpha },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isEditMode) {
                        M3Artwork(
                            artwork = artwork,
                            shape = RoundedCornerShape(AppleDims.cornerS),
                            placeholderIcon = SymbolIconName.MusicNote,
                            modifier = Modifier.size(SonSizes.appBarArtwork)
                        )
                        Spacer(modifier = Modifier.width(SonSpacing.small))
                    }
                    Text(
                        text = title,
                        style = AppleType.subheadEmphasized,
                        color = AppleTheme.colors.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        navigationIcon = {
            AppleGlassCircleButton(
                elevated = true,
                icon = SymbolIconName.ArrowBack,
                contentDescription = backContentDescription,
                onClick = onNavigateBack,
                tint = AppleTheme.colors.label
            )
        },
        actions = { actions() },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = Color.Transparent,
            navigationIconContentColor = AppleTheme.colors.label,
            titleContentColor = AppleTheme.colors.label,
            actionIconContentColor = AppleTheme.colors.label
        )
    )
}

@Composable
private fun ViewModeContent(
    song: Song,
    uiState: SongDetailUiState,
    onPlay: () -> Unit,
    onFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onEditLyrics: () -> Unit,
    onShowLyricsInfo: () -> Unit,
    onHeroHeightChanged: (Int) -> Unit
) {
    SongHero(
        song = song,
        isFavorite = uiState.isFavorite,
        onPlay = onPlay,
        onFavorite = onFavorite,
        onAddToPlaylist = onAddToPlaylist,
        onHeightChanged = onHeroHeightChanged
    )

    // 歌词排在信息之前：它是这首歌的内容，下面的时长、比特率只是文件属性。
    LyricsSection(
        lyrics = uiState.lyrics,
        isLoading = uiState.isLoadingLyrics,
        onEditLyrics = onEditLyrics,
        onShowLyricsInfo = onShowLyricsInfo
    )

    SongInfoSection(song = song, audioMetadata = uiState.audioMetadata)

    // 列表底部预留浮动导航栏空间。
    Spacer(modifier = Modifier.height(appleBottomBarClearance()))
}

/**
 * 英雄区：色面铺满整个 hero（封面 + 标题 + 动作行），封面居中、标题在下方。
 *
 * 色面用 [SonColorFieldFill] 而不是固定高度的 [com.cycling.core.designsystem.theme.SonColorFieldBackground]：
 * hero 高度取决于标题行数，固定高度只能估算，估短了光晕就会在动作区上方提前收掉。
 */
@Composable
private fun SongHero(
    song: Song,
    isFavorite: Boolean,
    onPlay: () -> Unit,
    onFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onHeightChanged: (Int) -> Unit
) {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { onHeightChanged(it.height) }
    ) {
        val artworkSize = minOf(maxWidth * HeroArtworkRatio, HeroArtworkMaxSize)

        SonColorFieldFill(modifier = Modifier.matchParentSize())

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    // 16dp 而不是 24：动作区固定 276dp 宽（54 + 14 + 140 + 14 + 54），
                    // 320dp 宽的机型上留 24 会被挤掉。
                    start = SonSpacing.medium,
                    end = SonSpacing.medium,
                    // 顶栏是浮层：内容从它下面开始，色面本身仍铺到屏幕顶端。
                    top = statusBarTop + SonSizes.shortNavigationBarHeight + SonSpacing.mediumSmall,
                    bottom = 22.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 投影留在裁剪之外：写进 M3Artwork 的 clip 里会被一起裁掉。
            Box(
                modifier = Modifier
                    .size(artworkSize)
                    .shadow(
                        elevation = HeroArtworkShadow,
                        shape = RoundedCornerShape(HeroArtworkCorner),
                        clip = false
                    )
            ) {
                M3Artwork(
                    artwork = song.albumArt,
                    placeholderIcon = SymbolIconName.MusicNote,
                    shape = RoundedCornerShape(HeroArtworkCorner),
                    modifier = Modifier.fillMaxSize()
                )
            }

            Text(
                text = song.title,
                style = AppleType.title2Emphasized,
                color = AppleTheme.colors.label,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(
                    start = SonSpacing.small,
                    end = SonSpacing.small,
                    top = SonSpacing.large
                )
            )

            Text(
                text = song.artist,
                style = AppleType.body,
                color = AppleTheme.colors.secondaryLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp)
            )

            HeroMetaLine(song = song)

            HeroActions(
                isFavorite = isFavorite,
                onPlay = onPlay,
                onFavorite = onFavorite,
                onAddToPlaylist = onAddToPlaylist
            )
        }
    }
}

/** 元数据行：「专辑 · 时长 · 格式」，与歌单详情的 hero 元数据行同一个位置和字阶。 */
@Composable
private fun HeroMetaLine(song: Song) {
    val unknown = stringResource(R.string.song_detail_unknown)
    // 认不出来的 mimeType 不往这行塞：它会变成 "audio/x-..." 这种半截字符串。
    val format = getFormatFromMimeType(song.mimeType, unknown)
        .takeIf { '/' !in it && it != unknown }
    val meta = listOfNotNull(
        song.album.takeIf { it.isNotBlank() },
        if (song.duration > 0) formatDuration(song.duration) else null,
        format
    ).joinToString(" · ")

    if (meta.isNotBlank()) {
        Text(
            text = meta,
            style = AppleType.footnote,
            color = AppleTheme.colors.tertiaryLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

/**
 * 动作区：「圆钮 + 胶囊 + 圆钮」，几何取自歌单详情英雄区（54 / 140×50 / 54，间隔 14）。
 * 播放仍是唯一的填充主按钮，用品牌红 —— 与合集页的动作簇保持同一套配色。
 */
@Composable
private fun HeroActions(
    isFavorite: Boolean,
    onPlay: () -> Unit,
    onFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit
) {
    Row(
        modifier = Modifier.padding(top = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        HeroCircleButton(
            icon = SymbolIconName.Favorite,
            filled = isFavorite,
            tint = if (isFavorite) AppleTheme.colors.systemRed else AppleTheme.colors.label,
            contentDescription = if (isFavorite) {
                stringResource(R.string.player_unfavorite_desc)
            } else {
                stringResource(R.string.player_favorite_desc)
            },
            onClick = onFavorite
        )

        Row(
            modifier = Modifier
                .width(HeroPlayPillWidth)
                .height(HeroPlayPillHeight)
                .clip(RoundedCornerShape(HeroPlayPillHeight / 2))
                .background(AppleTheme.colors.systemRed)
                .applePress(onClick = onPlay),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            M3SymbolIcon(
                name = SymbolIconName.PlayArrow,
                contentDescription = null,
                filled = true,
                tint = Color.White,
                size = SonSizes.iconSmall
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = stringResource(R.string.song_detail_play),
                style = AppleType.button,
                color = Color.White
            )
        }

        HeroCircleButton(
            icon = SymbolIconName.PlaylistAdd,
            filled = true,
            tint = AppleTheme.colors.label,
            contentDescription = stringResource(R.string.song_detail_add_to_playlist_desc),
            onClick = onAddToPlaylist
        )
    }
}

/** hero 里的圆钮：54dp、`fill` 托底，图标 26dp —— 与胶囊同一视觉重量。 */
@Composable
private fun HeroCircleButton(
    icon: SymbolIconName,
    filled: Boolean,
    tint: Color,
    contentDescription: String?,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(HeroActionSize)
            .clip(CircleShape)
            .background(AppleTheme.colors.fill)
            .applePress(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        M3SymbolIcon(
            name = icon,
            contentDescription = contentDescription,
            filled = filled,
            tint = tint,
            size = 26.dp
        )
    }
}

/**
 * 歌词只读区。
 *
 * 折叠而不是全展开：一首歌的歌词往往比页面其余部分加起来还长，默认摊开会把音频信息、文件信息
 * 挤到很远的地方。阈值之外给一个展开按钮，两种需求都能满足。
 *
 * 标题右侧的「歌词信息」是整个歌词区块的入口：来源、格式、行数与 LRC 头部标签都在那个面板里，
 * 页面上不再摊开第二套信息行。
 */
@Composable
private fun LyricsSection(
    lyrics: List<LyricsDisplayLine>,
    isLoading: Boolean,
    onEditLyrics: () -> Unit,
    onShowLyricsInfo: () -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SonLayout.screenMargin)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = SonLayout.sectionTitleGap),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionTitle(text = stringResource(R.string.song_detail_section_lyrics))
            AppleTextAction(
                label = stringResource(R.string.song_detail_lyrics_info),
                icon = SymbolIconName.Checklist,
                onClick = onShowLyricsInfo
            )
        }

        when {
            // 歌词通常来自本地 sidecar / 内嵌标签 / 缓存，瞬间就到；真去网络查时才值得显示转圈。
            lyrics.isEmpty() && isLoading -> if (rememberLoadingIndicatorVisible()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = SonSpacing.large),
                    contentAlignment = Alignment.Center
                ) {
                    LoadingIndicator(modifier = Modifier.size(SonSizes.iconLarge))
                }
            }

            lyrics.isEmpty() -> EmptyLyrics(onEditLyrics = onEditLyrics)

            else -> {
                val visible = if (expanded) lyrics else lyrics.take(CollapsedLyricsLines)
                Column(verticalArrangement = Arrangement.spacedBy(SonSpacing.small)) {
                    visible.forEach { line ->
                        LyricsLine(line = line)
                    }
                }

                if (lyrics.size > CollapsedLyricsLines) {
                    AppleTextAction(
                        label = stringResource(
                            if (expanded) R.string.song_detail_lyrics_collapse
                            else R.string.song_detail_lyrics_expand
                        ),
                        onClick = { expanded = !expanded },
                        modifier = Modifier.padding(top = SonSpacing.small)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(SonSpacing.medium))
    }
}

@Composable
private fun LyricsLine(line: LyricsDisplayLine) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = line.text,
            style = AppleType.body,
            color = AppleTheme.colors.label
        )
        line.translation?.takeIf { it.isNotBlank() }?.let { translation ->
            Text(
                text = translation,
                style = AppleType.footnote,
                color = AppleTheme.colors.secondaryLabel
            )
        }
    }
}

/** 空态不是一句「暂无歌词」就完事：这里正是用户想补一份歌词时会看到的地方。 */
@Composable
private fun EmptyLyrics(onEditLyrics: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.song_detail_lyrics_empty),
            style = AppleType.footnote,
            color = AppleTheme.colors.secondaryLabel
        )
        Spacer(modifier = Modifier.height(SonSpacing.extraSmall))
        AppleTextAction(
            label = stringResource(R.string.song_detail_lyrics_add),
            icon = SymbolIconName.Edit,
            onClick = onEditLyrics
        )
    }
}

@Composable
private fun EditModeContent(
    song: Song,
    uiState: SongDetailUiState,
    onIntent: (SongDetailIntent) -> Unit
) {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SonLayout.screenMargin)
            .padding(top = statusBarTop + SonSizes.shortNavigationBarHeight + SonSpacing.mediumSmall)
    ) {
        M3Artwork(
            artwork = song.albumArt,
            placeholderIcon = SymbolIconName.MusicNote,
            shape = RoundedCornerShape(AppleDims.cornerL),
            modifier = Modifier
                .size(SonSizes.headerArtwork)
                .align(Alignment.CenterHorizontally)
        )

        // 封面是立即生效的一次选择，没有草稿状态，所以入口放在封面上而不是表单末尾。
        AppleTextAction(
            label = stringResource(R.string.song_detail_cover_manage),
            icon = SymbolIconName.Edit,
            onClick = { onIntent(SongDetailIntent.OpenCoverPicker) },
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )

        // 在线信息与封面共用同一批目录搜索结果：这里只把文本字段填进下面的表单，封面仍由上面的
        // 「更换封面」负责，两个动作互不代劳。放在表单最前面，因为填完之后要往下逐项检查。
        AppleTextAction(
            label = stringResource(R.string.song_detail_metadata_online_manage),
            icon = SymbolIconName.AutoAwesome,
            onClick = { onIntent(SongDetailIntent.OpenMetadataCandidates) }
        )

        Spacer(modifier = Modifier.height(SonSpacing.large))

        EditTextField(
            label = stringResource(R.string.song_detail_title_label),
            value = uiState.editedTitle,
            onValueChange = { onIntent(SongDetailIntent.UpdateTitle(it)) },
            placeholder = stringResource(R.string.song_detail_title_placeholder)
        )

        Spacer(modifier = Modifier.height(SonSpacing.medium))

        EditTextField(
            label = stringResource(R.string.song_detail_artist_label),
            value = uiState.editedArtist,
            onValueChange = { onIntent(SongDetailIntent.UpdateArtist(it)) },
            placeholder = stringResource(R.string.song_detail_artist_placeholder)
        )

        Spacer(modifier = Modifier.height(SonSpacing.medium))

        EditTextField(
            label = stringResource(R.string.song_detail_album_label),
            value = uiState.editedAlbum,
            onValueChange = { onIntent(SongDetailIntent.UpdateAlbum(it)) },
            placeholder = stringResource(R.string.song_detail_album_placeholder)
        )

        Spacer(modifier = Modifier.height(SonSpacing.medium))

        EditTextField(
            label = stringResource(R.string.song_detail_album_artist_label),
            value = uiState.editedAlbumArtist,
            onValueChange = { onIntent(SongDetailIntent.UpdateAlbumArtist(it)) },
            placeholder = stringResource(R.string.song_detail_album_artist_placeholder)
        )

        Spacer(modifier = Modifier.height(SonSpacing.medium))

        EditTextField(
            label = stringResource(R.string.song_detail_year_label),
            value = uiState.editedYear,
            onValueChange = { onIntent(SongDetailIntent.UpdateYear(it)) },
            placeholder = stringResource(R.string.song_detail_year_placeholder),
            keyboardType = KeyboardType.Number
        )

        Spacer(modifier = Modifier.height(SonSpacing.medium))

        EditTextField(
            label = stringResource(R.string.song_detail_genre_label),
            value = uiState.editedGenre,
            onValueChange = { onIntent(SongDetailIntent.UpdateGenre(it)) },
            placeholder = stringResource(R.string.song_detail_genre_placeholder)
        )

        Spacer(modifier = Modifier.height(SonSpacing.medium))

        EditTextField(
            label = stringResource(R.string.song_detail_track_number_label),
            value = uiState.editedTrackNumber,
            onValueChange = { onIntent(SongDetailIntent.UpdateTrackNumber(it)) },
            placeholder = stringResource(R.string.song_detail_track_number_placeholder)
        )

        Spacer(modifier = Modifier.height(SonSpacing.medium))

        EditTextField(
            label = stringResource(R.string.song_detail_disc_number_label),
            value = uiState.editedDiscNumber,
            onValueChange = { onIntent(SongDetailIntent.UpdateDiscNumber(it)) },
            placeholder = stringResource(R.string.song_detail_disc_number_placeholder)
        )

        Spacer(modifier = Modifier.height(SonSpacing.medium))

        EditTextField(
            label = stringResource(R.string.song_detail_composer_label),
            value = uiState.editedComposer,
            onValueChange = { onIntent(SongDetailIntent.UpdateComposer(it)) },
            placeholder = stringResource(R.string.song_detail_composer_placeholder)
        )

        Spacer(modifier = Modifier.height(SonSpacing.medium))

        EditTextField(
            label = stringResource(R.string.song_detail_publisher_label),
            value = uiState.editedPublisher,
            onValueChange = { onIntent(SongDetailIntent.UpdatePublisher(it)) },
            placeholder = stringResource(R.string.song_detail_publisher_placeholder)
        )

        Spacer(modifier = Modifier.height(SonSpacing.medium))

        EditTextField(
            label = stringResource(R.string.song_detail_copyright_label),
            value = uiState.editedCopyright,
            onValueChange = { onIntent(SongDetailIntent.UpdateCopyright(it)) },
            placeholder = stringResource(R.string.song_detail_copyright_placeholder)
        )

        Spacer(modifier = Modifier.height(SonSpacing.medium))

        EditTextField(
            label = stringResource(R.string.song_detail_comment_label),
            value = uiState.editedComment,
            onValueChange = { onIntent(SongDetailIntent.UpdateComment(it)) },
            placeholder = stringResource(R.string.song_detail_comment_placeholder)
        )

        Text(
            text = stringResource(R.string.song_detail_metadata_hint),
            style = AppleType.footnote,
            color = AppleTheme.colors.secondaryLabel,
            modifier = Modifier.padding(top = SonSpacing.small, bottom = SonSpacing.medium)
        )

        // 歌词区块的两个入口：「获取歌词」拉在线版本填进下面的编辑器；「歌词信息」看来源/格式，
        // 并编辑 LRC 头部标签。两者都只改编辑器里的草稿，落库仍走页面底部的保存。
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppleTextAction(
                label = stringResource(R.string.song_detail_lyrics_fetch),
                icon = SymbolIconName.QueueMusic,
                onClick = { onIntent(SongDetailIntent.OpenLyricsCandidates) }
            )
            AppleTextAction(
                label = stringResource(R.string.song_detail_lyrics_info),
                icon = SymbolIconName.Checklist,
                onClick = { onIntent(SongDetailIntent.OpenLyricsInfo) }
            )
        }

        Text(
            text = stringResource(R.string.song_detail_lyrics_label),
            style = AppleType.footnote,
            color = AppleTheme.colors.secondaryLabel,
            modifier = Modifier.padding(top = SonSpacing.mediumSmall)
        )
        Spacer(modifier = Modifier.height(4.dp))
        AppleTextField(
            value = uiState.editedLyrics,
            onValueChange = { onIntent(SongDetailIntent.UpdateLyrics(it)) },
            placeholder = stringResource(R.string.song_detail_lyrics_placeholder),
            singleLine = false,
            minHeight = 160.dp
        )
        Text(
            text = stringResource(R.string.song_detail_lyrics_hint),
            style = AppleType.footnote,
            color = AppleTheme.colors.secondaryLabel,
            modifier = Modifier.padding(top = 6.dp)
        )

        Spacer(modifier = Modifier.height(SonSpacing.large))

        AppleActionButton(
            label = if (uiState.isSaving) {
                stringResource(R.string.song_detail_saving)
            } else {
                stringResource(R.string.song_detail_save)
            },
            onClick = { onIntent(SongDetailIntent.SaveChanges) },
            enabled = uiState.hasChanges && !uiState.isSaving,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(SonSpacing.mediumSmall))

        AppleActionButton(
            label = stringResource(R.string.song_detail_cancel),
            onClick = { onIntent(SongDetailIntent.ExitEditMode) },
            filled = false,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(SonSpacing.extraLarge))
    }
}

@Composable
private fun EditTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = AppleType.footnote,
            color = AppleTheme.colors.secondaryLabel
        )
        Spacer(modifier = Modifier.height(4.dp))
        AppleTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = placeholder,
            keyboardType = keyboardType
        )
    }
}

@Composable
private fun DiscardChangesDialog(
    onDiscard: () -> Unit,
    onKeepEditing: () -> Unit
) {
    AppleAlert(
        title = stringResource(R.string.song_detail_discard_title),
        message = stringResource(R.string.song_detail_discard_message),
        confirmLabel = stringResource(R.string.song_detail_discard),
        onConfirm = onDiscard,
        onDismiss = onKeepEditing,
        dismissLabel = stringResource(R.string.song_detail_keep_editing),
        destructive = true
    )
}

/**
 * 属性区：三组分组卡片（基本信息 / 音频信息 / 文件信息 + 路径）。
 *
 * 用 [AppleGroupedSection] 而不是裸行 + 全宽分隔线：这是设置类二级页的容器，
 * 页面底部因此和应用的其余部分长得一样，而不是一长条没有边界的表格。
 */
@Composable
private fun SongInfoSection(song: Song, audioMetadata: AudioMetadata?) {
    val unknown = stringResource(R.string.song_detail_unknown)
    val bitrate = audioMetadata?.bitrate?.takeIf { it > 0 } ?: song.bitrate

    // 文案全部在调用处取好：`stringResource` 只能出现在 composable 作用域里，
    // 拼表时再取会让这一段的组合关系变得难读。
    val durationLabel = stringResource(R.string.song_detail_duration)
    val formatLabel = stringResource(R.string.song_detail_format)
    val fileSizeLabel = stringResource(R.string.song_detail_file_size)
    val albumArtistLabel = stringResource(R.string.song_detail_album_artist_label)
    val yearLabel = stringResource(R.string.song_detail_year)
    val genreLabel = stringResource(R.string.song_detail_genre)
    val trackNumberLabel = stringResource(R.string.song_detail_track_number_label)
    val discNumberLabel = stringResource(R.string.song_detail_disc_number_label)
    val composerLabel = stringResource(R.string.song_detail_composer)
    val publisherLabel = stringResource(R.string.song_detail_publisher_label)
    val copyrightLabel = stringResource(R.string.song_detail_copyright_label)
    val commentLabel = stringResource(R.string.song_detail_comment_label)

    val basicRows = listOfNotNull(
        durationLabel to formatDuration(song.duration),
        formatLabel to getFormatFromMimeType(song.mimeType, unknown),
        fileSizeLabel to formatFileSize(song.size),
        audioMetadata?.albumArtist?.let { albumArtistLabel to it },
        audioMetadata?.year?.let { yearLabel to it },
        audioMetadata?.genre?.let { genreLabel to it },
        audioMetadata?.trackNumber?.let { trackNumberLabel to it },
        audioMetadata?.discNumber?.let { discNumberLabel to it },
        audioMetadata?.composer?.let { composerLabel to it },
        audioMetadata?.publisher?.let { publisherLabel to it },
        audioMetadata?.copyright?.let { copyrightLabel to it },
        audioMetadata?.comment?.let { commentLabel to it }
    )

    val bitrateLabel = stringResource(R.string.song_detail_bitrate)
    val sampleRateLabel = stringResource(R.string.song_detail_sample_rate)
    val channelsLabel = stringResource(R.string.song_detail_channels)
    val encodingLabel = stringResource(R.string.song_detail_encoding)
    val stereo = stringResource(R.string.song_detail_stereo)
    val mono = stringResource(R.string.song_detail_mono)

    val audioRows = listOfNotNull(
        bitrateLabel to if (bitrate > 0) "$bitrate kbps" else unknown,
        audioMetadata?.takeIf { it.sampleRate > 0 }?.let { sampleRateLabel to "${it.sampleRate} Hz" },
        audioMetadata?.takeIf { it.channels > 0 }
            ?.let { channelsLabel to (if (it.channels == 2) stereo else mono) },
        audioMetadata?.takeIf { it.encodingType.isNotEmpty() }?.let { encodingLabel to it.encodingType }
    )

    val addedLabel = stringResource(R.string.song_detail_added_date)
    val modifiedLabel = stringResource(R.string.song_detail_modified_date)
    val fileRows = listOf(
        addedLabel to formatDate(song.dateAdded, unknown),
        modifiedLabel to formatDate(song.dateModified, unknown)
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SonLayout.screenMargin)
    ) {
        InfoGroup(title = stringResource(R.string.song_detail_section_basic), rows = basicRows)
        InfoGroup(title = stringResource(R.string.song_detail_section_audio), rows = audioRows)
        InfoGroup(title = stringResource(R.string.song_detail_section_file), rows = fileRows)

        SectionTitle(
            text = stringResource(R.string.song_detail_section_path),
            modifier = Modifier.padding(top = SonSpacing.large, bottom = SonLayout.sectionTitleGap)
        )
        AppleGroupedSection {
            PathRow(path = song.path)
        }
    }
}

@Composable
private fun InfoGroup(title: String, rows: List<Pair<String, String>>) {
    if (rows.isEmpty()) return

    SectionTitle(
        text = title,
        modifier = Modifier.padding(top = SonSpacing.large, bottom = SonLayout.sectionTitleGap)
    )
    AppleGroupedSection {
        rows.forEachIndexed { index, (label, value) ->
            InfoRow(label = label, value = value)
            if (index != rows.lastIndex) {
                AppleSettingsSeparator(inset = 16.dp)
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = AppleType.sectionTitle,
        color = AppleTheme.colors.label,
        modifier = modifier
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = AppleType.settingsTitle,
            color = AppleTheme.colors.secondaryLabel,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = AppleType.settingsTitle,
            color = AppleTheme.colors.label,
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun PathRow(path: String) {
    val context = LocalContext.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = path,
            style = AppleType.footnote,
            color = AppleTheme.colors.secondaryLabel,
            modifier = Modifier.weight(1f)
        )
        AppleTextAction(
            label = stringResource(R.string.song_detail_copy),
            icon = SymbolIconName.ContentCopy,
            onClick = {
                val clipboard =
                    context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = ClipData.newPlainText("Song Path", path)
                clipboard.setPrimaryClip(clip)
            }
        )
    }
}

private fun getFormatFromMimeType(mimeType: String, unknownLabel: String = "未知"): String {
    return when {
        mimeType.contains("mp3", ignoreCase = true) -> "MP3"
        mimeType.contains("mpeg", ignoreCase = true) -> "MPEG"
        mimeType.contains("mp4", ignoreCase = true) -> "MP4"
        mimeType.contains("flac", ignoreCase = true) -> "FLAC"
        mimeType.contains("wav", ignoreCase = true) -> "WAV"
        mimeType.contains("aac", ignoreCase = true) -> "AAC"
        mimeType.contains("ogg", ignoreCase = true) -> "OGG"
        mimeType.contains("wma", ignoreCase = true) -> "WMA"
        mimeType.contains("m4a", ignoreCase = true) -> "M4A"
        mimeType.contains("3gpp", ignoreCase = true) -> "3GPP"
        else -> mimeType.ifEmpty { unknownLabel }
    }
}

private fun formatFileSize(size: Long): String {
    return when {
        size >= 1024 * 1024 * 1024 -> String.format(Locale.getDefault(), "%.2f GB", size.toDouble() / (1024 * 1024 * 1024))
        size >= 1024 * 1024 -> String.format(Locale.getDefault(), "%.2f MB", size.toDouble() / (1024 * 1024))
        size >= 1024 -> String.format(Locale.getDefault(), "%.2f KB", size.toDouble() / 1024)
        else -> "$size B"
    }
}

private fun formatDate(timestamp: Long, unknownLabel: String = "未知"): String {
    if (timestamp <= 0) return unknownLabel
    val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
    return sdf.format(Date(timestamp))
}
