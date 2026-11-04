@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.cycling.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cycling.core.designsystem.apple.appleBottomBarClearance
import com.cycling.core.designsystem.apple.AppleGroupedSection
import com.cycling.core.designsystem.apple.AppleSearchField
import com.cycling.core.designsystem.apple.AppleSettingsRow as SettingsRow
import com.cycling.core.designsystem.apple.AppleType
import com.cycling.core.designsystem.apple.AppleTheme
import com.cycling.core.designsystem.components.SonGlyph
import com.cycling.core.designsystem.components.SymbolIconName
import com.cycling.core.model.HiResBadge
import com.cycling.core.model.LyricsProvider
import com.cycling.core.domain.repository.SettingsRepository.Companion.MAX_AUDIO_FADE_DURATION_MS
import com.cycling.core.domain.repository.SettingsRepository.Companion.MAX_PLAYBACK_SPEED
import com.cycling.core.domain.repository.SettingsRepository.Companion.MIN_PLAYBACK_SPEED
import com.cycling.core.designsystem.R

@Composable
internal fun MainSettingsContent(
    hasApiKey: Boolean,
    qqAccountNickname: String?,
    onlineLyricsEnabled: Boolean,
    lyricsProviderOrder: List<LyricsProvider>,
    playbackSpeed: Float,
    skipSilence: Boolean,
    floatOutputEnabled: Boolean,
    wallpaperTintEnabled: Boolean,
    wallpaperMaterialEnabled: Boolean,
    replayGainEnabled: Boolean,
    audioFadeDurationMs: Long,
    rememberPlaybackPosition: Boolean,
    openPlayerOnPlay: Boolean,
    autoContinueEnabled: Boolean,
    hiResBadge: HiResBadge,
    hiResBadgeCustomUri: String?,
    sleepTimerRemainingMs: Long?,
    onToggleOnlineLyrics: (Boolean) -> Unit,
    onMoveLyricsProvider: (LyricsProvider, Int) -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onSetSkipSilence: (Boolean) -> Unit,
    onSetFloatOutput: (Boolean) -> Unit,
    onSetWallpaperTint: (Boolean) -> Unit,
    onSetWallpaperMaterial: (Boolean) -> Unit,
    onSetReplayGain: (Boolean) -> Unit,
    onSetAudioFadeDuration: (Long) -> Unit,
    onSetRememberPlaybackPosition: (Boolean) -> Unit,
    onSetOpenPlayerOnPlay: (Boolean) -> Unit,
    onSetAutoContinue: (Boolean) -> Unit,
    onSetHiResBadge: (HiResBadge) -> Unit,
    onClearHiResBadgeCustomUri: () -> Unit,
    onPickHiResBadgeImage: () -> Unit,
    onSetSleepTimer: (Int) -> Unit,
    onCancelSleepTimer: () -> Unit,
    onNavigateToScan: () -> Unit,
    onNavigateToExcludeFolders: () -> Unit,
    excludeRecordings: Boolean,
    onSetExcludeRecordings: (Boolean) -> Unit,
    onNavigateToApiKeyConfig: () -> Unit,
    onNavigateToLibraryStats: () -> Unit,
    onNavigateToEqualizer: () -> Unit,
    onNavigateToOnlineSources: () -> Unit,
    onNavigateToQqAccount: () -> Unit,
    onNavigateToDownloads: () -> Unit,
    onNavigateToMetadataScrape: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onImportM3u: () -> Unit,
    isTransferring: Boolean,
    cacheState: CachePanelState,
    cacheActions: CachePanelActions,
    bottomPadding: Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var showFadeDialog by remember { mutableStateOf(false) }
    var showCacheSheet by remember { mutableStateOf(false) }
    var showBadgeDialog by remember { mutableStateOf(false) }
    var search by rememberSaveable { mutableStateOf("") }
    val query = search.trim()

    val sections = listOf(
        SettingsSectionSpec(
            title = stringResource(R.string.settings_section_library),
            entries = listOf(
                SettingsEntry(
                    title = stringResource(R.string.settings_scan_local),
                    keywords = "scan 扫描",
                    icon = SymbolIconName.Refresh,
                    onClick = onNavigateToScan
                ),
                SettingsEntry(
                    title = stringResource(R.string.settings_exclude_recordings),
                    supporting = stringResource(R.string.settings_exclude_recordings_subtitle),
                    keywords = "录音 mic",
                    icon = SymbolIconName.Mic,
                    checked = excludeRecordings,
                    onCheckedChange = onSetExcludeRecordings
                ),
                SettingsEntry(
                    title = stringResource(R.string.settings_exclude_folders),
                    keywords = "目录 folder",
                    icon = SymbolIconName.Folder,
                    onClick = onNavigateToExcludeFolders
                ),
                SettingsEntry(
                    title = stringResource(R.string.settings_library_stats),
                    keywords = "统计 stats",
                    icon = SymbolIconName.BarChart,
                    onClick = onNavigateToLibraryStats
                )
            )
        ),
        SettingsSectionSpec(
            title = stringResource(R.string.settings_section_appearance),
            entries = listOf(
                SettingsEntry(
                    title = stringResource(R.string.settings_wallpaper_tint),
                    supporting = stringResource(R.string.settings_wallpaper_tint_subtitle),
                    keywords = "壁纸 染色 主题 wallpaper",
                    icon = SymbolIconName.AutoAwesome,
                    checked = wallpaperTintEnabled,
                    onCheckedChange = onSetWallpaperTint
                ),
                SettingsEntry(
                    title = stringResource(R.string.settings_wallpaper_material),
                    supporting = stringResource(R.string.settings_wallpaper_material_subtitle),
                    keywords = "材质 玻璃 模糊 blur material",
                    icon = SymbolIconName.Waves,
                    checked = wallpaperMaterialEnabled,
                    onCheckedChange = onSetWallpaperMaterial
                )
            )
        ),
        SettingsSectionSpec(
            title = stringResource(R.string.settings_section_playback),
            entries = listOf(
                SettingsEntry(
                    title = stringResource(R.string.settings_equalizer_menu),
                    supporting = stringResource(R.string.settings_equalizer_menu_subtitle),
                    keywords = "均衡器 eq",
                    icon = SymbolIconName.GraphicEq,
                    onClick = onNavigateToEqualizer
                ),
                SettingsEntry(
                    title = stringResource(R.string.settings_playback_speed),
                    supporting = formatSpeed(playbackSpeed),
                    keywords = "倍速 speed",
                    icon = SymbolIconName.Speed,
                    onClick = { showSpeedDialog = true }
                ),
                SettingsEntry(
                    title = stringResource(R.string.settings_sleep_timer),
                    supporting = sleepTimerRemainingMs?.let {
                        stringResource(R.string.settings_sleep_timer_remaining, formatRemaining(it))
                    } ?: stringResource(R.string.settings_sleep_timer_off),
                    keywords = "定时 sleep",
                    icon = SymbolIconName.Bedtime,
                    onClick = { showSleepTimerDialog = true }
                ),
                SettingsEntry(
                    title = stringResource(R.string.settings_skip_silence),
                    supporting = stringResource(R.string.settings_skip_silence_subtitle),
                    keywords = "静音 silence",
                    icon = SymbolIconName.VolumeOff,
                    checked = skipSilence,
                    onCheckedChange = onSetSkipSilence
                ),
                SettingsEntry(
                    title = stringResource(R.string.settings_float_output),
                    supporting = stringResource(R.string.settings_float_output_subtitle),
                    keywords = "浮点 32bit float dsp",
                    icon = SymbolIconName.HighQuality,
                    checked = floatOutputEnabled,
                    onCheckedChange = onSetFloatOutput
                ),
                SettingsEntry(
                    title = stringResource(R.string.settings_replay_gain),
                    supporting = stringResource(R.string.settings_replay_gain_subtitle),
                    keywords = "响度 gain",
                    icon = SymbolIconName.VolumeUp,
                    checked = replayGainEnabled,
                    onCheckedChange = onSetReplayGain
                ),
                SettingsEntry(
                    title = stringResource(R.string.settings_audio_fade),
                    supporting = formatFadeDuration(audioFadeDurationMs),
                    keywords = "淡入淡出 fade",
                    icon = SymbolIconName.Waves,
                    onClick = { showFadeDialog = true }
                ),
                SettingsEntry(
                    title = stringResource(R.string.settings_remember_position),
                    supporting = stringResource(R.string.settings_remember_position_subtitle),
                    keywords = "记忆 进度",
                    icon = SymbolIconName.History,
                    checked = rememberPlaybackPosition,
                    onCheckedChange = onSetRememberPlaybackPosition
                ),
                SettingsEntry(
                    title = stringResource(R.string.settings_open_player_on_play),
                    supporting = stringResource(R.string.settings_open_player_on_play_subtitle),
                    keywords = "播放页 player",
                    icon = SymbolIconName.PlayCircle,
                    checked = openPlayerOnPlay,
                    onCheckedChange = onSetOpenPlayerOnPlay
                ),
                SettingsEntry(
                    title = stringResource(R.string.settings_auto_continue),
                    supporting = stringResource(R.string.settings_auto_continue_subtitle),
                    keywords = "连播 continue",
                    icon = SymbolIconName.Autorenew,
                    checked = autoContinueEnabled,
                    onCheckedChange = onSetAutoContinue
                ),
                SettingsEntry(
                    title = stringResource(R.string.settings_hi_res_badge),
                    supporting = hiResBadgeLabel(hiResBadge),
                    keywords = "小金标 hires",
                    icon = SymbolIconName.HighQuality,
                    onClick = { showBadgeDialog = true }
                )
            )
        ),
        SettingsSectionSpec(
            title = stringResource(R.string.settings_section_online),
            entries = listOf(
                SettingsEntry(
                    title = stringResource(R.string.settings_online_sources_menu),
                    supporting = stringResource(R.string.settings_online_sources_menu_subtitle),
                    keywords = "音源 脚本 lx",
                    icon = SymbolIconName.GraphicEq,
                    onClick = onNavigateToOnlineSources
                ),
                SettingsEntry(
                    title = stringResource(R.string.settings_qq_account_menu),
                    // 登录后直接显示昵称：这一行是账号是否真的生效的唯一常驻反馈。
                    supporting = qqAccountNickname?.let {
                        stringResource(R.string.settings_qq_account_signed_in, it)
                    } ?: stringResource(R.string.settings_qq_account_menu_subtitle),
                    keywords = "qq 账号 登录 login ${qqAccountNickname.orEmpty()}",
                    icon = SymbolIconName.Person,
                    onClick = onNavigateToQqAccount
                ),
                SettingsEntry(
                    // 字体子集里没有下载码位，走手绘字形；Folder 在这里会被读成「文件管理」。
                    title = stringResource(R.string.settings_downloads_menu),
                    supporting = stringResource(R.string.settings_downloads_menu_subtitle),
                    keywords = "下载 download",
                    glyph = SonGlyph.Download,
                    onClick = onNavigateToDownloads
                ),
                SettingsEntry(
                    title = stringResource(R.string.settings_metadata_scrape),
                    supporting = stringResource(R.string.settings_metadata_scrape_subtitle),
                    keywords = "刮削 标签 scrape",
                    icon = SymbolIconName.Tune,
                    onClick = onNavigateToMetadataScrape
                )
            )
        ),
        SettingsSectionSpec(
            title = stringResource(R.string.settings_section_lyrics),
            entries = listOfNotNull(
                SettingsEntry(
                    title = stringResource(R.string.settings_online_lyrics),
                    supporting = stringResource(R.string.settings_online_lyrics_subtitle),
                    keywords = "歌词 lyrics",
                    icon = SymbolIconName.Lyrics,
                    checked = onlineLyricsEnabled,
                    onCheckedChange = onToggleOnlineLyrics
                ),
                if (onlineLyricsEnabled) {
                    SettingsEntry(
                        title = stringResource(R.string.settings_lyrics_provider_order),
                        keywords = "优先级 排序 provider",
                        custom = {
                            LyricsProviderOrder(
                                providers = lyricsProviderOrder,
                                onMoveProvider = onMoveLyricsProvider
                            )
                        }
                    )
                } else {
                    null
                }
            )
        ),
        SettingsSectionSpec(
            title = stringResource(R.string.settings_section_ai),
            entries = listOf(
                SettingsEntry(
                    title = stringResource(R.string.settings_deepseek_config),
                    supporting = if (hasApiKey) {
                        stringResource(R.string.settings_api_configured)
                    } else {
                        stringResource(R.string.settings_api_not_configured)
                    },
                    keywords = "api key deepseek",
                    icon = SymbolIconName.Key,
                    onClick = onNavigateToApiKeyConfig
                )
            )
        ),
        SettingsSectionSpec(
            title = stringResource(R.string.settings_section_backup),
            entries = listOf(
                SettingsEntry(
                    title = stringResource(R.string.settings_export_backup),
                    supporting = stringResource(R.string.settings_export_backup_subtitle),
                    keywords = "导出 backup",
                    icon = SymbolIconName.Backup,
                    enabled = !isTransferring,
                    onClick = { if (!isTransferring) onExportBackup() }
                ),
                SettingsEntry(
                    title = stringResource(R.string.settings_import_backup),
                    supporting = if (isTransferring) {
                        stringResource(R.string.settings_transfer_in_progress)
                    } else {
                        stringResource(R.string.settings_import_backup_subtitle)
                    },
                    keywords = "导入 restore",
                    icon = SymbolIconName.Restore,
                    enabled = !isTransferring,
                    onClick = { if (!isTransferring) onImportBackup() }
                ),
                SettingsEntry(
                    title = stringResource(R.string.settings_import_m3u),
                    supporting = stringResource(R.string.settings_import_m3u_subtitle),
                    keywords = "播放列表 m3u",
                    icon = SymbolIconName.UploadFile,
                    enabled = !isTransferring,
                    onClick = { if (!isTransferring) onImportM3u() }
                )
            )
        ),
        SettingsSectionSpec(
            title = stringResource(R.string.settings_section_storage),
            entries = listOf(
                SettingsEntry(
                    title = stringResource(R.string.settings_cache_menu),
                    supporting = cacheState.usage?.let {
                        stringResource(R.string.settings_cache_usage, formatCacheSize(it.diskBytes))
                    } ?: stringResource(R.string.settings_cache_calculating),
                    keywords = "缓存 cache 清理",
                    icon = SymbolIconName.Delete,
                    onClick = { showCacheSheet = true }
                )
            )
        ),
        SettingsSectionSpec(
            title = stringResource(R.string.settings_section_about),
            entries = listOf(
                SettingsEntry(
                    title = stringResource(R.string.settings_version_title),
                    supporting = stringResource(R.string.settings_version_value),
                    keywords = "版本 version",
                    icon = SymbolIconName.LibraryMusic
                )
            )
        )
    )

    val filtered = sections.mapNotNull { section ->
        section.entries
            .filter { it.matches(query) || section.title.contains(query, ignoreCase = true) }
            .takeIf { it.isNotEmpty() }
            ?.let { section to it }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = SettingsPageMargin)
            .padding(top = 8.dp, bottom = appleBottomBarClearance() + bottomPadding)
    ) {
        AppleSearchField(
            value = search,
            onValueChange = { search = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = stringResource(R.string.settings_search_placeholder),
            onClear = { search = "" }
        )
        Spacer(modifier = Modifier.height(SettingsSectionGap))

        // 应用标识块 —— 对应 MeloX 设置页顶部的账号卡，位置与分量一致。
        AppleGroupedSection(modifier = Modifier.fillMaxWidth()) {
            SettingsRow(
                icon = SymbolIconName.GraphicEq,
                title = stringResource(R.string.settings_app_name),
                supporting = stringResource(R.string.settings_app_subtitle)
            )
        }
        Spacer(modifier = Modifier.height(SettingsSectionGap))

        filtered.forEach { (section, visible) ->
            SettingsSectionBlock(section = section, visible = visible)
        }

        if (filtered.isEmpty()) {
            Text(
                text = stringResource(R.string.settings_search_empty),
                modifier = Modifier.padding(vertical = 24.dp),
                style = AppleType.subhead,
                color = AppleTheme.colors.secondaryLabel
            )
        }
    }

    if (showSpeedDialog) {
        SettingsSliderDialog(
            title = stringResource(R.string.settings_playback_speed),
            valueLabel = formatSpeed(playbackSpeed),
            value = playbackSpeed,
            onValueChange = onSetPlaybackSpeed,
            valueRange = MIN_PLAYBACK_SPEED..MAX_PLAYBACK_SPEED,
            steps = 13,
            onDismiss = { showSpeedDialog = false }
        )
    }

    if (showSleepTimerDialog) {
        SettingsOptionSheet(
            title = stringResource(R.string.settings_sleep_timer),
            options = SleepTimerPresetsMinutes.map { minutes ->
                SheetOption(
                    label = stringResource(R.string.sleep_timer_minutes, minutes),
                    onClick = { onSetSleepTimer(minutes) }
                )
            } + listOfNotNull(
                if (sleepTimerRemainingMs != null) {
                    SheetOption(
                        label = stringResource(R.string.sleep_timer_cancel),
                        onClick = onCancelSleepTimer
                    )
                } else {
                    null
                }
            ),
            onDismiss = { showSleepTimerDialog = false }
        )
    }

    if (showFadeDialog) {
        SettingsSliderDialog(
            title = stringResource(R.string.settings_audio_fade),
            valueLabel = formatFadeDuration(audioFadeDurationMs),
            value = audioFadeDurationMs.toFloat(),
            onValueChange = { onSetAudioFadeDuration(it.toLong()) },
            valueRange = 0f..MAX_AUDIO_FADE_DURATION_MS.toFloat(),
            steps = (MAX_AUDIO_FADE_DURATION_MS / 100L).toInt() - 1,
            onDismiss = { showFadeDialog = false }
        )
    }

    if (showCacheSheet) {
        CacheManagerSheet(
            state = cacheState,
            actions = cacheActions,
            onDismiss = { showCacheSheet = false }
        )
    }

    if (showBadgeDialog) {
        HiResBadgeDialog(
            current = hiResBadge,
            customUri = hiResBadgeCustomUri,
            onSelect = onSetHiResBadge,
            onPickImage = onPickHiResBadgeImage,
            onClearImage = onClearHiResBadgeCustomUri,
            onDismiss = { showBadgeDialog = false }
        )
    }
}

// ════════════════════════════════════════════════════════════════
// 外观：封面小金标 / 歌词界面
// ════════════════════════════════════════════════════════════════
