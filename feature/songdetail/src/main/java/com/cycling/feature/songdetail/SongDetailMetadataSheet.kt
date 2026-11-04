@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.cycling.feature.songdetail

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cycling.core.designsystem.apple.AppleSheet
import com.cycling.core.designsystem.apple.AppleSheetRow
import com.cycling.core.designsystem.apple.AppleSheetTitle
import com.cycling.core.designsystem.components.SymbolIconName
import com.cycling.core.model.CoverCandidate
import com.cycling.core.designsystem.R

/**
 * 在线元数据补全。
 *
 * 与封面选择器共用同一批在线搜索结果（`CoverCandidate` 现在同时带封面与文本字段），区别只在
 * 选中之后做什么：封面面板立刻下载图片，这里只把标题/艺术家/专辑/年份/流派/音轨号等填进编辑器，
 * 等页面保存才落库 —— 和歌词版本选择、LRC 元数据写回是同一条「编辑页的东西保存才生效」规则。
 *
 * 来源只报了什么就填什么：没报的字段保持用户已经填好的值，不会被空值覆盖。
 */
@Composable
internal fun MetadataCandidatesSheet(
    candidates: List<CoverCandidate>,
    isLoading: Boolean,
    onSelect: (String) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    AppleSheet(onDismiss = onDismiss) {
        AppleSheetTitle(
            title = stringResource(R.string.song_detail_metadata_online_title),
            subtitle = stringResource(R.string.song_detail_metadata_online_hint)
        )

        Row(modifier = Modifier.padding(horizontal = 8.dp)) {
            SheetTextAction(
                label = stringResource(R.string.song_detail_cover_search),
                icon = SymbolIconName.Refresh,
                onClick = onRetry
            )
        }

        when {
            isLoading -> SheetStatus(stringResource(R.string.song_detail_metadata_online_searching))

            candidates.isEmpty() -> SheetEmptyState(
                message = stringResource(R.string.song_detail_metadata_online_empty),
                hint = stringResource(R.string.song_detail_metadata_online_empty_hint)
            )

            else -> CandidateList(candidates, onSelect) { candidate, onClick ->
                MetadataCandidateItem(candidate = candidate, onClick = onClick)
            }
        }
    }
}

@Composable
private fun MetadataCandidateItem(
    candidate: CoverCandidate,
    onClick: () -> Unit
) {
    AppleSheetRow(
        title = candidate.title ?: candidate.album.orEmpty(),
        subtitle = buildString {
            val artistAlbum = listOfNotNull(candidate.artist, candidate.album)
                .joinToString(" · ")
            if (artistAlbum.isNotEmpty()) append(artistAlbum)
            val facts = candidateFacts(candidate)
            if (facts.isNotEmpty()) {
                if (isNotEmpty()) append(" · ")
                append(facts)
            }
        },
        onClick = onClick,
        leading = { CandidateArtwork(candidate) },
        trailing = { CandidateBestMatchTrailing(candidate) }
    )
}

/** 年份 · 音轨 · 流派 · 来源：一行说清这条命中带了哪些可填的字段。 */
@Composable
private fun candidateFacts(candidate: CoverCandidate): String {
    val track = candidate.trackNumber
    val trackLabel = if (track != null) {
        stringResource(R.string.song_detail_metadata_online_track, track)
    } else {
        null
    }
    return listOfNotNull(
        candidate.year,
        trackLabel,
        candidate.genre,
        coverSourceLabel(candidate.source)
    ).joinToString(" · ")
}
