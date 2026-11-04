@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.cycling.feature.settings

import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.cycling.core.designsystem.R
import java.util.Locale

internal fun formatCacheSize(size: Long): String = when {
    size >= 1024 * 1024 * 1024 ->
        String.format(Locale.getDefault(), "%.2f GB", size.toDouble() / (1024 * 1024 * 1024))
    size >= 1024 * 1024 ->
        String.format(Locale.getDefault(), "%.2f MB", size.toDouble() / (1024 * 1024))
    size >= 1024 -> String.format(Locale.getDefault(), "%.2f KB", size.toDouble() / 1024)
    else -> "$size B"
}

/** 睡眠定时器提供的时长，分钟。 */
internal val SleepTimerPresetsMinutes = listOf(15, 30, 45, 60, 90)

/** 向上取整到秒：显示 0:00 却还在响会显得定时器坏了。 */
internal fun formatRemaining(remainingMs: Long): String {
    val totalSeconds = (remainingMs + 999) / 1000
    return String.format(Locale.getDefault(), "%d:%02d", totalSeconds / 60, totalSeconds % 60)
}

internal fun formatSpeed(speed: Float): String =
    String.format(Locale.getDefault(), "%.1fx", speed)

/** 淡入淡出时长。0 不是"零毫秒"，而是关掉 —— 界面上要说清楚，别让人以为是设坏了。 */
@Composable
internal fun formatFadeDuration(durationMs: Long): String =
    if (durationMs <= 0L) {
        stringResource(R.string.settings_audio_fade_off)
    } else {
        stringResource(R.string.settings_audio_fade_value, durationMs)
    }
