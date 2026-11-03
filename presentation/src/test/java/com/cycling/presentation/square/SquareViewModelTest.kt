package com.cycling.presentation.square

import com.cycling.domain.model.ImportedPlaylist
import com.cycling.domain.online.model.MusicInfo
import com.cycling.domain.online.model.QQMusicChart
import com.cycling.domain.online.model.SquareCategory
import com.cycling.domain.online.model.SquareCategoryKind
import com.cycling.domain.online.model.SquarePage
import com.cycling.domain.online.model.SquarePlaylist
import com.cycling.domain.repository.PlaylistSquareRepository
import com.cycling.presentation.R
import com.cycling.presentation.util.TestDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * 广场 ViewModel 的单测。
 *
 * 只断言外部可观察的状态：加载中 / 有内容 / 空 / 失败，以及两个分类之间互不干扰。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SquareViewModelTest {

    @get:Rule
    val dispatcherRule = TestDispatcherRule()

    @Test
    fun `加载成功后展示推荐歌单`() = runTest {
        val repository = FakeSquareRepository(
            playlists = listOf(
                SquarePlaylist(id = "1", title = "热歌", playCount = 12_000L, trackCount = 30)
            )
        )
        val viewModel = SquareViewModel(repository)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(SquareCategoryKind.RECOMMEND, state.selectedCategory?.kind)
        assertEquals(1, state.selectedTab.cards.size)
        assertEquals("热歌", state.selectedTab.cards.first().title)
        assertTrue(state.selectedTab.hasLoaded)
        assertNull(state.selectedTab.errorMessage)
    }

    @Test
    fun `加载失败时给出错误文案`() = runTest {
        val repository = FakeSquareRepository(failRecommend = true)
        val viewModel = SquareViewModel(repository)
        advanceUntilIdle()

        assertEquals(R.string.square_load_failed, viewModel.uiState.value.selectedTab.errorMessage)
        assertTrue(viewModel.uiState.value.selectedTab.cards.isEmpty())
    }

    @Test
    fun `结果为空时是可展示的空态而不是错误`() = runTest {
        val repository = FakeSquareRepository(playlists = emptyList())
        val viewModel = SquareViewModel(repository)
        advanceUntilIdle()

        val tab = viewModel.uiState.value.selectedTab
        assertNull(tab.errorMessage)
        assertTrue(tab.isEmpty)
    }

    @Test
    fun `切到榜单分类时推荐歌单的状态不受影响`() = runTest {
        val repository = FakeSquareRepository(
            playlists = listOf(SquarePlaylist(id = "1", title = "热歌")),
            charts = listOf(QQMusicChart(id = "26", title = "热歌榜", trackCount = 300))
        )
        val viewModel = SquareViewModel(repository)
        advanceUntilIdle()

        viewModel.handleIntent(SquareIntent.SelectCategory("charts"))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("charts", state.selectedId)
        assertEquals("热歌榜", state.selectedTab.cards.first().title)
        // 另一个分类的缓存与状态原样留着，切回去不用重新取数。
        assertEquals("热歌", state.tabs["recommend"]?.cards?.first()?.title)
        assertEquals(1, repository.playlistCalls)
    }

    @Test
    fun `过期缓存会触发一次静默刷新`() = runTest {
        val repository = FakeSquareRepository(
            playlists = listOf(SquarePlaylist(id = "1", title = "热歌")),
            stale = true
        )
        val viewModel = SquareViewModel(repository)
        advanceUntilIdle()

        // 第一次读缓存（stale），紧接着强制刷新一次；再之后不再自动刷。
        assertEquals(2, repository.playlistCalls)
        assertEquals(1, repository.forceRefreshCalls)
    }

    private class FakeSquareRepository(
        private val playlists: List<SquarePlaylist> = emptyList(),
        private val charts: List<QQMusicChart> = emptyList(),
        private val stale: Boolean = false,
        private val failRecommend: Boolean = false
    ) : PlaylistSquareRepository {

        var playlistCalls = 0
        var forceRefreshCalls = 0

        override suspend fun categories(): List<SquareCategory> = listOf(
            SquareCategory(id = "recommend", title = "推荐歌单", kind = SquareCategoryKind.RECOMMEND),
            SquareCategory(id = "charts", title = "榜单", kind = SquareCategoryKind.CHARTS)
        )

        override suspend fun playlists(
            category: SquareCategory,
            page: Int,
            forceRefresh: Boolean
        ): SquarePage<SquarePlaylist> {
            playlistCalls++
            if (forceRefresh) forceRefreshCalls++
            if (failRecommend) throw IllegalStateException("网络炸了")
            return SquarePage(items = playlists, hasMore = false, stale = stale)
        }

        override suspend fun charts(forceRefresh: Boolean): SquarePage<QQMusicChart> =
            SquarePage(items = charts, total = charts.size)

        override suspend fun chartTracks(
            chartId: String,
            page: Int,
            forceRefresh: Boolean
        ): SquarePage<MusicInfo> = SquarePage(items = emptyList())

        override suspend fun playlist(playlistId: String): ImportedPlaylist? = null
    }
}
