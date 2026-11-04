@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.cycling.feature.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cycling.core.designsystem.apple.AppleType
import com.cycling.core.designsystem.apple.AppleTheme
import com.cycling.core.designsystem.components.M3SymbolIcon
import com.cycling.core.designsystem.components.SymbolIconName
import com.cycling.core.designsystem.theme.SonSizes
import com.cycling.core.designsystem.theme.SonSpacing
import com.cycling.core.model.LyricsProvider
import com.cycling.core.designsystem.R

/**
 * The provider priority list, in the order the repository tries them.
 *
 * Reordering rather than picking one winner is the whole point: the list is a fallback chain, so a
 * NetEase outage degrades to LRCLIB instead of to no lyrics.
 */
@Composable
internal fun LyricsProviderOrder(
    providers: List<LyricsProvider>,
    onMoveProvider: (LyricsProvider, Int) -> Unit
) {
    Text(
        text = stringResource(R.string.settings_lyrics_provider_order),
        style = AppleType.caption1Emphasized,
        color = AppleTheme.colors.secondaryLabel,
        modifier = Modifier.padding(
            start = SonSizes.listItemHorizontalPadding,
            top = SonSpacing.mediumSmall,
            bottom = SonSpacing.extraSmall
        )
    )
    providers.forEachIndexed { index, provider ->
        LyricsProviderRow(
            position = index + 1,
            provider = provider,
            canMoveUp = index > 0,
            canMoveDown = index < providers.lastIndex,
            onMove = { offset -> onMoveProvider(provider, offset) }
        )
    }
    Spacer(modifier = Modifier.height(SonSpacing.small))
}

@Composable
private fun LyricsProviderRow(
    position: Int,
    provider: LyricsProvider,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMove: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SonSizes.listItemHorizontalPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = position.toString(),
            style = AppleType.caption1Emphasized,
            color = AppleTheme.colors.secondaryLabel,
            modifier = Modifier.width(SonSizes.iconLarge)
        )
        Text(
            text = stringResource(provider.labelRes()),
            style = AppleType.body,
            color = AppleTheme.colors.label,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = { onMove(-1) },
            enabled = canMoveUp
        ) {
            M3SymbolIcon(
                name = SymbolIconName.KeyboardArrowUp,
                filled = true,
                contentDescription = stringResource(R.string.settings_lyrics_provider_move_up),
                modifier = Modifier.size(SonSizes.iconSmall)
            )
        }
        IconButton(
            onClick = { onMove(1) },
            enabled = canMoveDown
        ) {
            M3SymbolIcon(
                name = SymbolIconName.KeyboardArrowDown,
                filled = true,
                contentDescription = stringResource(R.string.settings_lyrics_provider_move_down),
                modifier = Modifier.size(SonSizes.iconSmall)
            )
        }
    }
}

@StringRes
internal fun LyricsProvider.labelRes(): Int = when (this) {
    LyricsProvider.AMLL -> R.string.settings_lyrics_provider_amll
    LyricsProvider.NETEASE -> R.string.settings_lyrics_provider_netease
    LyricsProvider.QQ_MUSIC -> R.string.settings_lyrics_provider_qq_music
    LyricsProvider.KUGOU -> R.string.settings_lyrics_provider_kugou
    LyricsProvider.LRCLIB -> R.string.settings_lyrics_provider_lrclib
    LyricsProvider.LX -> R.string.settings_lyrics_provider_lx
}

// ════════════════════════════════════════════════════════════════
// 扫描
// ════════════════════════════════════════════════════════════════
