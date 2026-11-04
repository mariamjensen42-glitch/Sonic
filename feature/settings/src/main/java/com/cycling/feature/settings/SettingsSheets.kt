@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.cycling.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cycling.core.designsystem.apple.AppleActionButton
import com.cycling.core.designsystem.apple.AppleSeparator
import com.cycling.core.designsystem.apple.AppleTextAction
import com.cycling.core.designsystem.apple.AppleAlert
import com.cycling.core.designsystem.apple.AppleIconButton
import com.cycling.core.designsystem.apple.AppleSheet
import com.cycling.core.designsystem.apple.AppleSheetRow
import com.cycling.core.designsystem.apple.AppleSheetTitle
import com.cycling.core.designsystem.apple.AppleSwitch
import com.cycling.core.designsystem.apple.AppleType
import com.cycling.core.designsystem.apple.AppleTheme
import com.cycling.core.designsystem.components.M3SymbolIcon
import com.cycling.core.designsystem.components.SymbolIconName
import com.cycling.core.designsystem.theme.SonSpacing
import com.cycling.core.model.CacheUsage
import com.cycling.core.designsystem.R

/** 缓存面板要看的值。 */
internal data class CachePanelState(
    val usage: CacheUsage?,
    val limitBytes: Long,
    val autoCleanEnabled: Boolean
)

/** 缓存面板能触发的动作。 */
internal data class CachePanelActions(
    val onSetLimit: (Long) -> Unit,
    val onSetAutoClean: (Boolean) -> Unit,
    val onClearDisk: (String) -> Unit,
    val onClearLyrics: () -> Unit,
    val onClearAiInfo: () -> Unit,
    val onClearAll: () -> Unit
)

/** 待确认的清理目标。清理是破坏性的，先问一句。 */
private sealed interface CacheClearTarget {
    data class Disk(val id: String, val label: String) : CacheClearTarget
    data object Lyrics : CacheClearTarget
    data object AiInfo : CacheClearTarget
    data object All : CacheClearTarget
}

/**
 * 缓存管理面板。上半是可调的上限与自动清理，下半是各类缓存的实际占用。
 *
 * 只列会重新长出来的东西。自定义封面、音源脚本属于用户数据，这里连用量都不显示 ——
 * 显示了就等于暗示"可以清"。
 */
@Composable
internal fun CacheManagerSheet(
    state: CachePanelState,
    actions: CachePanelActions,
    onDismiss: () -> Unit
) {
    var pendingClear by remember { mutableStateOf<CacheClearTarget?>(null) }
    var showLimitDialog by remember { mutableStateOf(false) }
    val usage = state.usage

    AppleSheet(onDismiss = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_cache_title),
                        style = AppleType.title2Emphasized,
                        color = AppleTheme.colors.label
                    )
                    Text(
                        text = usage?.let {
                            stringResource(R.string.settings_cache_usage, formatCacheSize(it.diskBytes))
                        } ?: stringResource(R.string.settings_cache_calculating),
                        style = AppleType.footnote,
                        color = AppleTheme.colors.secondaryLabel
                    )
                }
                if (usage != null) {
                    AppleTextAction(
                        label = stringResource(R.string.settings_cache_clear_all),
                        onClick = { pendingClear = CacheClearTarget.All },
                        tint = AppleTheme.colors.systemRed
                    )
                }
            }

            Spacer(modifier = Modifier.height(SonSpacing.small))

            CacheRow(
                label = stringResource(R.string.settings_cache_limit),
                supporting = if (state.autoCleanEnabled) {
                    formatCacheSize(state.limitBytes)
                } else {
                    stringResource(R.string.settings_cache_limit_off)
                },
                onClick = { showLimitDialog = true },
                trailing = {
                    M3SymbolIcon(
                        name = SymbolIconName.KeyboardArrowRight,
                        filled = true,
                        contentDescription = null,
                        tint = AppleTheme.colors.secondaryLabel
                    )
                }
            )
            AppleSeparator(leadingInset = listDividerIndent)
            CacheRow(
                label = stringResource(R.string.settings_cache_auto_clean),
                supporting = stringResource(R.string.settings_cache_auto_clean_desc),
                onClick = { actions.onSetAutoClean(!state.autoCleanEnabled) },
                trailing = {
                    // 整行已可点（onClick 里翻状态），开关自己不接手势。
                    AppleSwitch(checked = state.autoCleanEnabled)
                }
            )

            if (usage != null && (usage.diskCaches.isNotEmpty() || usage.lyricsEntries > 0 ||
                    usage.aiInfoEntries > 0)
            ) {
                AppleSeparator(leadingInset = listDividerIndent)
                usage.diskCaches.forEach { cache ->
                    val label = diskCacheLabel(cache.id)
                    CacheRow(
                        label = label,
                        supporting = formatCacheSize(cache.bytes),
                        onClick = null,
                        trailing = {
                            AppleIconButton(
                                icon = SymbolIconName.Delete,
                                contentDescription = stringResource(R.string.settings_cache_clear_desc),
                                onClick = { pendingClear = CacheClearTarget.Disk(cache.id, label) },
                                tint = AppleTheme.colors.systemRed,
                                size = 20.dp
                            )
                        }
                    )
                    AppleSeparator(leadingInset = listDividerIndent)
                }
                CacheRow(
                    label = stringResource(R.string.settings_cache_lyrics),
                    supporting = stringResource(R.string.settings_cache_entries, usage.lyricsEntries),
                    onClick = null,
                    trailing = {
                        AppleIconButton(
                            icon = SymbolIconName.Delete,
                            contentDescription = stringResource(R.string.settings_cache_clear_desc),
                            onClick = { pendingClear = CacheClearTarget.Lyrics },
                            tint = AppleTheme.colors.systemRed,
                            size = 20.dp
                        )
                    }
                )
                AppleSeparator(leadingInset = listDividerIndent)
                CacheRow(
                    label = stringResource(R.string.settings_cache_ai),
                    supporting = stringResource(R.string.settings_cache_entries, usage.aiInfoEntries),
                    onClick = null,
                    trailing = {
                        AppleIconButton(
                            icon = SymbolIconName.Delete,
                            contentDescription = stringResource(R.string.settings_cache_clear_desc),
                            onClick = { pendingClear = CacheClearTarget.AiInfo },
                            tint = AppleTheme.colors.systemRed,
                            size = 20.dp
                        )
                    }
                )
            }

            Text(
                text = stringResource(R.string.settings_cache_hint),
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = SonSpacing.medium),
                style = AppleType.footnote,
                color = AppleTheme.colors.secondaryLabel
            )

            Spacer(modifier = Modifier.height(SonSpacing.medium))
        }
    }

    if (showLimitDialog) {
        SettingsOptionSheet(
            title = stringResource(R.string.settings_cache_limit),
            subtitle = stringResource(R.string.settings_cache_limit_desc),
            options = CacheLimitPresetsMb.map { mb ->
                val bytes = mb.toLong() * 1024 * 1024
                SheetOption(
                    label = stringResource(R.string.settings_cache_limit_mb, mb),
                    selected = bytes == state.limitBytes,
                    onClick = { actions.onSetLimit(bytes) }
                )
            },
            cancelLabel = stringResource(R.string.settings_cache_cancel),
            onDismiss = { showLimitDialog = false }
        )
    }

    pendingClear?.let { target ->
        CacheConfirmDialog(
            target = target,
            onConfirm = {
                when (target) {
                    is CacheClearTarget.Disk -> actions.onClearDisk(target.id)
                    CacheClearTarget.Lyrics -> actions.onClearLyrics()
                    CacheClearTarget.AiInfo -> actions.onClearAiInfo()
                    CacheClearTarget.All -> actions.onClearAll()
                }
            },
            onDismiss = { pendingClear = null }
        )
    }
}

/** 上限档位，MB。 */
private val CacheLimitPresetsMb = listOf(128, 256, 512, 1024, 2048)

internal data class SheetOption(
    val label: String,
    val selected: Boolean = false,
    val onClick: () -> Unit
)

/** 单选项面板：缓存上限与睡眠定时器共用，选中行带勾、可选底部取消按钮。 */
@Composable
internal fun SettingsOptionSheet(
    title: String,
    options: List<SheetOption>,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    cancelLabel: String? = null
) {
    AppleSheet(onDismiss = onDismiss) {
        AppleSheetTitle(title = title, subtitle = subtitle)
        options.forEach { option ->
            AppleSheetRow(
                title = option.label,
                onClick = {
                    option.onClick()
                    onDismiss()
                },
                trailing = if (option.selected) {
                    {
                        M3SymbolIcon(
                            name = SymbolIconName.Check,
                            filled = true,
                            contentDescription = null,
                            tint = AppleTheme.colors.key,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    null
                }
            )
        }
        if (cancelLabel != null) {
            Spacer(modifier = Modifier.height(8.dp))
            AppleActionButton(
                label = cancelLabel,
                onClick = onDismiss,
                filled = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )
        }
    }
}

@Composable
private fun CacheConfirmDialog(
    target: CacheClearTarget,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val description = when (target) {
        is CacheClearTarget.Disk ->
            stringResource(R.string.settings_cache_confirm_disk, target.label)
        CacheClearTarget.Lyrics -> stringResource(R.string.settings_cache_confirm_lyrics)
        CacheClearTarget.AiInfo -> stringResource(R.string.settings_cache_confirm_ai)
        CacheClearTarget.All -> stringResource(R.string.settings_cache_confirm_all)
    }
    AppleAlert(
        title = stringResource(R.string.settings_cache_confirm_title),
        message = description,
        confirmLabel = stringResource(R.string.settings_cache_confirm_action),
        onConfirm = {
            onConfirm()
            onDismiss()
        },
        onDismiss = onDismiss,
        dismissLabel = stringResource(R.string.settings_cache_cancel),
        destructive = true
    )
}

@Composable
private fun CacheRow(
    label: String,
    supporting: String,
    onClick: (() -> Unit)?,
    trailing: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = AppleType.body, color = AppleTheme.colors.label)
            Text(
                text = supporting,
                style = AppleType.footnote,
                color = AppleTheme.colors.secondaryLabel
            )
        }
        trailing()
    }
}

/** 目录名由各自的库决定（Coil / OkHttp），认识的给中文名，其余原样显示。 */
@Composable
private fun diskCacheLabel(id: String): String = when (id) {
    "image_cache" -> stringResource(R.string.settings_cache_images)
    "http_cache" -> stringResource(R.string.settings_cache_http)
    else -> id
}

/**
 * 倍速与淡入淡出共用的滑块对话框：拖动时就写回仓库，不等确认。
 */
@Composable
internal fun SettingsSliderDialog(
    title: String,
    valueLabel: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onDismiss: () -> Unit
) {
    AppleAlert(
        title = title,
        confirmLabel = stringResource(R.string.settings_dialog_done),
        onConfirm = onDismiss,
        onDismiss = onDismiss
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = valueLabel,
                style = AppleType.title2Emphasized,
                color = AppleTheme.colors.label,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = valueRange,
                steps = steps
            )
        }
    }
}
