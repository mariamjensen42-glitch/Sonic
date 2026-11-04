package com.cycling.presentation.square

import androidx.annotation.StringRes
import com.cycling.domain.online.model.QQMusicChart
import com.cycling.domain.online.model.SquareCategory
import com.cycling.domain.online.model.SquarePlaylist
import com.cycling.presentation.navigation.Screen
import com.cycling.presentation.navigation.SquareDetailKind

/** 网格里的一张卡。歌单与榜单的展示信息不同，渲染时按类型分派。 */
sealed interface SquareCard {

    val id: String
    val title: String
    val coverUrl: String?
    val trackCount: Int
    val playCount: Long

    data class Playlist(val value: SquarePlaylist) : SquareCard {
        override val id: String get() = value.id
        override val title: String get() = value.title
        override val coverUrl: String? get() = value.coverUrl
        override val trackCount: Int get() = value.trackCount
        override val playCount: Long get() = value.playCount
        val creator: String get() = value.creatorName.orEmpty()
    }

    data class Chart(val value: QQMusicChart) : SquareCard {
        override val id: String get() = value.id
        override val title: String get() = value.title
        override val coverUrl: String? get() = value.coverUrl
        override val trackCount: Int get() = value.trackCount
        override val playCount: Long get() = value.listenCount
        val updateTip: String get() = value.updateTip.orEmpty()
        val updateFrequency get() = value.updateFrequency
    }
}

/**
 * 一个分类自己的状态。
 *
 * 两个分类各持一份：切换分类时互不覆盖，也不该因为另一个分类拉取失败而清空
 * （「榜单挂了不影响推荐歌单」）。
 */
data class SquareTabState(
    val cards: List<SquareCard> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    /** 只在「没有任何内容可展示」时才有值：有内容时刷新失败不打断展示。 */
    @StringRes val errorMessage: Int? = null,
    /** 是否成功加载过。切换分类时据此决定要不要重新取数。 */
    val hasLoaded: Boolean = false
) {
    val isEmpty: Boolean get() = hasLoaded && cards.isEmpty() && errorMessage == null
}

data class SquareUiState(
    val categories: List<SquareCategory> = emptyList(),
    val selectedId: String = "",
    val tabs: Map<String, SquareTabState> = emptyMap()
) {
    val selectedCategory: SquareCategory? get() = categories.firstOrNull { it.id == selectedId }

    val selectedTab: SquareTabState get() = tabs[selectedId] ?: SquareTabState()
}

sealed interface SquareIntent {
    data class SelectCategory(val id: String) : SquareIntent

    /** 下拉刷新：强制走网络。 */
    data object Refresh : SquareIntent

    /** 失败态里的「重试」。 */
    data object Retry : SquareIntent

    data class OpenCard(val card: SquareCard) : SquareIntent
}

sealed interface SquareEffect {
    data class NavigateToDetail(val destination: Screen.SquareDetail) : SquareEffect

    /** 有内容时的刷新失败只提示，不清屏。 */
    data class ShowToast(@StringRes val message: Int) : SquareEffect
}

/** 卡片 → 详情路由。展示信息一并带过去，头部首帧不必等接口。 */
internal fun SquareCard.toDestination(): Screen.SquareDetail = when (this) {
    is SquareCard.Playlist -> Screen.SquareDetail(
        kind = SquareDetailKind.PLAYLIST,
        id = value.id,
        title = value.title,
        creator = value.creatorName.orEmpty(),
        coverUrl = value.coverUrl,
        trackCount = value.trackCount
    )

    is SquareCard.Chart -> Screen.SquareDetail(
        kind = SquareDetailKind.CHART,
        id = value.id,
        title = value.title,
        // 榜单没有策展人；副标题留给「每日更新」这类频率说明，由详情页自己排版。
        creator = "",
        coverUrl = value.coverUrl,
        trackCount = value.trackCount,
        updateTip = value.updateTip.orEmpty()
    )
}
