package com.cycling.domain.repository

import com.cycling.domain.model.ImportedPlaylist
import com.cycling.domain.online.model.QQMusicChart
import com.cycling.domain.online.model.MusicInfo
import com.cycling.domain.online.model.SquareCategory
import com.cycling.domain.online.model.SquarePage
import com.cycling.domain.online.model.SquarePlaylist

/**
 * 歌单广场（QQ 音乐推荐歌单 + 榜单）。
 *
 * 只读：广场里的东西不写用户资料库 —— 想留下来走 [com.cycling.domain.usecase.ImportOnlinePlaylistUseCase]
 * 导入成本地歌单，那是唯一一条写入路径。
 *
 * 缓存策略见 ADR-0002：推荐列表、榜单列表、榜单曲目落在 `filesDir/playlist_square/` 下的
 * JSON 文件里，TTL 30 分钟；歌单曲目不缓存。
 *
 * 三个带 [forceRefresh] 的方法都要遵守同一套规则：
 * - 不强制刷新时，命中未过期缓存就直接返回（`fromCache = true, stale = false`）；
 * - 命中已过期缓存也返回（`stale = true`），由界面决定何时静默刷新；
 * - 没有缓存或强制刷新时才走网络；网络失败**抛异常**，让界面区分「空」与「失败」。
 */
interface PlaylistSquareRepository {

    /** 广场的分类列表。纯本地静态数据，不触网。 */
    suspend fun categories(): List<SquareCategory>

    /** 推荐歌单，按下标分页（`page` 从 1 开始）。 */
    suspend fun playlists(
        category: SquareCategory,
        page: Int = 1,
        forceRefresh: Boolean = false
    ): SquarePage<SquarePlaylist>

    /** 榜单列表。服务端一次给全，不分页；形状仍是 [SquarePage] 以便共享缓存状态。 */
    suspend fun charts(forceRefresh: Boolean = false): SquarePage<QQMusicChart>

    /** 榜单曲目，按榜单位次顺序分页返回。 */
    suspend fun chartTracks(
        chartId: String,
        page: Int = 1,
        forceRefresh: Boolean = false
    ): SquarePage<MusicInfo>

    /**
     * 歌单详情（封面 / 名称 / 简介 / 全量曲目）。
     *
     * 返回 [ImportedPlaylist] 而不是私有类型：详情到导入之间不需要再做一次转换。
     * 匿名可读；歌单不可读（私密 / 已删除）时返回 null。
     */
    suspend fun playlist(playlistId: String): ImportedPlaylist?
}
