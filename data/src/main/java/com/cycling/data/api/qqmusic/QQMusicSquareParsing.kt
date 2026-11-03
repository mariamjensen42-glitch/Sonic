package com.cycling.data.api.qqmusic

import com.cycling.domain.online.model.ChartUpdateFrequency
import com.cycling.domain.online.model.MusicInfo
import com.cycling.domain.online.model.OnlineSource
import com.cycling.domain.online.model.QQMusicChart
import com.cycling.domain.online.model.SquarePage
import com.cycling.domain.online.model.SquarePlaylist
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * 广场三支接口的解析层。
 *
 * 单独抽出来是为了可测：字段名是 QQ 那套老拼法（`tid` / `play_cnt` / `topId` / `songInfoList`），
 * 而且同一语义在不同模块里叫法不同，只能按「多候选键依次回落」取值。拿真实响应喂进来断言，
 * 比在客户端里塞一层 DTO 更能挡住字段改名。
 *
 * 探针结论（2026-11-03，游客态实测）：
 * - `PlaylistSquare/GetRecommendFeed`：`From` 是偏移量，`Size` ≤ 100（0 会报 1101），`FromLimit` = 400；
 * - `music.musicToplist.Toplist/GetAll`：`group[].toplist[]`，`updateType` 1 = 每天、0 = 每周；
 * - `music.musicToplist.Toplist/GetDetail`：按 `offset` + `num` 分页（`page`/`pageSize` 被忽略），
 *   曲目在 `songInfoList`，位次在 `data.song[].rank`（与 offset 连续，等于下标 + 1）。
 */
internal object QQMusicSquareParsing {

    /** 推荐歌单一页。 */
    fun parseRecommendFeed(data: JsonObject): SquarePage<SquarePlaylist> {
        val list = data.array("List").orEmpty()
        val items = list.mapNotNull { entry ->
            // 每一项都包在 `Playlist.basic` 里；`content.v_item` 是预览曲目，广场不用。
            val basic = entry.obj("Playlist")?.obj("basic") ?: return@mapNotNull null
            val id = basic.firstLong("tid", "dirId", "disstid", "dissid", "id")?.toString()
                ?: basic.firstString("tid", "dirId", "disstid", "dissid", "id").takeIf(String::isNotBlank)
                ?: return@mapNotNull null
            SquarePlaylist(
                id = id,
                title = basic.firstString("title", "name", "dirName", "dissname").ifBlank { "QQ 音乐歌单" },
                coverUrl = (basic.obj("cover")
                    ?.firstString("medium_url", "small_url", "big_url", "default_url"))
                    .orEmpty()
                    .takeIf(String::isNotBlank)
                    ?.toHttps(),
                playCount = basic.firstLong("play_cnt", "playCount", "listenNum") ?: 0L,
                trackCount = (basic.firstLong("song_cnt", "songnum", "songNum") ?: 0L).toInt(),
                creatorName = basic.obj("creator")
                    ?.firstString("nick", "nickname", "name")
                    ?.takeIf(String::isNotBlank),
                description = basic.firstString("desc", "description")
                    .takeIf(String::isNotBlank)
                    ?.replace(TAG_BREAK, "\n")
            )
        }
        return SquarePage(
            items = items,
            hasMore = data.boolean("HasMore") ?: false,
            // FromLimit 是「From 最多能取到多少」，等于这一格的总量上限。
            total = data.int("FromLimit") ?: 0,
            fromCache = false,
            stale = false
        )
    }

    /** 榜单列表。`group` 只是服务端的分组（巅峰榜 / 地区榜…），广场平铺成一张网格。 */
    fun parseCharts(data: JsonObject): List<QQMusicChart> =
        data.array("group").orEmpty().flatMap { group ->
            group.array("toplist").orEmpty().mapNotNull { item ->
                val id = item.firstLong("topId", "tid", "id")?.toString()
                    ?: item.firstString("topId", "tid", "id").takeIf(String::isNotBlank)
                    ?: return@mapNotNull null
                QQMusicChart(
                    id = id,
                    title = item.firstString("title", "name").ifBlank { "QQ 音乐榜单" },
                    coverUrl = item.firstString("frontPicUrl", "mbFrontPicUrl", "headPicUrl", "picUrl")
                        .takeIf(String::isNotBlank)
                        ?.toHttps(),
                    trackCount = (item.firstLong("totalNum", "songNum", "song_cnt") ?: 0L).toInt(),
                    listenCount = item.firstLong("listenNum", "play_cnt") ?: 0L,
                    updateFrequency = when (item.int("updateType")) {
                        1 -> ChartUpdateFrequency.DAILY
                        0 -> ChartUpdateFrequency.WEEKLY
                        else -> ChartUpdateFrequency.UNKNOWN
                    },
                    updateTip = item.firstString("updateTips", "bannerText").takeIf(String::isNotBlank),
                    intro = item.firstString("intro").takeIf(String::isNotBlank)
                )
            }
        }

    /**
     * 榜单曲目一页。
     *
     * 曲目本体在 `songInfoList`（字段齐全：mid / 歌手 / 专辑 / 时长）；
     * `data.song[]` 只是同一批的瘦身版，用来对齐位次，不单独解析。
     */
    fun parseChartTracks(data: JsonObject, offset: Int = 0): SquarePage<MusicInfo> {
        val top = data.obj("data")
        val songs = data.array("songInfoList").orEmpty()
            .ifEmpty { top?.array("song")?.orEmpty().orEmpty() }
        val items = songs.mapNotNull(::parseTrack)
        val total = (top?.firstLong("totalNum", "songNum") ?: 0L).toInt()
        return SquarePage(
            items = items,
            hasMore = total > 0 && offset + items.size < total,
            total = total,
            fromCache = false,
            stale = false
        )
    }

    private fun parseTrack(item: JsonObject): MusicInfo? {
        val mid = item.firstString("mid", "songmid", "songMid")
        if (mid.isBlank()) return null
        val singers = item.array("singer") ?: item.array("singers").orEmpty()
        val artist = singers
            .mapNotNull { it.firstString("name", "title").takeIf(String::isNotBlank) }
            .joinToString(", ")
            .ifBlank { "未知艺术家" }
        val album = item.obj("album")
        val albumMid = album?.firstString("mid", "albumMid").orEmpty()
            .ifBlank { item.firstString("albummid", "albumMid") }
        val albumName = album?.firstString("name", "title").orEmpty()
            .ifBlank { item.firstString("albumname", "albumName") }
        val mediaMid = item.obj("file")?.firstString("media_mid").orEmpty()
        return MusicInfo(
            source = OnlineSource.QQ,
            id = mid,
            title = item.firstString("name", "title", "songname").ifBlank { "未知歌曲" },
            artist = artist,
            album = albumName,
            durationSeconds = item.firstLong("interval", "duration") ?: 0L,
            coverUrl = albumMid.takeIf(String::isNotBlank)?.let { "$QQ_COVER$it.jpg" },
            extras = buildMap {
                put("mid", mid)
                if (mediaMid.isNotBlank()) put("media_mid", mediaMid)
            }
        )
    }

    private fun String.toHttps(): String =
        if (startsWith("http://", ignoreCase = true)) "https://${substringAfter("://")}" else this

    private fun JsonObject.string(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it != "null" }.orEmpty()

    private fun JsonObject.int(key: String): Int? = string(key).toIntOrNull()

    private fun JsonObject.boolean(key: String): Boolean? = string(key).toBooleanStrictOrNull()

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

    private fun JsonObject.array(key: String): List<JsonObject>? =
        (this[key] as? JsonArray)?.mapNotNull { it as? JsonObject }

    private fun JsonObject.firstString(vararg keys: String): String =
        keys.asSequence().map { string(it) }.firstOrNull(String::isNotBlank).orEmpty()

    private fun JsonObject.firstLong(vararg keys: String): Long? =
        keys.asSequence().mapNotNull { string(it).toLongOrNull() }.firstOrNull()

    /** 歌单简介里的换行是 `<br>`，直接塞进 Text 会连成一行。 */
    private val TAG_BREAK = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)

    private const val QQ_COVER = "https://y.gtimg.cn/music/photo_new/T002R300x300M000"
}
