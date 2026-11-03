package com.cycling.domain.online.model

/**
 * 广场分类。
 *
 * 当前只产出「推荐歌单」与「榜单」两项（ADR-0001），但类型留成可与 [kind] 解耦的列表，
 * 以后加标签 / 流派浏览只需要多返回几项，调用方形状不变。
 */
data class SquareCategory(
    val id: String,
    val title: String,
    val kind: SquareCategoryKind,
    /** 该分类现在是否可用。占位分类返回 false，界面置灰而不是整块消失。 */
    val enabled: Boolean = true
)

/** 分类的数据来源形状：网格里放歌单还是放榜单。 */
enum class SquareCategoryKind { RECOMMEND, CHARTS }

/**
 * 一页广场数据。
 *
 * [fromCache] / [stale] 是缓存状态而不是内容：界面据此决定「先渲染再静默刷新」
 * 还是「直接等网络」。两者都为 false 表示这份数据刚从网络回来。
 */
data class SquarePage<T>(
    val items: List<T>,
    /** 还有下一页。推荐流有翻页上限（服务端 FromLimit），榜单固定一次给全。 */
    val hasMore: Boolean = false,
    /** 服务端声明的总量；不可知时为 0。 */
    val total: Int = 0,
    val fromCache: Boolean = false,
    val stale: Boolean = false
)

/** 推荐网格里的一张歌单卡。 */
data class SquarePlaylist(
    /** 歌单 id，同时也是公开详情接口的 `disstid`。 */
    val id: String,
    val title: String,
    val coverUrl: String? = null,
    val playCount: Long = 0L,
    val trackCount: Int = 0,
    val creatorName: String? = null,
    val description: String? = null
)

/** 榜单的更新频率。服务端用 `updateType` 表达：1 = 每天，0 = 每周。 */
enum class ChartUpdateFrequency { DAILY, WEEKLY, UNKNOWN }

/** 榜单卡。 */
data class QQMusicChart(
    /** 榜单 id（`topId`），取曲目时原样回传。 */
    val id: String,
    val title: String,
    val coverUrl: String? = null,
    val trackCount: Int = 0,
    val listenCount: Long = 0L,
    val updateFrequency: ChartUpdateFrequency = ChartUpdateFrequency.UNKNOWN,
    /** 服务端给的原文提示（如「每日更新」），取不到频率时兜底展示。 */
    val updateTip: String? = null,
    val intro: String? = null
)
