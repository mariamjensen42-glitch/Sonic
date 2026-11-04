@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.cycling.feature.settings

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cycling.core.designsystem.apple.AppleGlassCircleButton
import com.cycling.core.designsystem.apple.AppleTheme
import com.cycling.core.designsystem.apple.AppleTopBar
import com.cycling.core.designsystem.components.SymbolIconName
import com.cycling.core.model.HiResBadge
import com.cycling.feature.account.QQMusicAccountContent
import com.cycling.feature.onlinesources.OnlineSourcesContent
import com.cycling.core.ui.permissions.MediaLibraryPermission
import com.cycling.core.designsystem.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.cycling.feature.equalizer.EqualizerContent

@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    onShowToast: (String) -> Unit,
    onNavigateToDownloads: () -> Unit = {},
    onNavigateToMetadataScrape: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
    bottomPadding: Dp = 0.dp
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val hasApiKey by viewModel.hasApiKey.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val storagePermissions = MediaLibraryPermission.names

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.values.all { it }
        viewModel.handleIntent(SettingsIntent.PermissionResult(allGranted))
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        uri?.let {
            val path = getFolderPathFromUri(uri)
            if (path != null) {
                viewModel.handleIntent(SettingsIntent.AddExcludedFolder(path))
            } else {
                onShowToast(context.getString(R.string.settings_cannot_get_path))
            }
        }
    }

    val backupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        uri?.let { viewModel.handleIntent(SettingsIntent.ExportBackup(it.toString())) }
    }

    val backupImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { viewModel.handleIntent(SettingsIntent.ImportBackup(it.toString())) }
    }

    val m3uImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { viewModel.handleIntent(SettingsIntent.ImportM3u(it.toString())) }
    }

    // 选中后先落盘再存路径：SAF 只给一次临时授权，直接存 URI 的话重启就只剩一串打不开的地址。
    val badgeScope = rememberCoroutineScope()
    val badgeImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            badgeScope.launch {
                val path = withContext(Dispatchers.IO) { importHiResBadgeImage(context, uri) }
                if (path != null) {
                    viewModel.handleIntent(SettingsIntent.SetHiResBadgeCustomUri(path))
                    // 选图之后立刻切到自定义档：只存图不切换的话，用户会觉得"点了没反应"。
                    viewModel.handleIntent(SettingsIntent.SetHiResBadge(HiResBadge.CUSTOM))
                } else {
                    onShowToast(context.getString(R.string.settings_hi_res_badge_pick_failed))
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.checkAndRequestPermission(MediaLibraryPermission.isGranted(context))
    }

    LaunchedEffect(Unit) {
        viewModel.uiEffect.collect { effect ->
            when (effect) {
                is SettingsEffect.ShowToast -> {
                    val msg = if (effect.messageArg != null) {
                        context.getString(effect.messageResId, effect.messageArg)
                    } else {
                        context.getString(effect.messageResId)
                    }
                    onShowToast(msg)
                }
                is SettingsEffect.RequestStoragePermission -> {
                    permissionLauncher.launch(storagePermissions)
                }
                is SettingsEffect.NavigateBackFromSettings -> onNavigateBack()
            }
        }
    }

    // 二级设置页（扫描 / 排除目录 / API Key / 统计）是这条路由内部的目的地，不是导航路由：
    // 系统返回不拦的话会穿透到 NavDisplay，把整条设置路由弹掉，直接落回首页。
    // 只在二级页接管；主设置页的返回仍交给导航（退出到首页）。
    BackHandler(enabled = uiState.currentDestination != SettingsDestination.MAIN) {
        viewModel.handleIntent(SettingsIntent.NavigateBack)
    }

    val destination = uiState.currentDestination

    Scaffold(
        topBar = {
            AppleTopBar(
                title = when (destination) {
                    SettingsDestination.MAIN -> stringResource(R.string.settings_title)
                    SettingsDestination.SCAN -> stringResource(R.string.settings_scan_menu)
                    SettingsDestination.EXCLUDE_FOLDERS -> stringResource(R.string.settings_exclude_menu)
                    SettingsDestination.API_KEY_CONFIG -> stringResource(R.string.settings_api_config_menu)
                    SettingsDestination.LIBRARY_STATS -> stringResource(R.string.settings_library_stats_menu)
                    SettingsDestination.EQUALIZER -> stringResource(R.string.settings_equalizer_menu)
                    SettingsDestination.ONLINE_SOURCES -> stringResource(R.string.settings_online_sources_menu)
                    SettingsDestination.QQ_MUSIC_ACCOUNT -> stringResource(R.string.settings_qq_account_menu)
                },
                // 设置本身是一个 tab：根页不该有返回键（那儿没有上一级），
                // 只有进入子页（扫描 / 排除文件夹 / 在线源 …）才需要。
                onNavigateBack = if (destination == SettingsDestination.MAIN) {
                    null
                } else {
                    { viewModel.handleIntent(SettingsIntent.NavigateBack) }
                },
                backContentDescription = stringResource(R.string.settings_back_desc),
                actions = {
                    if (destination == SettingsDestination.EXCLUDE_FOLDERS) {
                        AppleGlassCircleButton(
                            elevated = true,
                            icon = SymbolIconName.Add,
                            contentDescription = stringResource(R.string.settings_add_folder_desc),
                            onClick = { folderPickerLauncher.launch(null) },
                            tint = AppleTheme.colors.key
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        when (destination) {
            SettingsDestination.MAIN -> MainSettingsContent(
                hasApiKey = hasApiKey,
                qqAccountNickname = uiState.qqMusicAccount?.nickname,
                excludeRecordings = uiState.excludeRecordings,
                onlineLyricsEnabled = uiState.onlineLyricsEnabled,
                lyricsProviderOrder = uiState.lyricsProviderOrder,
                playbackSpeed = uiState.playbackSpeed,
                skipSilence = uiState.skipSilence,
                floatOutputEnabled = uiState.floatOutputEnabled,
                wallpaperTintEnabled = uiState.wallpaperTintEnabled,
                wallpaperMaterialEnabled = uiState.wallpaperMaterialEnabled,
                replayGainEnabled = uiState.replayGainEnabled,
                audioFadeDurationMs = uiState.audioFadeDurationMs,
                rememberPlaybackPosition = uiState.rememberPlaybackPosition,
                openPlayerOnPlay = uiState.openPlayerOnPlay,
                autoContinueEnabled = uiState.autoContinueEnabled,
                hiResBadge = uiState.hiResBadge,
                hiResBadgeCustomUri = uiState.hiResBadgeCustomUri,
                onToggleOnlineLyrics = { viewModel.handleIntent(SettingsIntent.SetOnlineLyricsEnabled(it)) },
                onSetExcludeRecordings = { viewModel.handleIntent(SettingsIntent.SetExcludeRecordings(it)) },
                onMoveLyricsProvider = { provider, offset ->
                    viewModel.handleIntent(SettingsIntent.MoveLyricsProvider(provider, offset))
                },
                onSetPlaybackSpeed = { viewModel.handleIntent(SettingsIntent.SetPlaybackSpeed(it)) },
                onSetSkipSilence = { viewModel.handleIntent(SettingsIntent.SetSkipSilence(it)) },
                onSetFloatOutput = { viewModel.handleIntent(SettingsIntent.SetFloatOutputEnabled(it)) },
                onSetWallpaperTint = { viewModel.handleIntent(SettingsIntent.SetWallpaperTint(it)) },
                onSetWallpaperMaterial = {
                    viewModel.handleIntent(SettingsIntent.SetWallpaperMaterial(it))
                },
                onSetReplayGain = { viewModel.handleIntent(SettingsIntent.SetReplayGainEnabled(it)) },
                onSetAudioFadeDuration = { viewModel.handleIntent(SettingsIntent.SetAudioFadeDuration(it)) },
                onSetRememberPlaybackPosition = {
                    viewModel.handleIntent(SettingsIntent.SetRememberPlaybackPosition(it))
                },
                onSetOpenPlayerOnPlay = {
                    viewModel.handleIntent(SettingsIntent.SetOpenPlayerOnPlay(it))
                },
                onSetAutoContinue = {
                    viewModel.handleIntent(SettingsIntent.SetAutoContinueEnabled(it))
                },
                onSetHiResBadge = { viewModel.handleIntent(SettingsIntent.SetHiResBadge(it)) },
                onClearHiResBadgeCustomUri = {
                    viewModel.handleIntent(SettingsIntent.SetHiResBadgeCustomUri(null))
                    deleteHiResBadgeImage(context, uiState.hiResBadgeCustomUri)
                    // 清掉图片后还停在自定义档就只剩一块空白，退回不显示。
                    if (uiState.hiResBadge == HiResBadge.CUSTOM) {
                        viewModel.handleIntent(SettingsIntent.SetHiResBadge(HiResBadge.OFF))
                    }
                },
                onPickHiResBadgeImage = { badgeImageLauncher.launch(arrayOf("image/*")) },
                sleepTimerRemainingMs = uiState.sleepTimerRemainingMs,
                onSetSleepTimer = { viewModel.handleIntent(SettingsIntent.SetSleepTimer(it)) },
                onCancelSleepTimer = { viewModel.handleIntent(SettingsIntent.CancelSleepTimer) },
                onNavigateToScan = { viewModel.handleIntent(SettingsIntent.NavigateTo(SettingsDestination.SCAN)) },
                onNavigateToExcludeFolders = { viewModel.handleIntent(SettingsIntent.NavigateTo(SettingsDestination.EXCLUDE_FOLDERS)) },
                onNavigateToApiKeyConfig = { viewModel.handleIntent(SettingsIntent.NavigateTo(SettingsDestination.API_KEY_CONFIG)) },
                onNavigateToLibraryStats = { viewModel.handleIntent(SettingsIntent.NavigateTo(SettingsDestination.LIBRARY_STATS)) },
                onNavigateToEqualizer = { viewModel.handleIntent(SettingsIntent.NavigateTo(SettingsDestination.EQUALIZER)) },
                onNavigateToOnlineSources = { viewModel.handleIntent(SettingsIntent.NavigateTo(SettingsDestination.ONLINE_SOURCES)) },
                onNavigateToQqAccount = { viewModel.handleIntent(SettingsIntent.NavigateTo(SettingsDestination.QQ_MUSIC_ACCOUNT)) },
                onNavigateToDownloads = onNavigateToDownloads,
                onNavigateToMetadataScrape = onNavigateToMetadataScrape,
                onExportBackup = {
                    backupExportLauncher.launch("sonic-backup-${System.currentTimeMillis()}.json")
                },
                onImportBackup = {
                    backupImportLauncher.launch(
                        arrayOf("application/json", "text/plain", "application/octet-stream")
                    )
                },
                onImportM3u = {
                    m3uImportLauncher.launch(
                        arrayOf("audio/x-mpegurl", "audio/mpegurl", "text/plain", "application/octet-stream")
                    )
                },
                isTransferring = uiState.isTransferring,
                cacheState = CachePanelState(
                    usage = uiState.cacheUsage,
                    limitBytes = uiState.cacheLimitBytes,
                    autoCleanEnabled = uiState.autoCleanCacheEnabled
                ),
                cacheActions = CachePanelActions(
                    onSetLimit = { viewModel.handleIntent(SettingsIntent.SetCacheLimit(it)) },
                    onSetAutoClean = { viewModel.handleIntent(SettingsIntent.SetAutoCleanCache(it)) },
                    onClearDisk = { viewModel.handleIntent(SettingsIntent.ClearDiskCache(it)) },
                    onClearLyrics = { viewModel.handleIntent(SettingsIntent.ClearLyricsCache) },
                    onClearAiInfo = { viewModel.handleIntent(SettingsIntent.ClearAiInfoCache) },
                    onClearAll = { viewModel.handleIntent(SettingsIntent.ClearAllCaches) }
                ),
                bottomPadding = bottomPadding,
                modifier = Modifier.padding(paddingValues)
            )
            SettingsDestination.SCAN -> ScanContent(
                uiState = uiState,
                onStartScan = { viewModel.handleIntent(SettingsIntent.StartScan) },
                onResetScan = { viewModel.handleIntent(SettingsIntent.ResetScan) },
                onRequestPermission = { viewModel.handleIntent(SettingsIntent.RequestPermission) },
                modifier = Modifier.padding(paddingValues)
            )
            SettingsDestination.EXCLUDE_FOLDERS -> ExcludeFoldersContent(
                folders = uiState.excludedFolders,
                isLoading = uiState.isLoadingFolders,
                onRemoveFolder = { viewModel.handleIntent(SettingsIntent.RemoveExcludedFolder(it)) },
                modifier = Modifier.padding(paddingValues)
            )
            SettingsDestination.API_KEY_CONFIG -> ApiKeyConfigContent(
                apiKeyInput = uiState.apiKeyInput,
                hasExistingKey = hasApiKey,
                onApiKeyInputChange = { viewModel.handleIntent(SettingsIntent.UpdateApiKeyInput(it)) },
                onSaveApiKey = { viewModel.handleIntent(SettingsIntent.SaveApiKey) },
                onClearApiKey = { viewModel.handleIntent(SettingsIntent.ClearApiKey) },
                modifier = Modifier.padding(paddingValues)
            )
            SettingsDestination.LIBRARY_STATS -> LibraryStatsContent(
                stats = uiState.libraryStats,
                isLoading = uiState.isLoadingStats,
                modifier = Modifier.padding(paddingValues)
            )
            SettingsDestination.EQUALIZER -> EqualizerContent(
                modifier = Modifier.padding(paddingValues)
            )
            SettingsDestination.ONLINE_SOURCES -> OnlineSourcesContent(
                onShowToast = onShowToast,
                bottomPadding = bottomPadding,
                modifier = Modifier.padding(paddingValues)
            )
            SettingsDestination.QQ_MUSIC_ACCOUNT -> QQMusicAccountContent(
                onShowToast = onShowToast,
                bottomPadding = bottomPadding,
                modifier = Modifier.padding(paddingValues)
            )
        }
    }
}

// ════════════════════════════════════════════════════════════════
// 通用列表组件
// ════════════════════════════════════════════════════════════════

// 导航型 / 开关型 / 骨架行已上提到 core/ui/apple/AppleSettings.kt，
// 与设置页的二级页（均衡器、在线源）共用一份实现。
