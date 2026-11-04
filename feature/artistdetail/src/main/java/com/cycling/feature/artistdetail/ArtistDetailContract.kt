package com.cycling.feature.artistdetail

/**
 * 歌手详情页特有的用户意图。
 *
 * 公共意图（点击、随机、多选、批量收藏、添加到歌单等）见
 * [com.cycling.core.ui.collectiondetail.SongCollectionIntent]，
 * 由基类 [com.cycling.core.ui.collectiondetail.CollectionDetailViewModel] 分发。
 */
sealed interface ArtistDetailIntent {
    /** 切换单曲收藏。 */
    data class ToggleFavorite(val songId: Long) : ArtistDetailIntent
}
