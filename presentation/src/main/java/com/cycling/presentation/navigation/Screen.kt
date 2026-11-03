package com.cycling.presentation.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

sealed interface Screen : NavKey {

    @Serializable
    data object Home : Screen

    @Serializable
    data object Search : Screen

    @Serializable
    data object Library : Screen

    @Serializable
    data class SongDetail(val songId: Long) : Screen

    @Serializable
    data object Lyrics : Screen

    @Serializable
    data class AiInfo(val type: String, val name: String, val artist: String = "") : Screen

    /** 听歌统计：本周累计、时间脉络、常听。 */
    @Serializable
    data object Stats : Screen

    /** 听歌排行榜：时长榜 / 次数榜 × 日周月总 + 乐迷档案。 */
    @Serializable
    data object Leaderboard : Screen

    /** 下载管理：在线曲目的离线队列与已完成文件。 */
    @Serializable
    data object Downloads : Screen

    /** 元数据刮削：用在线目录补全本地歌曲的标题 / 艺术家 / 专辑 / 封面。 */
    @Serializable
    data object MetadataScrape : Screen

    /** 歌单广场：QQ 音乐的推荐歌单与榜单（只逛不写库，见 ADR-0001）。 */
    @Serializable
    data object Square : Screen

    /**
     * 广场里点开的歌单 / 榜单。
     *
     * 展示用的元数据（标题 / 封面 / 策展人 / 更新频率）由上一页带过来，头部首帧就能画出来，
     * 不必等详情接口；曲目本身仍然现取。
     */
    @Serializable
    data class SquareDetail(
        val kind: SquareDetailKind,
        val id: String,
        val title: String,
        val creator: String = "",
        val coverUrl: String? = null,
        /** 卡片上已知的曲目数，用于头部元数据行；详情加载完成后以实际曲目为准。 */
        val trackCount: Int = 0,
        /** 榜单的更新频率文案（「每日更新」），歌单为空。 */
        val updateTip: String = ""
    ) : Screen
}

/** 广场详情的两种形态。歌单按歌单原顺序，榜单按榜单位次。 */
@Serializable
enum class SquareDetailKind { PLAYLIST, CHART }

sealed interface LibraryDestination : Screen {
    @Serializable
    data object Songs : LibraryDestination

    @Serializable
    data object Albums : LibraryDestination

    @Serializable
    data object Artists : LibraryDestination

    @Serializable
    data object MyMusic : LibraryDestination

    @Serializable
    data object Folders : LibraryDestination

    @Serializable
    data class AlbumDetail(val albumId: Long) : LibraryDestination

    @Serializable
    data class ArtistDetail(val artistId: Long) : LibraryDestination

    @Serializable
    data class PlaylistDetail(val playlistId: Long) : LibraryDestination
}

sealed interface SettingsDestination : Screen {
    @Serializable
    data object Main : SettingsDestination
}
