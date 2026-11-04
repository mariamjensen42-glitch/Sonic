package com.cycling.core.network.lyrics

import com.cycling.core.network.lyrics.dto.LrclibTrackDto
import com.cycling.core.domain.lyrics.provider.OnlineLyrics
import com.cycling.core.domain.lyrics.provider.OnlineLyricsProvider
import com.cycling.core.model.LyricsProvider
import com.cycling.core.model.LyricsQuery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [LRCLIB](https://lrclib.net) — a free, documented, community-run lyrics database.
 *
 * Preferred for Western catalogues. Two calls, exact first:
 *
 * 1. `/api/get` matches on all four fields at once and answers 404 when it has no exact hit —
 *    one indexed row, no client-side filtering needed;
 * 2. `/api/search?q=` is the fallback, and it is a **full-text** query: it returns covers,
 *    instrumentals, live versions and same-title different songs alike. Choosing among them is
 *    what [rankLrclibCandidates] is for (weights and threshold ported from Vynody, see
 *    `LrclibScoring.kt`), and the reason a candidate below [LRCLIB_ACCEPT_THRESHOLD] is dropped
 *    instead of being served as "the lyrics".
 *
 * 检索参数值得单独说明：`q` 里放 `"曲名 歌手"` 是因为 LRCLIB 的全文索引按这个顺序建；同时再单独
 * 传一份 `track_name` / `artist_name` 让服务端先缩小范围。两个值都取
 * [LyricsQuery.searchTitle] / [LyricsQuery.searchArtist] 的去噪写法 —— `(Live)`、
 * `- Remastered 2011`、`feat. X` 在 LRCLIB 的曲名索引里并不存在，带上只会把本来能命中的结果筛掉。
 */
@Singleton
class LrclibLyricsProvider @Inject constructor(
    sharedClient: OkHttpClient
) : OnlineLyricsProvider {

    override val provider: LyricsProvider = LyricsProvider.LRCLIB

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Derived from the shared client so the connection pool and disk cache are reused; the timeout
     * is shortened because lyrics are fetched while a track is already playing and a slow answer is
     * worse than none.
     */
    private val client = sharedClient.newBuilder()
        .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()

    /**
     * Best-first. LRCLIB publishes one row per recording, but the same recording shows up on several
     * releases, so more than one row is normal — the lyrics screen lists them as versions.
     */
    override suspend fun fetchCandidates(query: LyricsQuery): List<OnlineLyrics> {
        // 缺歌手标签时仍走 /search 的曲名检索：本地标签不全是常态，能不能认由匹配器决定，
        // 不是这里一刀切掉。
        if (query.title.isBlank()) return emptyList()

        return withContext(Dispatchers.IO) {
            val exact = exactMatch(query)
            if (exact.isNotEmpty()) {
                Timber.d("LrclibLyricsProvider: /get hit for ${query.cacheKey} (${exact.size} version(s))")
                return@withContext exact
            }
            search(query).also { found ->
                Timber.d("LrclibLyricsProvider: /search returned ${found.size} version(s) for ${query.cacheKey}")
            }
        }
    }

    /** One indexed lookup, but only when every field LRCLIB matches on is actually known. */
    private suspend fun exactMatch(query: LyricsQuery): List<OnlineLyrics> {
        if (query.album.isBlank() || query.artist.isBlank() || query.durationMs <= 0) return emptyList()

        val url = baseUrl("get")
            .addQueryParameter("track_name", query.title)
            .addQueryParameter("artist_name", query.artist)
            .addQueryParameter("album_name", query.album)
            .addQueryParameter("duration", (query.durationMs / 1000).toString())
            .build()

        val body = get(url) ?: return emptyList()
        val track = runCatching { json.decodeFromString<LrclibTrackDto>(body) }
            .onFailure { Timber.w(it, "LrclibLyricsProvider: unreadable /get response") }
            .getOrNull()
            ?: return emptyList()

        // /get 的命中同样要打分：四个字段相等不等于同一版录音（同名专辑里的同名单曲）。
        return rankLrclibCandidates(listOf(track), query, fromExactLookup = true).toOnlineLyrics()
    }

    /**
     * The free-text fallback; returns many near-misses, so [rankLrclibCandidates] does the real
     * work.
     */
    private suspend fun search(query: LyricsQuery): List<OnlineLyrics> {
        val keywords = searchText(query)
        if (keywords.isBlank()) return emptyList()

        val url = baseUrl("search")
            .addQueryParameter("q", keywords)
            .apply { if (query.searchTitle.isNotBlank()) addQueryParameter("track_name", query.searchTitle) }
            .apply { if (query.searchArtist.isNotBlank()) addQueryParameter("artist_name", query.searchArtist) }
            .build()

        val body = get(url) ?: return emptyList()
        val tracks = runCatching { json.decodeFromString<List<LrclibTrackDto>>(body) }
            .onFailure { Timber.w(it, "LrclibLyricsProvider: unreadable /search response") }
            .getOrNull()
            ?: return emptyList()

        return rankLrclibCandidates(dedupeLrclibCandidates(tracks), query, fromExactLookup = false)
            .toOnlineLyrics()
    }

    /**
     * `"曲名 歌手"`，缺歌手时退到专辑，两者都没有就只用曲名 —— 与 Vynody 的 `_buildSearchText`
     * 一致：检索词里塞专辑名通常反而降低召回，它只在没有歌手时当第二信号用。
     */
    private fun searchText(query: LyricsQuery): String {
        val title = query.searchTitle.trim()
        if (title.isEmpty()) return ""
        val artist = query.searchArtist.trim()
        if (artist.isNotEmpty()) return "$title $artist"
        val album = query.album.trim()
        if (album.isNotEmpty()) return "$title $album"
        return title
    }

    /**
     * 打分后的候选 → 播放器要的东西。
     *
     * 只要有一行**逐行同步**的就只交同步版本：纯文本在播放页没有时间轴可跟，混进版本选择器只会
     * 让用户挑到一个"看着有词、其实不动"的版本。整批都没有同步行时才退回一条纯文本 —— 有词可看
     * 仍好过空白。
     */
    private fun List<ScoredLrclibTrack>.toOnlineLyrics(): List<OnlineLyrics> {
        val synced = filter { it.synced }.take(LRCLIB_MAX_VERSIONS)
        if (synced.isNotEmpty()) {
            return synced.map { scored ->
                OnlineLyrics(
                    rawContent = scored.track.syncedLyrics.orEmpty().trim(),
                    label = versionLabel(scored)
                )
            }
        }
        val plain = firstOrNull()?.track?.plainLyrics?.trim().orEmpty()
        if (plain.isEmpty()) return emptyList()
        return listOf(OnlineLyrics(rawContent = plain, label = versionLabel(first())))
    }

    /** 版本选择器上的副标题：`专辑 · 03:45`，缺专辑就只留时长。 */
    private fun versionLabel(scored: ScoredLrclibTrack): String? {
        val album = scored.track.albumName.trim()
        val duration = scored.track.durationMs?.let { ms ->
            val totalSeconds = ms / 1000
            "%02d:%02d".format(totalSeconds / 60, totalSeconds % 60)
        }
        return listOfNotNull(album.takeIf { it.isNotEmpty() }, duration)
            .joinToString(" · ")
            .takeIf { it.isNotEmpty() }
    }

    private fun baseUrl(endpoint: String): HttpUrl.Builder =
        "$BASE_URL/api/$endpoint".toHttpUrl().newBuilder()

    /**
     * GET with a bounded retry for transient failures (429 / 5xx / transport).
     *
     * @return the response body, or `null` for 404 — which for both endpoints means "no such track"
     *   rather than a failure, and must let the next provider try instead of aborting the lookup.
     * @throws IOException when the retries are exhausted or the status is a permanent error.
     */
    private suspend fun get(url: HttpUrl): String? {
        repeat(MAX_ATTEMPTS) { attempt ->
            if (attempt > 0) {
                val backoff = RETRY_DELAYS_MS[attempt - 1]
                Timber.d("LrclibLyricsProvider: retry $attempt after ${backoff}ms")
                delay(backoff)
            }

            val outcome = try {
                client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                    when {
                        response.code == 404 -> Outcome.NotFound
                        response.isSuccessful -> Outcome.Body(response.body?.string())
                        isTransient(response.code) ->
                            Outcome.Transient(IOException("LRCLIB returned ${response.code}"))
                        else -> Outcome.Permanent(IOException("LRCLIB returned ${response.code}"))
                    }
                }
            } catch (e: IOException) {
                Outcome.Transient(e)
            }

            when (outcome) {
                is Outcome.Body -> return outcome.text
                Outcome.NotFound -> return null
                is Outcome.Permanent -> throw outcome.error
                is Outcome.Transient -> if (attempt == MAX_ATTEMPTS - 1) throw outcome.error
            }
        }
        return null
    }

    /** 429 与 5xx 值得再试；其余 4xx 是我们发错了，重试没有意义。 */
    private fun isTransient(code: Int): Boolean = code == 429 || code in 500..599

    private sealed interface Outcome {
        data class Body(val text: String?) : Outcome
        data object NotFound : Outcome
        data class Transient(val error: IOException) : Outcome
        data class Permanent(val error: IOException) : Outcome
    }

    private companion object {
        const val BASE_URL = "https://lrclib.net"
        const val CALL_TIMEOUT_SECONDS = 15L
        const val MAX_ATTEMPTS = 3
        val RETRY_DELAYS_MS = longArrayOf(1_000L, 1_500L)
    }
}
