package com.cycling.core.network.lyrics

import com.cycling.core.network.lyrics.dto.AmllGetResponseDto
import com.cycling.core.network.lyrics.dto.AmllSearchResponseDto
import com.cycling.core.network.lyrics.dto.AmllSongItemDto
import com.cycling.core.domain.lyrics.provider.OnlineLyrics
import com.cycling.core.domain.lyrics.provider.OnlineLyricsProvider
import com.cycling.core.model.LyricsProvider
import com.cycling.core.model.LyricsQuery
import com.cycling.core.model.online.OnlineSource
import kotlinx.coroutines.Dispatchers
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
import kotlin.coroutines.cancellation.CancellationException

/**
 * The [AMLL TTML DB](https://amll.dev) — a curated, community-aligned library of word-by-word TTML
 * lyrics, served by a documented public API.
 *
 * A document is reached two ways, cheapest and most certain first:
 *
 * 1. **按平台 id 直取**（[amllPlatformLookup]）：在线曲目本身带网易云 / QQ 的歌曲 id，词库里每份
 *    文档都登记了它对应的各平台 id，`/get?ncmMusicId=` / `?qqMusicId=` 一枪命中 —— 一次请求、
 *    零歧义，连本地曲名标签写错了都不影响。这条路失败（词库没收录、id 是 QQ 的 songmid 而文档
 *    登记的是数字 id）才退到检索。
 * 2. **按曲名检索**：搜索端点从不返回歌词正文，所以先 `/search` 找到候选（服务端只按曲名做子串
 *    匹配，歌手由本地核对 —— 见 `selectAmllCandidates`），再 `/get` 按 id 下载。文档一旦按 id
 *    取到就永不再变，值得跟着歌词缓存一起留着。
 *
 * Unlike NetEase there is no line-level fallback to order: the library's submissions are word by
 * word, so "the lyrics" is a single best document and [fetch] takes it. What the search still has
 * to resolve is which *submission* the local file came from — `selectAmllCandidates` /
 * `rankAmllCandidates` do that from the artist, the platform ids the document declares, the album
 * tag, the title's exactness and the submission date.
 *
 * Four things this provider deliberately does to get as much out of the library as possible:
 * - **搜索按曲名变体逐条试**（[amllSearchTerms]）：去噪曲名没结果时再拿标签原文，再只留
 *   `Lemon / レモン` 的前半截、或去掉 `《晴天》` 的括号 —— 词库索引的是提交者登记的写法，别名
 *   只有换个写法才命中。命中时仍只有一次请求。
 * - **一页不够就翻页**（[MAX_SEARCH_PAGES]）：检索是子串匹配，泛用曲名会把一页塞满翻唱，
 *   真正那份在第 2 页的情况并不罕见。只在第一页没凑够候选时才多要一页。
 * - **多份候选依次下载**：排名第一的那份可能是纯乐器、占位或损坏的文档。播放最多试
 *   [PLAYBACK_DOWNLOAD_ATTEMPTS] 份，直到拿到一份真的带时间轴的 TTML。
 * - **下载后回头核时长**：`amllExceedsTrack` 只在「歌词比整首歌还长」时否决（现场版 / 加长版），
 *   `amllEndsTooEarly` 只在「歌词早早结束」时否决（TV size / 剪辑版）—— 两个方向都是硬证据。
 */
@Singleton
class AmllLyricsProvider @Inject constructor(
    sharedClient: OkHttpClient
) : OnlineLyricsProvider {

    override val provider: LyricsProvider = LyricsProvider.AMLL

    private val json = Json { ignoreUnknownKeys = true }

    /** Derived from the shared client so the connection pool and disk cache are reused. */
    private val client = sharedClient.newBuilder()
        .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()

    /**
     * Playback wants one document, so downloads stop at the first usable one: for an online track
     * that is a single request, and a local track the library has nothing for costs only the search.
     */
    override suspend fun fetch(query: LyricsQuery): OnlineLyrics? =
        collect(query, wanted = 1, maxDownloads = PLAYBACK_DOWNLOAD_ATTEMPTS).firstOrNull()

    /** The version picker can list the other submissions, named after their contributors. */
    override suspend fun fetchCandidates(query: LyricsQuery): List<OnlineLyrics> =
        collect(query, wanted = MAX_LYRIC_CHOICES, maxDownloads = MAX_DOCUMENT_DOWNLOADS)

    /**
     * @param wanted how many *usable* documents the caller needs.
     * @param maxDownloads how many documents may be downloaded trying to reach [wanted] — the slack
     *   is what lets a broken top-ranked submission be skipped instead of ending the lookup.
     */
    private suspend fun collect(query: LyricsQuery, wanted: Int, maxDownloads: Int): List<OnlineLyrics> =
        withContext(Dispatchers.IO) {
            val found = mutableListOf<OnlineLyrics>()
            // 已经处理过的文档 id：直取的那份不该在检索结果里再下一遍。
            val handled = LinkedHashSet<Long>()
            var failure: Exception? = null

            platformDocument(query)?.let { document ->
                handled += document.id
                val raw = document.lyrics.orEmpty()
                if (amllIsUsable(raw, query.durationMs)) {
                    Timber.d("AmllLyricsProvider: platform id hit ${document.id} for ${query.cacheKey}")
                    found += OnlineLyrics(rawContent = raw, label = document.label())
                } else {
                    // 词库有这个 id 但文档是乐器版 / 占位 / 另一次录音：换检索，别把整首歌判死。
                    Timber.d("AmllLyricsProvider: document ${document.id} is not usable for ${query.cacheKey}")
                }
            }

            // 只有曲名是必需的：歌手缺标签时由 `selectAmllCandidates` 用旁证决定采不采信，
            // 而不是整首歌直接跳过 —— 那会让一整类文件的 AMLL 歌词永远取不到。
            if (found.size < wanted && query.title.isNotBlank()) {
                val outcome = candidates(query, wanted - found.size, handled)
                failure = outcome.failure
                var downloads = 0

                for (song in outcome.candidates) {
                    if (found.size >= wanted || downloads >= maxDownloads) break
                    downloads++

                    val ttml = try {
                        fetchLyrics(song.id)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // Another submission of the same recording may still answer, so a failure
                        // here is only remembered. It is rethrown at the end, when nothing came back
                        // at all and the caller has to be sent on to the next provider.
                        failure = failure ?: e
                        continue
                    } ?: continue

                    // 乐器版、只填了元数据的空文档、以及时长对不上的（现场版 / 剪辑版）都是
                    // 「这份不能播」。换下一份，别让一次坏候选把这首歌的歌词判死。
                    if (!amllIsUsable(ttml, query.durationMs)) continue

                    found += OnlineLyrics(rawContent = ttml, label = song.label())
                }
            }

            if (found.isEmpty()) failure?.let { throw it }
            found
        }

    /**
     * 词库里登记为 [query] 平台 id 的那份文档，连同歌词正文。
     *
     * 404（词库没有这条 id）与请求失败都返回 `null`：两条路都不该中断取词，调用方接着走检索。
     */
    private fun platformDocument(query: LyricsQuery): AmllSongItemDto? {
        val (parameter, id) = amllPlatformLookup(query) ?: return null

        val url = baseUrl("get").apply { addQueryParameter(parameter, id) }.build()
        val body = try {
            get(url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.d(e, "AmllLyricsProvider: no document for $parameter=$id")
            return null
        } ?: return null

        return runCatching { json.decodeFromString<AmllGetResponseDto>(body) }
            .onFailure { Timber.w(it, "AmllLyricsProvider: unreadable /get response") }
            .getOrNull()
            ?.data
    }

    /**
     * The library's submissions for the track, best first, gathered over the title variants.
     *
     * 下一条变体只在前面几条没凑够 [wanted] 时才请求：命中时成本与以前一样（一次 /search），
     * 漏掉时才多付。某一条变体请求失败也只是被记住，别的照样能试。
     *
     * @param skip 已经拿到手的文档 id，不再算进候选。
     */
    private fun candidates(query: LyricsQuery, wanted: Int, skip: Set<Long>): SearchOutcome {
        val seen = LinkedHashMap<Long, AmllSongItemDto>()
        var failure: Exception? = null

        fun matches(): List<AmllSongItemDto> =
            selectAmllCandidates(seen.values.toList(), query).filter { it.id !in skip }

        for (term in amllSearchTerms(query)) {
            if (matches().size >= wanted) break

            var page = 1
            while (page <= MAX_SEARCH_PAGES) {
                val found = try {
                    searchOnce(term, page)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failure = failure ?: e
                    break
                }

                // 变体与页之间会重复命中同一份文档；按 id 留下先到的那份，顺序即服务端排名。
                for (item in found.items) if (item.id !in seen) seen[item.id] = item

                if (!found.hasMore || matches().size >= wanted) break
                page++
            }
        }

        return SearchOutcome(matches(), failure)
    }

    /** One `/search` round trip; the results are unfiltered — the caller selects. */
    private fun searchOnce(term: String, page: Int): SearchPage {
        val url = baseUrl("search").apply {
            addQueryParameter("musicName", term)
            addQueryParameter("pageSize", SEARCH_PAGE_SIZE.toString())
            if (page > 1) addQueryParameter("page", page.toString())
        }.build()

        val body = get(url) ?: return SearchPage()
        val response = runCatching { json.decodeFromString<AmllSearchResponseDto>(body) }
            .onFailure { Timber.w(it, "AmllLyricsProvider: unreadable /search response") }
            .getOrNull() ?: return SearchPage()

        val items = response.data?.items.orEmpty()
        // 只有服务端说还有、且这一页真的拿到了东西才翻 —— 否则 `hasMore` 与实际不一致时会死循环。
        val hasMore = response.data?.pagination?.hasMore == true && items.isNotEmpty()
        return SearchPage(items, hasMore)
    }

    /** @return the TTML document, or `null` when the library has nothing for [id]. */
    private fun fetchLyrics(id: Long): String? {
        val url = baseUrl("get").apply { addQueryParameter("id", id.toString()) }.build()

        val body = get(url) ?: return null
        return runCatching { json.decodeFromString<AmllGetResponseDto>(body) }
            .onFailure { Timber.w(it, "AmllLyricsProvider: unreadable /get response") }
            .getOrNull()
            ?.data
            ?.lyrics
            ?.takeIf { it.isNotBlank() }
    }

    /** What tells this submission apart from the others of the same recording. */
    private fun AmllSongItemDto.label(): String? =
        authorUsernames.firstOrNull { it.isNotBlank() }
            ?: albumNames.firstOrNull { it.isNotBlank() }

    private fun baseUrl(endpoint: String): HttpUrl.Builder =
        "$BASE_URL/v1/lyrics/$endpoint".toHttpUrl().newBuilder()

    /**
     * @return the response body, or `null` for 404 — which for `/get` means "no such lyrics" rather
     *   than a failure, and must let the next provider try instead of aborting the lookup.
     */
    private fun get(url: HttpUrl): String? {
        val response = client.newCall(Request.Builder().url(url).build()).execute()
        response.use {
            return when {
                it.code == 404 -> null
                !it.isSuccessful -> throw IOException("AMLL returned ${it.code}")
                else -> it.body?.string()
            }
        }
    }

    /** 搜索的结果连同上一次失败：两个都要，调用方才知道「没搜到」与「没搜成」的区别。 */
    private data class SearchOutcome(
        val candidates: List<AmllSongItemDto>,
        val failure: Exception?
    )

    /** 一页检索结果，以及服务端说还有没有下一页。 */
    private data class SearchPage(
        val items: List<AmllSongItemDto> = emptyList(),
        val hasMore: Boolean = false
    )

    private companion object {
        const val BASE_URL = "https://api.amll.dev"
        const val CALL_TIMEOUT_SECONDS = 15L

        /**
         * 按曲名搜索时最多取多少条。词库的检索是**子串**匹配，泛用曲名（`Love Story`、`晴天`）
         * 会带回翻唱与别的录音，真正筛出「同一个歌手 / 同一份母带」靠的是 `selectAmllCandidates`；
         * 给到 40 是为了让同名曲目多的标题也有机会轮到正确的条目（服务端每页上限 100）。
         */
        const val SEARCH_PAGE_SIZE = 40

        /** 最多翻几页：第 2 页已经是「第一页全是同名翻唱」时的补救，再往后不值得等。 */
        const val MAX_SEARCH_PAGES = 2

        /**
         * How many submissions the version picker lists. Larger than the single document playback
         * needs, because the point of the picker is to offer the ones playback would not reach —
         * contributors time the same recording slightly differently.
         */
        const val MAX_LYRIC_CHOICES = 3

        /** 播放最多下载几份候选：第三份是「前两份都是空文档 / 乐器版」时的兜底。 */
        const val PLAYBACK_DOWNLOAD_ATTEMPTS = 3

        /** 面板要凑够 [MAX_LYRIC_CHOICES] 份可用的，多留两份给被跳过的那几个。 */
        const val MAX_DOCUMENT_DOWNLOADS = 5
    }
}

/** 网易云 id 的查询参数名（`/get?ncmMusicId=…`）。 */
private const val NCM_ID_PARAM = "ncmMusicId"

/** QQ 音乐 id 的查询参数名（`/get?qqMusicId=…`）。 */
private const val QQ_ID_PARAM = "qqMusicId"

/** 平台 id 只允许字母数字：它要拼进 URL 的查询串，别的一律不认。 */
private val PLATFORM_ID = Regex("[A-Za-z0-9]{1,40}")

/**
 * 按平台 id 直取时要用的查询参数与取值，本地文件与词库不认识的平台返回 `null`。
 *
 * 词库只索引了网易云、QQ、Apple Music、Spotify 四家，而宿主里带平台 id 的只有前两家的在线曲目
 * （酷狗 / 酷我 / 咪咕 / 汽水的曲目只能走检索）。QQ 那边登记的是 `songmid` 与数字 `songid` 两种
 * 写法，宿主存的是 `songmid` —— 对不上时由检索兜底，不是错误。
 */
internal fun amllPlatformLookup(query: LyricsQuery): Pair<String, String>? {
    val id = query.onlineSongId?.trim().orEmpty()
    if (!PLATFORM_ID.matches(id)) return null

    val parameter = when (query.onlineSourceKey) {
        OnlineSource.NETEASE.lxKey -> NCM_ID_PARAM
        OnlineSource.QQ.lxKey -> QQ_ID_PARAM
        else -> return null
    }
    return parameter to id
}

/** TTML 的每一行歌词都是带 `begin` 的 `<p>`。 */
private val TIMED_TTML_LINE = Regex("<p\\b[^>]*\\bbegin\\s*=")

/** `<body dur="04:25.541">` —— TTML 自己声明的歌词长度。 */
private val TTML_BODY_DURATION = Regex("<body\\b[^>]*\\bdur=\"([^\"]+)\"")

/** 歌词比整首歌长出这么多才算「不是这条录音」：留够片头片尾与母带差异的余量。 */
private const val EXCEEDING_DURATION_MARGIN_MS = 20_000L

/** 歌词比整首歌短出这么多才算「不是这条录音」的下限：再短的曲子不判。 */
private const val EARLY_DURATION_FLOOR_MS = 60_000L

/**
 * 允许歌词比音轨短掉的比例。换言之歌词至少要覆盖音轨的 60% —— 正常的一份文档是 85%~100%
 * （实测 `Lemon` 4:04.5 / 4:16、`晴天` 4:25.5 / 4:29），而 TV size、剪辑版、片段大致落在 50%
 * 以下，中间这条空档足够宽。
 */
private const val EARLY_DURATION_SHORTFALL_RATIO = 0.4

/**
 * 这份文档有没有可播的行。
 *
 * 纯乐器与占位文档只有 `<head>` 元数据，没有一行 `<p>`；把它当歌词显示出来就是一片空白 ——
 * 比"没有歌词"更糟，因为面板会认为这一家已经答过了。
 */
internal fun amllHasTimedLines(raw: String): Boolean = TIMED_TTML_LINE.containsMatchIn(raw)

/**
 * 文档声明的歌词是否**超出**本地音频。
 *
 * AMLL 的 `dur` 是最后一句歌词的结束时间而不是音轨长度，所以两者不能直接比：带长尾奏的曲子
 * 会比 `dur` 长得多。但反过来的判定是硬的 —— 歌词本身都比整首歌长了，那一定是另一次录音
 * （现场版、加长版、另一份母带）。所以只做这一个方向，并留 [EXCEEDING_DURATION_MARGIN_MS] 余量；
 * 另一个方向（歌词早早结束）见 [amllEndsTooEarly]。
 */
internal fun amllExceedsTrack(raw: String, durationMs: Long): Boolean {
    val endMs = ttmlEndMs(raw) ?: return false
    if (durationMs <= 0) return false
    return endMs > durationMs + EXCEEDING_DURATION_MARGIN_MS
}

/**
 * 文档声明的歌词是否**早早结束**。
 *
 * [amllExceedsTrack] 的反方向：一份 4 分钟的曲子里歌词 1 分半就唱完了，那份文档是 TV size /
 * 剪辑版 / 另一段录音的，逐字时间轴整体对不上。同样要留余量 —— 尾奏两分钟、最后一段只有器乐
 * 的歌并不罕见，所以要求歌词至少覆盖音轨的 60%（且至少 [EARLY_DURATION_FLOOR_MS] 以内不判）
 * 才放行。
 */
internal fun amllEndsTooEarly(raw: String, durationMs: Long): Boolean {
    if (durationMs <= 0) return false
    val endMs = ttmlEndMs(raw) ?: return false
    val shortfall = maxOf(EARLY_DURATION_FLOOR_MS, (durationMs * EARLY_DURATION_SHORTFALL_RATIO).toLong())
    return endMs < durationMs - shortfall
}

/**
 * 这份文档能不能拿来播：有带时间的行，且声明的长度与本地音频不冲突（两个方向都查）。
 *
 * 直取与检索两条路共用这一条判定 —— 以前它只写在下载循环里，直取那条路会绕过去。
 */
internal fun amllIsUsable(raw: String, durationMs: Long): Boolean =
    amllHasTimedLines(raw) && !amllExceedsTrack(raw, durationMs) && !amllEndsTooEarly(raw, durationMs)

/** 文档声明的歌词结束时间，没有或读不出时 `null`。 */
private fun ttmlEndMs(raw: String): Long? {
    val declared = TTML_BODY_DURATION.find(raw)?.groupValues?.get(1) ?: return null
    return parseTtmlClock(declared)
}

/** TTML 的时钟时间：`mm:ss.mmm` 或 `hh:mm:ss.mmm`，转成毫秒。 */
internal fun parseTtmlClock(value: String): Long? {
    val parts = value.trim().split(':')
    if (parts.size !in 2..3) return null
    val seconds = parts.last().toDoubleOrNull() ?: return null
    val minutes = parts[parts.size - 2].toLongOrNull() ?: return null
    val hours = if (parts.size == 3) parts[0].toLongOrNull() ?: return null else 0L
    return (hours * 3600 + minutes * 60) * 1000 + (seconds * 1000).toLong()
}
