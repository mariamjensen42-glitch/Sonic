package com.cycling.data.repository

import com.cycling.data.api.qqmusic.QQMusicSquareApi
import com.cycling.data.api.qqmusic.QQMusicSquareParsing
import com.cycling.data.cache.PlaylistSquareCache
import com.cycling.domain.model.ImportedPlaylist
import com.cycling.domain.online.model.MusicInfo
import com.cycling.domain.online.model.QQMusicChart
import com.cycling.domain.online.model.SquareCategory
import com.cycling.domain.online.model.SquareCategoryKind
import com.cycling.domain.online.model.SquarePage
import com.cycling.domain.online.model.SquarePlaylist
import com.cycling.domain.repository.PlaylistSquareRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 歌单广场的数据实现。
 *
 * 缓存规则集中在这里（解析层与缓存层都不知道对方）：
 * 1. 不强制刷新时先读文件缓存，未过期直接返回；过期也返回，但打上 `stale`；
 * 2. 没有可用缓存（或强制刷新）才走网络；
 * 3. 网络失败**抛出去**——界面要能区分「空」和「加载失败」；
 * 4. 歌单曲目不缓存（ADR-0002）：真要在乎就导入成本地歌单。
 */
@Singleton
class PlaylistSquareRepositoryImpl @Inject constructor(
    private val api: QQMusicSquareApi,
    private val cache: PlaylistSquareCache
) : PlaylistSquareRepository {

    override suspend fun categories(): List<SquareCategory> = CATEGORIES

    override suspend fun playlists(
        category: SquareCategory,
        page: Int,
        forceRefresh: Boolean
    ): SquarePage<SquarePlaylist> = withContext(Dispatchers.IO) {
        require(category.kind == SquareCategoryKind.RECOMMEND) {
            "分类 ${category.id} 不是推荐歌单，不能用 playlists() 取数"
        }
        val safePage = page.coerceAtLeast(1)
        val key = "recommend_p$safePage"

        if (!forceRefresh) {
            cache.read(key)?.let { entry ->
                val parsed = QQMusicSquareParsing.parseRecommendFeed(entry.payload)
                if (parsed.items.isNotEmpty()) {
                    return@withContext parsed.copy(fromCache = true, stale = !entry.fresh)
                }
            }
        }

        val data = api.recommendFeed(from = (safePage - 1) * PAGE_SIZE, size = PAGE_SIZE)
        val parsed = QQMusicSquareParsing.parseRecommendFeed(data)
        if (parsed.items.isNotEmpty()) cache.write(key, data)
        parsed
    }

    override suspend fun charts(forceRefresh: Boolean): SquarePage<QQMusicChart> =
        withContext(Dispatchers.IO) {
            val key = "charts"
        if (!forceRefresh) {
            cache.read(key)?.let { entry ->
                val items = QQMusicSquareParsing.parseCharts(entry.payload)
                if (items.isNotEmpty()) {
                    return@withContext SquarePage(
                        items = items,
                        total = items.size,
                        fromCache = true,
                        stale = !entry.fresh
                    )
                }
            }
        }

            val data = api.topLists()
            val items = QQMusicSquareParsing.parseCharts(data)
            if (items.isNotEmpty()) cache.write(key, data)
            SquarePage(items = items, total = items.size)
        }

    override suspend fun chartTracks(
        chartId: String,
        page: Int,
        forceRefresh: Boolean
    ): SquarePage<MusicInfo> = withContext(Dispatchers.IO) {
        val safePage = page.coerceAtLeast(1)
        val offset = (safePage - 1) * PAGE_SIZE
        val key = "chart_${chartId}_p$safePage"

        if (!forceRefresh) {
            cache.read(key)?.let { entry ->
                val parsed = QQMusicSquareParsing.parseChartTracks(entry.payload, offset)
                if (parsed.items.isNotEmpty()) {
                    return@withContext parsed.copy(fromCache = true, stale = !entry.fresh)
                }
            }
        }

        val data = api.topListDetail(topId = chartId, offset = offset, num = PAGE_SIZE)
        val parsed = QQMusicSquareParsing.parseChartTracks(data, offset)
        if (parsed.items.isNotEmpty()) cache.write(key, data)
        parsed
    }

    override suspend fun playlist(playlistId: String): ImportedPlaylist? =
        withContext(Dispatchers.IO) { api.playlist(playlistId) }

    private companion object {
        const val PAGE_SIZE = 30

        /** 当前只这两格（ADR-0001）。列表形状留出扩展余地，加分类不用改调用方。 */
        val CATEGORIES = listOf(
            SquareCategory(id = "recommend", title = "推荐歌单", kind = SquareCategoryKind.RECOMMEND),
            SquareCategory(id = "charts", title = "榜单", kind = SquareCategoryKind.CHARTS)
        )
    }
}
