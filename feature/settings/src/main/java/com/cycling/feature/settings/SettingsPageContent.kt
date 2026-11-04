@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.cycling.feature.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cycling.core.designsystem.apple.AppleGroupedSection
import com.cycling.core.designsystem.apple.AppleDims
import com.cycling.core.designsystem.apple.AppleSettingsSectionTitle
import com.cycling.core.designsystem.apple.AppleSettingsSeparator
import com.cycling.core.designsystem.apple.AppleSettingsNavRow as SettingsNavigationRow
import com.cycling.core.designsystem.apple.AppleSettingsRow as SettingsRow
import com.cycling.core.designsystem.apple.AppleSettingsSwitchRow as SettingsSwitchRow
import com.cycling.core.designsystem.apple.AppleTopBar
import com.cycling.core.designsystem.components.SonGlyph
import com.cycling.core.designsystem.components.SymbolIconName
import com.cycling.core.designsystem.theme.SonSizes
import com.cycling.core.designsystem.theme.SonSpacing

/**
 * 主设置页的一行。
 *
 * 同一份模型既给渲染用，也给搜索过滤提供匹配文本 —— 行是内联声明的话，
 * 想让搜索框「找得到但点不进去」几乎不可能，所以这里把行抽成数据。
 */
internal class SettingsEntry(
    val title: String,
    val supporting: String? = null,
    /** 标题里没有、但用户可能输入的检索词（EQ / API / M3U 之类）。 */
    val keywords: String = "",
    val icon: SymbolIconName? = null,
    val glyph: SonGlyph? = null,
    val checked: Boolean? = null,
    val enabled: Boolean = true,
    val onClick: (() -> Unit)? = null,
    val onCheckedChange: ((Boolean) -> Unit)? = null,
    /** 不是标准行时（歌词源排序）整块自定义内容。 */
    val custom: (@Composable () -> Unit)? = null
) {
    fun matches(query: String): Boolean =
        query.isBlank() || "$title ${supporting.orEmpty()} $keywords".contains(query, ignoreCase = true)
}

internal class SettingsSectionSpec(val title: String, val entries: List<SettingsEntry>)

/** 把 [SettingsEntry] 渲染成对应的行组件。 */
@Composable
private fun SettingsEntryRow(entry: SettingsEntry) {
    val custom = entry.custom
    if (custom != null) {
        custom()
        return
    }
    val onClick = entry.onClick
    val checked = entry.checked
    val onChange = entry.onCheckedChange
    when {
        checked != null && onChange != null -> {
            val icon = entry.icon ?: return
            SettingsSwitchRow(
                icon = icon,
                title = entry.title,
                supporting = entry.supporting,
                checked = checked,
                enabled = entry.enabled,
                onCheckedChange = onChange
            )
        }

        onClick != null -> when {
            entry.icon != null -> SettingsNavigationRow(
                icon = entry.icon,
                title = entry.title,
                supporting = entry.supporting,
                onClick = onClick
            )

            entry.glyph != null -> SettingsNavigationRow(
                glyph = entry.glyph,
                title = entry.title,
                supporting = entry.supporting,
                onClick = onClick
            )

            else -> Unit
        }

        // 纯信息行：没有动作，行尾也不放箭头。
        entry.icon != null -> SettingsRow(
            icon = entry.icon,
            title = entry.title,
            supporting = entry.supporting
        )

        entry.glyph != null -> SettingsRow(
            glyph = entry.glyph,
            title = entry.title,
            supporting = entry.supporting
        )
    }
}

/**
 * 一个分区：[title] + 玻璃分组卡。行分隔线由这里统一插入，
 * 因此「过滤后只剩一行」的情况不会留下一条孤零零的线。
 */
@Composable
internal fun SettingsSectionBlock(section: SettingsSectionSpec, visible: List<SettingsEntry>) {
    if (visible.isEmpty()) return
    AppleSettingsSectionTitle(section.title)
    AppleGroupedSection(modifier = Modifier.fillMaxWidth()) {
        visible.forEachIndexed { index, entry ->
            if (index > 0) AppleSettingsSeparator()
            key(entry.title) { SettingsEntryRow(entry) }
        }
    }
    Spacer(modifier = Modifier.height(SettingsSectionGap))
}

// ════════════════════════════════════════════════════════════════
// 主设置页
// ════════════════════════════════════════════════════════════════

/**
 * 主设置页的水平页边距。
 *
 * 取 16dp 是为了和 `AppleTopBar` 里大标题的左边缘（`AppleDims.padding` = 16dp）对齐 ——
 * MeloX 那边能用 20dp，是因为它的顶栏自身没有内边距。
 */
internal val SettingsPageMargin = 16.dp

/** 主设置页的分区标题到卡片的间距。 */
internal val SettingsSectionGap = 20.dp

/** 带前置图标的列表项，分隔线缩进到文字起始处。 */
internal val listDividerIndent: Dp =
    SonSizes.listItemHorizontalPadding + SonSizes.iconMedium + SonSpacing.medium
