@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.cycling.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cycling.core.designsystem.apple.appleBottomBarClearance
import com.cycling.core.designsystem.apple.AppleSeparator
import com.cycling.core.designsystem.apple.AppleGroupedSection
import com.cycling.core.designsystem.apple.AppleDims
import com.cycling.core.designsystem.apple.AppleType
import com.cycling.core.designsystem.apple.AppleTheme
import com.cycling.core.designsystem.components.M3SymbolIcon
import com.cycling.core.designsystem.components.SymbolIconName
import com.cycling.core.designsystem.theme.SonSpacing
import com.cycling.core.model.AudioQuality
import com.cycling.core.model.LibraryStats
import com.cycling.core.ui.components.PieChart
import com.cycling.core.ui.components.PieChartData
import com.cycling.core.ui.components.SonLoadingState
import com.cycling.core.designsystem.R

private data class QualityStatItemUi(
    val quality: AudioQuality,
    val count: Int,
    val percentage: Float,
    val color: Color
)

@Composable
internal fun LibraryStatsContent(
    stats: LibraryStats?,
    isLoading: Boolean,
    modifier: Modifier = Modifier
) {
    when {
        // 统计是本地 Room 聚合（毫秒级）：延迟现身，避免一闪而过。
        isLoading -> SonLoadingState(modifier = modifier)
        stats != null && stats.totalSongs > 0 -> Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(SonSpacing.medium),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ChartSection(stats = stats)
            Spacer(modifier = Modifier.height(SonSpacing.large))
            StatsDetailSection(stats = stats)
            Spacer(modifier = Modifier.height(appleBottomBarClearance()))
        }
        else -> EmptyStateContent(
            icon = SymbolIconName.LibraryMusic,
            title = stringResource(R.string.settings_stats_empty_title),
            subtitle = stringResource(R.string.settings_stats_empty_subtitle),
            modifier = modifier
        )
    }
}

/** 各音质档位对应的图表语义色，全部取自主题角色。 */
@Composable
private fun qualityColor(quality: AudioQuality): Color = when (quality) {
    AudioQuality.HR -> AppleTheme.colors.systemRed
    AudioQuality.SQ -> AppleTheme.colors.key
    AudioQuality.HQ -> AppleTheme.colors.secondaryLabel
    AudioQuality.OTHERS -> AppleTheme.colors.tertiaryLabel
}

@Composable
private fun ChartSection(stats: LibraryStats) {
    var selectedIndex by remember { mutableStateOf(-1) }

    val pieData = listOf(
        PieChartData(stats.hrCount.toFloat(), qualityColor(AudioQuality.HR), "HR"),
        PieChartData(stats.sqCount.toFloat(), qualityColor(AudioQuality.SQ), "SQ"),
        PieChartData(stats.hqCount.toFloat(), qualityColor(AudioQuality.HQ), "HQ"),
        PieChartData(stats.othersCount.toFloat(), qualityColor(AudioQuality.OTHERS), "Others")
    ).filter { it.value > 0 }

    AppleGroupedSection(modifier = Modifier.fillMaxWidth()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(SonSpacing.large)
        ) {
            Text(
                text = stringResource(R.string.settings_audio_quality_title),
                style = AppleType.headline,
                color = AppleTheme.colors.label
            )
            Spacer(modifier = Modifier.height(SonSpacing.medium))

            PieChart(
                data = pieData,
                selectedIndex = selectedIndex,
                onSliceClick = { selectedIndex = it }
            )

            Spacer(modifier = Modifier.height(SonSpacing.medium))

            Text(
                text = stringResource(R.string.settings_stats_total, stats.totalSongs),
                style = AppleType.footnote,
                color = AppleTheme.colors.secondaryLabel
            )

            if (selectedIndex in pieData.indices) {
                Spacer(modifier = Modifier.height(SonSpacing.small))
                val selected = pieData[selectedIndex]
                val percentage = (selected.value / stats.totalSongs.toFloat() * 100).toInt()
                Text(
                    text = "${selected.label}: ${percentage}%",
                    style = AppleType.footnoteEmphasized,
                    color = selected.color
                )
            }
        }
    }
}

@Composable
private fun StatsDetailSection(stats: LibraryStats) {
    val items = listOf(
        QualityStatItemUi(AudioQuality.HR, stats.hrCount, stats.hrPercentage, qualityColor(AudioQuality.HR)),
        QualityStatItemUi(AudioQuality.SQ, stats.sqCount, stats.sqPercentage, qualityColor(AudioQuality.SQ)),
        QualityStatItemUi(AudioQuality.HQ, stats.hqCount, stats.hqPercentage, qualityColor(AudioQuality.HQ)),
        QualityStatItemUi(AudioQuality.OTHERS, stats.othersCount, stats.othersPercentage, qualityColor(AudioQuality.OTHERS))
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.settings_stats_detail),
            style = AppleType.headline,
            color = AppleTheme.colors.label,
            modifier = Modifier.padding(bottom = SonSpacing.mediumSmall)
        )

        AppleGroupedSection(modifier = Modifier.fillMaxWidth()) {
            items.forEachIndexed { index, item ->
                StatItemRow(item = item)
                if (index < items.lastIndex) {
                    AppleSeparator(leadingInset = listDividerIndent)
                }
            }
        }
    }
}

@Composable
private fun StatItemRow(item: QualityStatItemUi) {
    val (icon, title, description) = when (item.quality) {
        AudioQuality.HR -> Triple(
            SymbolIconName.GraphicEq,
            stringResource(R.string.settings_quality_hr),
            stringResource(R.string.settings_quality_hr_desc)
        )
        AudioQuality.SQ -> Triple(
            SymbolIconName.HighQuality,
            stringResource(R.string.settings_quality_sq),
            stringResource(R.string.settings_quality_sq_desc)
        )
        AudioQuality.HQ -> Triple(
            SymbolIconName.BarChart,
            stringResource(R.string.settings_quality_hq),
            stringResource(R.string.settings_quality_hq_desc)
        )
        AudioQuality.OTHERS -> Triple(
            SymbolIconName.LibraryMusic,
            stringResource(R.string.settings_quality_others),
            stringResource(R.string.settings_quality_others_desc)
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(AppleDims.cornerS))
                .background(item.color.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
        ) {
            M3SymbolIcon(
                name = icon,
                filled = true,
                contentDescription = null,
                tint = item.color,
                size = 18.dp
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = AppleType.settingsTitle, color = AppleTheme.colors.label)
            Text(
                text = description,
                style = AppleType.settingsSubtitle,
                color = AppleTheme.colors.secondaryLabel
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = stringResource(R.string.settings_quality_count, item.count),
                style = AppleType.footnoteEmphasized,
                color = item.color
            )
            Text(
                text = "%.1f%%".format(item.percentage),
                style = AppleType.caption1,
                color = AppleTheme.colors.secondaryLabel
            )
        }
    }
}

// ════════════════════════════════════════════════════════════════
// 工具函数
// ════════════════════════════════════════════════════════════════
