package com.cycling.core.network.qqmusic

import com.cycling.core.network.playlist.QqPlaylistApi
import com.cycling.core.model.ImportedPlaylist
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 歌单广场的三支 QQ 接口。
 *
 * 协议细节（`comm` / `req_0` / `g_tk` / 错误解析）全在 [QQMusicMusicuClient] 里，
 * 这里只表达业务：推荐歌单一页、榜单列表、榜单曲目一页。
 *
 * 三支接口**都不需要登录**（游客态实测可用）。登录态如果存在会带上，只是让推荐更贴合账号，
 * 不带也照常返回数据 —— 广场不能被登录墙挡住。
 */
@Singleton
class QQMusicSquareApi @Inject constructor(
    private val musicu: QQMusicMusicuClient,
    private val playlistApi: QqPlaylistApi
) {

    /** 推荐歌单。`From` 是偏移量（不是页码），服务端上限 400；`Size` ≤ 100，0 会报错。 */
    suspend fun recommendFeed(from: Int, size: Int): JsonObject =
        musicu.call(
            module = "music.playlist.PlaylistSquare",
            method = "GetRecommendFeed",
            param = buildJsonObject {
                put("From", from.coerceIn(0, MAX_RECOMMEND_FROM))
                put("Size", size.coerceIn(1, MAX_RECOMMEND_SIZE))
            }
        )

    /** 榜单列表。一次给全（分组 × 榜单），不分页。 */
    suspend fun topLists(): JsonObject =
        musicu.call(module = "music.musicToplist.Toplist", method = "GetAll")

    /**
     * 榜单曲目一页。
     *
     * 分页参数是 `offset` + `num`；`page` / `pageSize` 会被服务端忽略（实测），别混着传。
     */
    suspend fun topListDetail(topId: String, offset: Int, num: Int): JsonObject =
        musicu.call(
            module = "music.musicToplist.Toplist",
            method = "GetDetail",
            param = buildJsonObject {
                put("topId", topId.toLongOrNull() ?: 0L)
                put("offset", offset.coerceAtLeast(0))
                put("num", num.coerceIn(1, MAX_CHART_PAGE_SIZE))
            }
        )

    /**
     * 歌单详情：复用公开的 `fcg_ucc_getcdinfo_byids_cp`，不走 `musicu`。
     *
     * 那支一次就把全量曲目（几百首不分页）给回来，比 `sirius` 那套省事，且匿名可读。
     */
    suspend fun playlist(playlistId: String): ImportedPlaylist? =
        playlistApi.fetchByDisstid(playlistId)

    private companion object {
        const val MAX_RECOMMEND_FROM = 400
        const val MAX_RECOMMEND_SIZE = 100
        const val MAX_CHART_PAGE_SIZE = 200
    }
}
