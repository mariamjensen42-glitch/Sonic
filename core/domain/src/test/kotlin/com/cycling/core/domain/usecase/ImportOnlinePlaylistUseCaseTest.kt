package com.cycling.core.domain.usecase

import com.cycling.core.model.ImportedPlaylist
import com.cycling.core.model.Playlist
import com.cycling.core.model.Song
import com.cycling.core.domain.online.OnlinePlaylistRepository
import com.cycling.core.model.online.MusicInfo
import com.cycling.core.model.online.OnlineSource
import com.cycling.core.domain.repository.PlaylistRepository
import com.cycling.core.domain.repository.SongRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 在线歌单导入的落库规则。
 *
 * 覆盖三条：本地已有的同一首优先指向本地文件、同名歌单追加序号而不是覆盖、
 * 中途失败不留半张空歌单。
 */
class ImportOnlinePlaylistUseCaseTest {

    private val onlinePlaylistRepository = mockk<OnlinePlaylistRepository>(relaxed = true)
    private val songRepository = mockk<SongRepository>(relaxed = true)
    private val playlistRepository = mockk<PlaylistRepository>(relaxed = true)

    private val useCase = ImportOnlinePlaylistUseCase(
        onlinePlaylistRepository = onlinePlaylistRepository,
        songRepository = songRepository,
        playlistRepository = playlistRepository
    )

    @Test
    fun `本地已有的同一首指向本地文件 不写在线指针`() = runTest {
        val local = localSong(id = 100L, title = "夜曲", artist = "周杰伦", duration = 180_000L)
        every { songRepository.getAllSongs() } returns flowOf(listOf(local))
        every { playlistRepository.getAllPlaylists() } returns flowOf(emptyList())
        coEvery { playlistRepository.createPlaylist(any(), any()) } returns 42L
        coEvery { playlistRepository.addSongsToPlaylist(any(), any()) } answers {
            secondArg<List<Long>>().size
        }

        val outcome = useCase.importFetched(playlistWith(track("mid-1", "夜曲", "周杰伦", 180L)))

        assertTrue(outcome is ImportOnlinePlaylistOutcome.Imported)
        val imported = outcome as ImportOnlinePlaylistOutcome.Imported
        assertEquals(1, imported.localMatched)
        // 本地命中的那首不该再写一条在线指针。
        coVerify(exactly = 0) { songRepository.upsertOnlineSong(any()) }
        val ids = slot<List<Long>>()
        coVerify { playlistRepository.addSongsToPlaylist(42L, capture(ids)) }
        assertEquals(listOf(100L), ids.captured)
    }

    @Test
    fun `同名歌单追加序号 不覆盖原来那张`() = runTest {
        every { songRepository.getAllSongs() } returns flowOf(emptyList())
        every { playlistRepository.getAllPlaylists() } returns flowOf(
            listOf(Playlist(id = 1L, name = "广场歌单", dateAdded = 0L, dateModified = 0L, numberOfSongs = 3))
        )
        val name = slot<String>()
        coEvery { playlistRepository.createPlaylist(capture(name), any()) } returns 43L
        coEvery { playlistRepository.addSongsToPlaylist(any(), any()) } returns 1

        useCase.importFetched(playlistWith(track("mid-1", "夜曲", "周杰伦", 180L)))

        assertEquals("广场歌单（2）", name.captured)
    }

    @Test
    fun `落库中途失败时删掉刚建的歌单`() = runTest {
        every { songRepository.getAllSongs() } returns flowOf(emptyList())
        every { playlistRepository.getAllPlaylists() } returns flowOf(emptyList())
        coEvery { playlistRepository.createPlaylist(any(), any()) } returns 44L
        coEvery { playlistRepository.addSongsToPlaylist(any(), any()) } throws IllegalStateException("写库炸了")

        val outcome = useCase.importFetched(playlistWith(track("mid-1", "夜曲", "周杰伦", 180L)))

        assertTrue(outcome is ImportOnlinePlaylistOutcome.Failed)
        // 半张空歌单比导入失败更糟：建了就要负责删掉。
        coVerify(exactly = 1) { playlistRepository.deletePlaylist(44L) }
    }

    private fun playlistWith(vararg tracks: MusicInfo) = ImportedPlaylist(
        source = OnlineSource.QQ,
        name = "广场歌单",
        tracks = tracks.toList()
    )

    private fun track(mid: String, title: String, artist: String, seconds: Long) = MusicInfo(
        source = OnlineSource.QQ,
        id = mid,
        title = title,
        artist = artist,
        album = "专辑",
        durationSeconds = seconds,
        extras = mapOf("mid" to mid)
    )

    private fun localSong(id: Long, title: String, artist: String, duration: Long) = Song(
        id = id,
        title = title,
        artist = artist,
        album = "专辑",
        duration = duration,
        path = "/music/$id.mp3",
        albumId = 1L,
        artistId = 1L,
        dateAdded = 0L,
        dateModified = 0L,
        size = 1024L,
        mimeType = "audio/mpeg"
    )
}
