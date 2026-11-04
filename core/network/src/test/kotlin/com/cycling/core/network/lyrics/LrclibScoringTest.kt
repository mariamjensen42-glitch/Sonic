package com.cycling.core.network.lyrics

import com.cycling.core.network.lyrics.dto.LrclibTrackDto
import com.cycling.core.model.LyricsQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 打分器的行为约定。
 *
 * 这些用例全部来自「只做硬门槛时真实出错」的场景：同一首歌的多个发行版、同名不同歌手、
 * 现场版与录音室版。断言的是**接受与拒绝**，不是具体分数 —— 权重将来可以调，
 * 「别人的歌词不能被当成答案」不能变。
 */
class LrclibScoringTest {

    private val query = LyricsQuery(
        title = "Song",
        artist = "Artist",
        album = "Album",
        durationMs = 180_000
    )

    private fun track(
        durationSeconds: Double? = 180.0,
        title: String = "Song",
        artist: String = "Artist",
        album: String = "Album",
        synced: String? = "[00:01.00]la",
        plain: String? = null,
        instrumental: Boolean = false,
        id: Long? = null
    ) = LrclibTrackDto(
        id = id,
        trackName = title,
        artistName = artist,
        albumName = album,
        duration = durationSeconds,
        instrumental = instrumental,
        plainLyrics = plain,
        syncedLyrics = synced
    )

    private fun rank(
        candidates: List<LrclibTrackDto>,
        forQuery: LyricsQuery = query,
        fromExactLookup: Boolean = false
    ) = rankLrclibCandidates(candidates, forQuery, fromExactLookup)

    @Test
    fun `picks the candidate closest in length`() {
        val close = track(durationSeconds = 181.0)
        val far = track(durationSeconds = 240.0)

        val ranked = rank(listOf(far, close))

        assertEquals(listOf(close), ranked.map { it.track })
    }

    @Test
    fun `rejects every candidate outside the length tolerance`() {
        assertTrue(rank(listOf(track(durationSeconds = 240.0), track(durationSeconds = 300.0))).isEmpty())
    }

    @Test
    fun `rejects a same-title candidate by a different artist`() {
        val other = track(artist = "Completely Different Band")

        assertTrue(rank(listOf(other)).isEmpty())
    }

    @Test
    fun `accepts a live version whose title differs only by the bracket`() {
        val live = track(title = "Song (Live)", album = "Song (Live)")

        val scored = rank(listOf(live)).single()

        // 曲名、时长、歌手全对，只有专辑这一项对不上：仍然是一份可信的歌词。
        assertTrue(scored.score >= 85.0)
        assertTrue(scored.synced)
    }

    @Test
    fun `keeps an exact lookup alive when the length disagrees`() {
        // /get 只有四字段全等才会返回这一行，此时 20 秒的时长差是母带差异，不是另一首歌。
        val scored = rank(
            listOf(track(durationSeconds = 200.0)),
            fromExactLookup = true
        ).single()

        assertEquals(65.0, scored.score, 0.001)
    }

    @Test
    fun `drops the candidate when the title and the artist both miss`() {
        val unrelated = track(
            title = "Xyzzy Plugh",
            artist = "Frobnicator",
            album = "Nonexistent Record"
        )

        assertNull(scoreLrclibCandidate(query, unrelated, fromExactLookup = false))
    }

    @Test
    fun `a missing local duration does not disqualify a candidate`() {
        val undated = query.copy(durationMs = 0)

        val scored = rank(listOf(track(durationSeconds = 500.0)), forQuery = undated).single()

        assertEquals(Long.MAX_VALUE, scored.durationDiffMs)
    }

    @Test
    fun `dedupes rows that describe the same recording`() {
        val first = track(id = 1, album = "Album")
        val second = track(id = 1, album = "Album Deluxe")

        assertEquals(1, dedupeLrclibCandidates(listOf(first, second)).size)
        assertEquals(2, dedupeLrclibCandidates(listOf(first, track(id = 2, album = "Album"))).size)
    }

    @Test
    fun `instrumental candidates lose to vocal ones`() {
        val instrumental = track(instrumental = true, synced = null, plain = "♪")
        val vocal = track()

        val ranked = rank(listOf(instrumental, vocal))

        assertEquals(vocal, ranked.first().track)
    }
}
