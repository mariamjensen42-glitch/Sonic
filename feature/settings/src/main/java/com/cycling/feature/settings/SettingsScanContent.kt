@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.cycling.feature.settings

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cycling.core.designsystem.apple.appleBottomBarClearance
import com.cycling.core.designsystem.apple.AppleGroupedSection
import com.cycling.core.designsystem.apple.AppleIconButton
import com.cycling.core.designsystem.apple.AppleType
import com.cycling.core.designsystem.apple.AppleTheme
import com.cycling.core.designsystem.components.M3SymbolIcon
import com.cycling.core.designsystem.components.SymbolIconName
import com.cycling.core.designsystem.theme.SonLayout
import com.cycling.core.designsystem.theme.SonSizes
import com.cycling.core.designsystem.theme.SonSpacing
import com.cycling.core.model.ExcludedFolder
import com.cycling.core.model.ScanResult
import com.cycling.core.ui.components.SonLoadingState
import com.cycling.core.designsystem.R

@Composable
internal fun ScanContent(
    uiState: SettingsUiState,
    onStartScan: () -> Unit,
    onResetScan: () -> Unit,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    when {
        !uiState.hasStoragePermission && uiState.shouldRequestPermission -> {
            EmptyStateContent(
                icon = SymbolIconName.Error,
                title = stringResource(R.string.settings_permission_title),
                subtitle = stringResource(R.string.settings_permission_subtitle),
                modifier = modifier
            ) {
                Button(onClick = onRequestPermission) {
                    Text(stringResource(R.string.grant_permission))
                }
            }
        }
        uiState.scanResult != null -> {
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                Spacer(modifier = Modifier.height(SonSpacing.medium))
                ScanResultContent(uiState.scanResult)
                Spacer(modifier = Modifier.height(SonSpacing.medium))
                FilledTonalButton(
                    onClick = onResetScan,
                    modifier = Modifier
                        .padding(horizontal = SonLayout.screenMargin)
                        .fillMaxWidth()
                ) {
                    Text(stringResource(R.string.settings_rescan))
                }
                Spacer(modifier = Modifier.height(appleBottomBarClearance()))
            }
        }
        uiState.isScanning -> {
            ScanningProgressContent(uiState, modifier)
        }
        uiState.scanErrorResId != null -> {
            EmptyStateContent(
                icon = SymbolIconName.Error,
                title = stringResource(R.string.scan_failed),
                subtitle = stringResource(uiState.scanErrorResId!!),
                modifier = modifier
            ) {
                Button(onClick = onStartScan) {
                    Text(stringResource(R.string.settings_retry))
                }
            }
        }
        else -> {
            EmptyStateContent(
                icon = SymbolIconName.Refresh,
                title = stringResource(R.string.settings_scan_empty_title),
                subtitle = stringResource(R.string.settings_scan_empty_subtitle),
                modifier = modifier
            ) {
                Button(onClick = onStartScan) {
                    Text(stringResource(R.string.scan_start))
                }
            }
        }
    }
}

@Composable
internal fun EmptyStateContent(
    icon: SymbolIconName,
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    action: @Composable () -> Unit = {}
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(SonSpacing.extraLarge),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        M3SymbolIcon(
            name = icon,
            filled = false,
            contentDescription = null,
            modifier = Modifier.size(SonSizes.iconExtraLarge),
            tint = AppleTheme.colors.secondaryLabel
        )
        Spacer(modifier = Modifier.height(SonSpacing.medium))
        Text(
            text = title,
            style = AppleType.headline,
            color = AppleTheme.colors.label
        )
        if (subtitle != null) {
            Spacer(modifier = Modifier.height(SonSpacing.small))
            Text(
                text = subtitle,
                style = AppleType.footnote,
                color = AppleTheme.colors.secondaryLabel
            )
        }
        Spacer(modifier = Modifier.height(SonSpacing.large))
        action()
    }
}

@Composable
private fun ScanResultContent(result: ScanResult) {
    AppleGroupedSection(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SonLayout.screenMargin)
    ) {
        Column(modifier = Modifier.padding(SonSpacing.medium)) {
            Text(
                text = stringResource(R.string.settings_scan_complete),
                style = AppleType.headline,
                color = AppleTheme.colors.label
            )
            Spacer(modifier = Modifier.height(SonSpacing.mediumSmall))
            ScanStatRow(stringResource(R.string.settings_songs_found), stringResource(R.string.settings_songs_count, result.songsFound))
            ScanStatRow(stringResource(R.string.settings_albums_found), stringResource(R.string.settings_albums_count, result.albumsFound))
            ScanStatRow(stringResource(R.string.settings_artists_found), stringResource(R.string.settings_artists_count, result.artistsFound))
            ScanStatRow(stringResource(R.string.settings_time_elapsed), stringResource(R.string.settings_milliseconds, result.duration))
        }
    }
}

@Composable
private fun ScanStatRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = SonSpacing.extraSmall),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = AppleType.footnote,
            color = AppleTheme.colors.secondaryLabel
        )
        Text(
            text = value,
            style = AppleType.footnote,
            color = AppleTheme.colors.label
        )
    }
}

@Composable
private fun ScanningProgressContent(uiState: SettingsUiState, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(SonSpacing.medium)
    ) {
        AppleGroupedSection(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(SonSpacing.medium)) {
                Text(
                    text = stringResource(R.string.settings_scanning),
                    style = AppleType.headline,
                    color = AppleTheme.colors.label
                )
                Spacer(modifier = Modifier.height(SonSpacing.medium))
                LinearWavyProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    progress = { uiState.scanProgress }
                )
                Spacer(modifier = Modifier.height(SonSpacing.mediumSmall))
                Text(
                    text = stringResource(R.string.settings_scan_progress, uiState.songsProcessed, uiState.totalSongs),
                    style = AppleType.footnote,
                    color = AppleTheme.colors.secondaryLabel
                )
                Text(
                    text = when (uiState.scanStep) {
                        SettingsScanStep.QueryingMediaStore -> stringResource(R.string.settings_scan_querying)
                        SettingsScanStep.SavingToDatabase -> stringResource(R.string.settings_scan_saving)
                        else -> ""
                    },
                    style = AppleType.caption1,
                    color = AppleTheme.colors.secondaryLabel
                )
            }
        }
    }
}

// ════════════════════════════════════════════════════════════════
// 排除文件夹
// ════════════════════════════════════════════════════════════════

@Composable
internal fun ExcludeFoldersContent(
    folders: List<ExcludedFolder>,
    isLoading: Boolean,
    onRemoveFolder: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    when {
        // 排除列表存在 DataStore 里，读一次是毫秒级：延迟现身，别闪一帧转圈。
        isLoading -> SonLoadingState(modifier = modifier)
        folders.isEmpty() -> EmptyStateContent(
            icon = SymbolIconName.Folder,
            title = stringResource(R.string.settings_empty_exclude_title),
            subtitle = stringResource(R.string.settings_empty_exclude_subtitle),
            modifier = modifier
        )
        else -> LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = SonSpacing.small,
                bottom = appleBottomBarClearance()
            )
        ) {
            items(folders, key = { it.path }) { folder ->
                ExcludedFolderItem(
                    folder = folder,
                    onDelete = { onRemoveFolder(folder.path) }
                )
            }
        }
    }
}

@Composable
private fun ExcludedFolderItem(
    folder: ExcludedFolder,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        M3SymbolIcon(
            name = SymbolIconName.Folder,
            filled = true,
            contentDescription = null,
            tint = AppleTheme.colors.secondaryLabel,
            size = 20.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = getFolderDisplayName(folder.path),
                style = AppleType.settingsTitle,
                color = AppleTheme.colors.label
            )
            Text(
                text = folder.path,
                style = AppleType.settingsSubtitle,
                color = AppleTheme.colors.secondaryLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        AppleIconButton(
            icon = SymbolIconName.Delete,
            contentDescription = stringResource(R.string.settings_delete_desc),
            onClick = onDelete,
            tint = AppleTheme.colors.systemRed,
            size = 20.dp
        )
    }
}

// ════════════════════════════════════════════════════════════════
// API Key 配置
// ════════════════════════════════════════════════════════════════

internal fun getFolderPathFromUri(uri: Uri): String? {
    val path = uri.path ?: return null
    val treeDocumentId = path.substringAfterLast(":")
    return "/storage/emulated/0/$treeDocumentId"
}

private fun getFolderDisplayName(path: String): String {
    return path.substringAfterLast("/")
}
