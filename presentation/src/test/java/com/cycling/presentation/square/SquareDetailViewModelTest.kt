package com.cycling.presentation.square

import com.cycling.domain.model.ImportedPlaylist
import com.cycling.domain.model.PlayerState
import com.cycling.domain.online.model.MusicInfo
import com.cycling.domain.online.model.OnlineSource
import com.cycling.domain.online.model.QQMusicChart
import com.cycling.domain.online.model.SquareCategory
import com.cycling.domain.online.model.SquarePage
import com.cycling.domain.online.model.SquarePlaylist
import com.cycling.domain.repository.PlaylistRepository
import com.cycling.domain.repository.PlaylistSquareRepository
import com.cycling.domain.repository.PlayerRepository
import com.cycling.domain.repository.SongRepository
import com.cycling.domain.usecase.ImportOnlinePlaylistOutcome
import com.cycling.domain.usecase.ImportOnlinePlaylistUseCase
import com.cycling.presentation.navigation.Screen
import com.cycling.presentation.navigation.SquareDetailKind
import com.cycling.presentation.util.TestDispatcherRule
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * 广场详情的单测：曲目怎么变成可播放项、失败与空态怎么表现、导入怎么触发。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SquareDetailViewModelTest {

    @get:Rule
    val dispatcherRule = TestDispatcherRule()

    @Test
    fun `歌单曲目映射成只带指针的在线 Song`() = runTest {
        val repository = FakeSquareRepository(
            playlist = ImportedPlaylist(
                source = OnlineSource.QQ,
                name = "广场歌单",
                tracks = listOf(track("mid-1", "第一首"), track("mid-2", "第二首"))
            )
        )
        val viewModel = createViewModel(repository)

        advanceUntilIdle()

        val songs = viewModel.uiState.value.songs
        assertEquals(2, songs.size)
        // 只带指针：地址要等播放时才取，入库 / 入队都不预取。
        assertTrue(songs.all { it.isOnline })
        assertTrue(songs.all { it.path.isEmpty() })
        assertEquals("mid-1", songs.first().onlineSongId)
        assertEquals("tx", songs.first().onlineSourceKey)
        assertEquals("广场歌单", viewModel.uiState.value.title)
    }

    @Test
    fun `详情加载失败时给出错误状态`() = runTest {
        val repository = FakeSquareRepository(fail = true)
        val viewModel = createViewModel(repository)

        advanceUntilIdle()

        assertNotNull(viewModel.screenState.value.errorMessage)
        assertTrue(viewModel.uiState.value.songs.isEmpty())
    }

    @Test
    fun `空歌单展示为空而不是错误`() = runTest {
        val repository = FakeSquareRepository(
            playlist = ImportedPlaylist(source = OnlineSource.QQ, name = "空歌单", tracks = emptyList())
        )
        val viewModel = createViewModel(repository)

        advanceUntilIdle()

        assertNull(viewModel.screenState.value.errorMessage)
        assertTrue(viewModel.uiState.value.songs.isEmpty())
    }

    @Test
    fun `导入把抓到的歌单交给导入用例`() = runTest {
        val playlist = ImportedPlaylist(
            source = OnlineSource.QQ,
            name = "广场歌单",
            tracks = listOf(track("mid-1", "第一首"))
        )
        val repository = FakeSquareRepository(playlist = playlist)
        val importUseCase = mockk<ImportOnlinePlaylistUseCase>()
        coEvery { importUseCase.importFetched(any(), any()) } returns
            ImportOnlinePlaylistOutcome.Imported(
                playlistId = 7L,
                playlistName = "广场歌单",
                imported = 1,
                localMatched = 0
            )
        val viewModel = createViewModel(repository, importUseCase)

        advanceUntilIdle()
        viewModel.handleIntent(SquareDetailIntent.ImportToLibrary)
        advanceUntilIdle()

        coVerify(exactly = 1) { importUseCase.importFetched(playlist, any()) }
        assertTrue(!viewModel.screenState.value.isImporting)
    }

    private fun createViewModel(
        repository: PlaylistSquareRepository,
        importUseCase: ImportOnlinePlaylistUseCase = mockk(relaxed = true)
    ): SquareDetailViewModel {
        val playerRepository = mockk<PlayerRepository>()
        every { playerRepository.playerState } returns flowOf(PlayerState())
        return SquareDetailViewModel(
            squareRepository = repository,
            importOnlinePlaylistUseCase = importUseCase,
            playlistRepository = mockk<PlaylistRepository>(relaxed = true),
            songRepository = mockk<SongRepository>(relaxed = true),
            playerRepository = playerRepository,
            route = Screen.SquareDetail(
                kind = SquareDetailKind.PLAYLIST,
                id = "123",
                title = "广场歌单",
                creator = "策展人"
            )
        )
    }

    private fun track(mid: String, title: String) = MusicInfo(
        source = OnlineSource.QQ,
        id = mid,
        title = title,
        artist = "歌手",
        album = "专辑",
        durationSeconds = 180L,
        extras = mapOf("mid" to mid)
    )

    private class FakeSquareRepository(
        private val playlist: ImportedPlaylist? = null,
        private val fail: Boolean = false
    ) : PlaylistSquareRepository {

        override suspend fun categories(): List<SquareCategory> = emptyList()

        override suspend fun playlists(
            category: SquareCategory,
            page: Int,
            forceRefresh: Boolean
        ): SquarePage<SquarePlaylist> = SquarePage(items = emptyList())

        override suspend fun charts(forceRefresh: Boolean): SquarePage<QQMusicChart> =
            SquarePage(items = emptyList())

        override suspend fun chartTracks(
            chartId: String,
            page: Int,
            forceRefresh: Boolean
        ): SquarePage<MusicInfo> = SquarePage(items = emptyList())

        override suspend fun playlist(playlistId: String): ImportedPlaylist? {
            if (fail) throw IllegalStateException("读不到")
            return playlist
        }
    }
}
