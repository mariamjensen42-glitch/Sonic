package com.cycling.core.network.lyrics

import com.cycling.core.network.lyrics.dto.LrclibTrackDto
import com.cycling.core.model.LyricsQuery
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * LRCLIB 的候选打分（移植自 Vynody 的 `LyricsService._scoreCandidate`）。
 *
 * 为什么不能只做「标题相等 + 时长 ±5 秒」的硬门槛：`/api/search?q=` 是全文字检索，
 * 同一个曲名能返回翻唱、伴奏、现场版、同名不同歌，硬门槛要么放进别人的歌词，要么把
 * 时长差十几秒的真原曲丢掉。这里改成**加权综合分**，把「像不像」拆成五个可解释的维度：
 *
 * | 维度 | 权重 | 依据 |
 * |---|---|---|
 * | 曲名 | 35 | 归一化（去括号、feat.、live/remaster 等词）后的编辑距离 + 词集 Jaccard |
 * | 时长 | 35 | 分档给分，±2s 满分，>8s 归零 |
 * | 歌手 | 15 | 同一套相似度 |
 * | 专辑 | 10 | 同一套相似度，缺专辑时不进分母 |
 * | 歌词质量 | 5 | 逐行同步 1.0，纯文本 0.65 |
 *
 * 缺什么字段就把对应权重**从分母里去掉**，而不是当 0 分算 —— 本地没专辑标签不该被扣 10 分。
 * 总分低于 [LRCLIB_ACCEPT_THRESHOLD] 视为「没有可信结果」，宁可返回空让下一个来源接手。
 */
internal const val LRCLIB_ACCEPT_THRESHOLD = 65.0

/** 单次检索最多保留几个版本，供歌词页的版本选择器展示。 */
internal const val LRCLIB_MAX_VERSIONS = 5

/** 预筛用的时长硬线：超过这个差值连打分都不必做。 */
private const val HARD_DURATION_GAP_MS = 8_000L

internal data class LrclibScoreBreakdown(
    val title: Double,
    val artist: Double,
    val album: Double,
    val duration: Double,
    val lyricsQuality: Double,
    val instrumentalPenalty: Double
)

internal data class ScoredLrclibTrack(
    val track: LrclibTrackDto,
    val score: Double,
    val breakdown: LrclibScoreBreakdown,
    /** 与本地曲目的时长差；`Long.MAX_VALUE` 表示两端至少一侧没有时长。 */
    val durationDiffMs: Long,
    val synced: Boolean
)

/** 逐行同步的歌词优先；两条都不同步时用纯文本兜底。 */
private val LrclibTrackDto.hasLyrics: Boolean
    get() = !syncedLyrics.isNullOrBlank() || !plainLyrics.isNullOrBlank()

private val LrclibTrackDto.hasSyncedLyrics: Boolean
    get() = !syncedLyrics.isNullOrBlank()

/**
 * 给一条候选打分。
 *
 * @param fromExactLookup 结果来自 `/api/get`（四个字段全参与匹配）时跳过预筛：LRCLIB 已经
 *   按这四个字段索引到同一行，此时再拿「时长差 8 秒」否决它，只会把重制版的原曲丢掉。
 */
internal fun scoreLrclibCandidate(
    query: LyricsQuery,
    track: LrclibTrackDto,
    fromExactLookup: Boolean
): ScoredLrclibTrack? {
    if (!track.hasLyrics) return null

    val queryTitle = normalizeTitleForMatch(query.title)
    val candidateTitle = normalizeTitleForMatch(track.trackName)
    val queryArtist = normalizeForMatch(query.artist)
    val candidateArtist = normalizeForMatch(track.artistName)
    val queryAlbum = normalizeForMatch(query.album)
    val candidateAlbum = normalizeForMatch(track.albumName)

    val querySeconds = query.durationMs.takeIf { it > 0 }?.div(1000)
    val candidateSeconds = track.durationMs?.takeIf { it > 0 }?.div(1000)
    val durationDiffMs = if (querySeconds == null || candidateSeconds == null) {
        Long.MAX_VALUE
    } else {
        abs(querySeconds - candidateSeconds) * 1000
    }

    val titleScore = similarity(queryTitle, candidateTitle)
    val artistScore = similarity(queryArtist, candidateArtist)
    val albumScore = similarity(queryAlbum, candidateAlbum)
    val durationMatch = durationScore(querySeconds, candidateSeconds)
    val lyricsQuality = if (track.hasSyncedLyrics) 1.0 else 0.65
    val instrumentalPenalty = when {
        track.instrumental && !track.hasSyncedLyrics && track.plainLyrics.isNullOrBlank() -> -20.0
        track.instrumental -> -8.0
        else -> 0.0
    }

    if (!fromExactLookup) {
        val hasBothArtists = queryArtist.isNotEmpty() && candidateArtist.isNotEmpty()
        val artistConflict = hasBothArtists && artistScore < 0.2
        val obviousMismatch = (titleScore < 0.18 && artistScore < 0.18) ||
            artistConflict ||
            (durationDiffMs != Long.MAX_VALUE && durationDiffMs > HARD_DURATION_GAP_MS)
        if (obviousMismatch) return null
    }

    var weightedTotal = 0.0
    var totalWeight = 0.0
    fun addWeighted(weight: Double, score: Double?) {
        if (score == null) return
        totalWeight += weight
        weightedTotal += weight * score
    }

    addWeighted(35.0, titleScore.takeIf { queryTitle.isNotEmpty() })
    addWeighted(35.0, durationMatch.takeIf { querySeconds != null })
    addWeighted(15.0, artistScore.takeIf { queryArtist.isNotEmpty() })
    addWeighted(10.0, albumScore.takeIf { queryAlbum.isNotEmpty() })
    addWeighted(5.0, lyricsQuality)

    if (totalWeight <= 0.0) return null

    val score = (weightedTotal / totalWeight * 100.0 + instrumentalPenalty).coerceIn(0.0, 100.0)

    return ScoredLrclibTrack(
        track = track,
        score = score,
        breakdown = LrclibScoreBreakdown(
            title = titleScore * 35.0,
            artist = artistScore * 15.0,
            album = albumScore * 10.0,
            duration = durationMatch * 35.0,
            lyricsQuality = lyricsQuality * 5.0,
            instrumentalPenalty = instrumentalPenalty
        ),
        durationDiffMs = durationDiffMs,
        synced = track.hasSyncedLyrics
    )
}

/**
 * 打分、过滤、排序。
 *
 * 排序规则（逐级打破平手）：总分 → 有逐行同步优先 → 时长更接近 → 曲名更准 → 歌手更准。
 * 最后的「曲名 / 歌手」两级是给同一批 `q` 命中、时长又都一样的结果用的 —— 不加的话顺序
 * 取决于服务端返回顺序，同一个查询每次打开可能给出不同版本。
 */
internal fun rankLrclibCandidates(
    candidates: List<LrclibTrackDto>,
    query: LyricsQuery,
    fromExactLookup: Boolean
): List<ScoredLrclibTrack> = candidates
    .mapNotNull { scoreLrclibCandidate(query, it, fromExactLookup) }
    .filter { it.score >= LRCLIB_ACCEPT_THRESHOLD }
    .sortedWith(
        compareByDescending<ScoredLrclibTrack> { it.score }
            .thenByDescending { it.synced }
            .thenBy { it.durationDiffMs }
            .thenByDescending { it.breakdown.title }
            .thenByDescending { it.breakdown.artist }
    )

/**
 * 同一首录音在 LRCLIB 里可能有多行（同一专的多个发行版），用户看到的是「一个版本」。
 *
 * 优先用服务端 `id` 去重；缺 id 时退化成「曲名 + 歌手 + 专辑 + 时长 + 歌词正文」的组合键。
 */
internal fun dedupeLrclibCandidates(candidates: List<LrclibTrackDto>): List<LrclibTrackDto> {
    val seen = HashSet<String>()
    return candidates.filter { track ->
        val key = track.id?.toString()?.takeIf { it.isNotBlank() }
            ?: listOf(
                track.trackName,
                track.artistName,
                track.albumName,
                track.duration?.toString().orEmpty(),
                (track.syncedLyrics ?: track.plainLyrics).orEmpty()
            ).joinToString("|")
        seen.add(key)
    }
}

/** 0..1 的综合相似度：编辑距离占七成，词集重合占三成，前缀命中再加一点。 */
internal fun similarity(a: String, b: String): Double {
    if (a.isEmpty() || b.isEmpty()) return 0.0
    if (a == b) return 1.0
    val levenshtein = levenshteinSimilarity(a, b)
    val token = tokenSimilarity(a, b)
    val prefixBonus = if (a.startsWith(b) || b.startsWith(a)) 0.05 else 0.0
    return (levenshtein * 0.65 + token * 0.35 + prefixBonus).coerceIn(0.0, 1.0)
}

private fun levenshteinSimilarity(a: String, b: String): Double {
    val maxLen = max(a.length, b.length)
    if (maxLen == 0) return 1.0
    return (1.0 - levenshteinDistance(a, b).toDouble() / maxLen).coerceIn(0.0, 1.0)
}

/** 两行滚动数组；曲名只有几十个字符，不做进一步优化。 */
private fun levenshteinDistance(a: String, b: String): Int {
    if (a == b) return 0
    if (a.isEmpty()) return b.length
    if (b.isEmpty()) return a.length

    var previous = IntArray(b.length + 1) { it }
    var current = IntArray(b.length + 1)

    for (i in 1..a.length) {
        current[0] = i
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            current[j] = min(min(current[j - 1] + 1, previous[j] + 1), previous[j - 1] + cost)
        }
        val swap = previous
        previous = current
        current = swap
    }
    return previous[b.length]
}

private fun tokenSimilarity(a: String, b: String): Double {
    val tokensA = a.split(' ').filter { it.isNotEmpty() }.toSet()
    val tokensB = b.split(' ').filter { it.isNotEmpty() }.toSet()
    if (tokensA.isEmpty() || tokensB.isEmpty()) return 0.0
    val union = tokensA.union(tokensB).size
    if (union == 0) return 0.0
    return (tokensA.intersect(tokensB).size.toDouble() / union).coerceIn(0.0, 1.0)
}

/**
 * 时长分档。
 *
 * 两端至少有一侧缺时长时不给 0 分：本地文件时长常常是 0（扫描时没读到），拿它当「完全不像」
 * 会把整类文件判死。0.75 / 0.55 是「可信度打折」，不是否决。
 */
private fun durationScore(querySeconds: Long?, candidateSeconds: Long?): Double {
    if (querySeconds == null || querySeconds <= 0) return 0.75
    if (candidateSeconds == null || candidateSeconds <= 0) return 0.55

    return when (abs(querySeconds - candidateSeconds)) {
        in 0L..2L -> 1.0
        in 3L..5L -> 0.8
        in 6L..8L -> 0.45
        else -> 0.0
    }
}

/**
 * 归一化的第一步：小写、去括号内容、去 feat.、去版本词、标点换空格。
 *
 * 与 `TrackText.baseTitle` 的区别：那里是给「判定同一性」用的（保留现场 / 翻唱等版本标记），
 * 这里是给**模糊相似度**用的 —— 版本词留在这里只会拉低编辑距离，让「Song (Live)」和
 * 「Song」差出十几个字符。
 */
internal fun normalizeForMatch(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    var text = raw.lowercase().trim()
    if (text.isEmpty()) return ""
    text = text.replace(DASHES, "-")
    text = BRACKETS.replace(text, " ")
    text = FEAT_SUFFIX.replace(text, " ")
    text = VERSION_WORDS.replace(text, " ")
    text = PUNCTUATION.replace(text, " ")
    return WHITESPACE.replace(text, " ").trim()
}

/** 曲名再剥一层：`Radio Edit Version` 这类残留单词逐个丢掉。 */
internal fun normalizeTitleForMatch(raw: String?): String {
    val text = normalizeForMatch(raw)
    if (text.isEmpty()) return text

    val tokens = text.split(' ').filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return text

    val filtered = tokens.filterNot { TITLE_NOISE_WORDS.contains(it) }
    return if (filtered.isEmpty()) text else filtered.joinToString(" ")
}

private val DASHES = Regex("[\\u2013\\u2014]")
private val BRACKETS = Regex("[(\\[{（【][^)\\]}）】]*[)\\]}）】]")
private val FEAT_SUFFIX = Regex("\\b(feat|ft|featuring)\\b.*$", RegexOption.IGNORE_CASE)
private val VERSION_WORDS = Regex(
    "\\b(live|remaster(?:ed)?|radio edit|album version|instrumental|karaoke|mono|stereo|official audio|edit)\\b",
    RegexOption.IGNORE_CASE
)
private val PUNCTUATION = Regex("[\\p{P}\\p{S}]+")
private val WHITESPACE = Regex("\\s+")

private val TITLE_NOISE_WORDS = setOf(
    "live", "remaster", "remastered", "radio", "edit", "version",
    "album", "instrumental", "karaoke", "mono", "stereo"
)
