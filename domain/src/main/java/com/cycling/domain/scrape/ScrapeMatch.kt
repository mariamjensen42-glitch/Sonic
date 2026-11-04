package com.cycling.domain.scrape

import com.cycling.domain.model.CoverCandidate
import com.cycling.domain.model.ScrapeField
import com.cycling.domain.model.Song
import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.min

/**
 * 本地文件与在线搜索结果的匹配判定。
 *
 * 纯函数，便于单测：批量刮削要「自动应用」就必须先能判断「这条结果可信」，否则一次
 * 全自动刮削会把整库的标题改错，而那种错误比没有元数据更难发现。
 *
 * ## 为什么是加权而不是硬门槛
 *
 * 只比对标题 + 时长「±3 秒」有两个方向的错：同名翻唱、伴奏、钢琴版会被当成原曲（**串歌**），
 * 而现场版、不同母带、被裁剪过的文件又会因为时长差十几秒被全部丢掉（**找不到**）。
 * 这里把「像不像」拆成四个可解释的维度，缺哪一个就把它的权重**从分母里去掉**，而不是当 0 分算：
 *
 * | 维度 | 权重 | 依据 |
 * |---|---|---|
 * | 曲名 | 0.46 | 归一化相等 → 去版本词后相等 → 包含 → 字符 bigram Dice |
 * | 艺术家 | 0.22 | 拆分多歌手后逐个比对，取最匹配的一个 |
 * | 时长 | 0.22 | 分档给分，±3s 满分，>40s 归零 |
 * | 专辑 | 0.10 | 相等 / 包含 / 模糊 |
 *
 * 两处**乘性**惩罚比加性扣分更能守住「不串歌」：
 * - 双方都有艺术家、但相似度 < 0.2 → 总分 ×0.5（同名翻唱最典型的形态）；
 * - 双方都有时长、差 >40s → 总分 ×0.5（同一首歌的另一个剪辑）。
 * 加性扣分在别的维度都满分时会被摊薄，乘性不会。
 *
 * ## 为什么相似度用字符 bigram 而不是「最长公共子序列」
 *
 * 中文标题没有空格，LCS 对**字序**敏感：`告白气球` 与 `告白氣球`（简繁差异）、
 * `稻香` 与 `稻香 (Live)` 归一化前后的细微差别都会让 LCS 掉得比直觉低。
 * bigram 的多重集合交集对中文更稳，对英文也仍然是有效的词形近似。
 */
object ScrapeMatch {

    /** 自动应用的门槛。 */
    const val AUTO_APPLY_THRESHOLD = 0.6f

    private const val W_TITLE = 0.46f
    private const val W_ARTIST = 0.22f
    private const val W_DURATION = 0.22f
    private const val W_ALBUM = 0.10f

    /** 双方艺术家都已知、却几乎不像 —— 同名翻唱的典型形态。 */
    private const val ARTIST_CONFLICT_SIMILARITY = 0.2f

    /** 时长差超过这条线，基本可以确定是另一个剪辑（现场 / 加长 / 裁剪）。 */
    private const val HARD_DURATION_GAP_MS = 40_000L

    /**
     * 一次匹配的各维度得分，总和见 [MatchScore.total]。
     *
     * 暴露出来是为了让「为什么这条不可信」可查：UI 将来要显示理由、单测要锁住维度行为，
     * 都只需要读这里，而不是从总分反推。
     */
    data class MatchScore(
        val total: Float,
        /** 曲名维度，0..1。 */
        val title: Float,
        /** 艺术家维度；`null` 表示缺一方信息，这一维没有参与计算。 */
        val artist: Float?,
        /** 时长维度；`null` 表示缺一方信息。 */
        val duration: Float?,
        /** 专辑维度；`null` 表示缺一方信息。 */
        val album: Float?,
        /** 艺术家明确冲突，总分已被压掉一半。 */
        val artistConflict: Boolean,
        /** 时长差超过硬线，总分已被压掉一半。 */
        val durationConflict: Boolean
    )

    /**
     * 归一化：大小写、全半角、变音符号、括号内容、`feat.`、开头曲号、标点全部抹平。
     *
     * 本地文件名常常是 `周杰伦 - 稻香 (Live).mp3`，在线条目叫 `稻香`；
     * `Café` 与 `Cafe`、`ＡＢＣ` 与 `ABC` 也是同一个名字。这些都不该影响判断。
     */
    fun normalize(text: String): String {
        if (text.isBlank()) return ""
        // NFKC：全角 → 半角；NFD + 去组合符：é → e
        var value = Normalizer.normalize(text, Normalizer.Form.NFKC)
        value = value.lowercase()
        value = stripCombiningMarks(value)
        // 括号里的装饰性后缀整段丢掉（半角 / 全角 / 方括号都算，可能嵌套）
        while (true) {
            val next = SUFFIX_BRACKETS.replace(value, " ")
            if (next == value) break
            value = next
        }
        value = LEADING_TRACK_NO.replace(value, " ")
        // feat / ft. 之后的内容通常是合作歌手，标题本体在它前面
        value = FEAT_SUFFIX.replace(value, " ")
        return value.replace(NON_WORD, "")
    }

    /**
     * 去掉「版本说明」之后的标题：`稻香 - Live`、`晴天 (Remastered 2011)` 都回到本体。
     *
     * 与 [normalize] 分工不同：normalize 只抹标点与括号，破折号形式的版本后缀
     * （`Song - Live`）会连成 `songlive`；这里先把破折号后缀和版本词摘掉，
     * 让「同一首歌的两种上架写法」还能算作高度相似。
     */
    fun baseTitle(text: String): String {
        var value = Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase()
        while (true) {
            val next = SUFFIX_BRACKETS.replace(value, " ")
            if (next == value) break
            value = next
        }
        value = LEADING_TRACK_NO.replace(value, " ")
        value = DASH_VERSION_SUFFIX.replace(value, " ")
        value = FEAT_SUFFIX.replace(value, " ")
        value = VERSION_WORDS.replace(value, " ")
        return stripCombiningMarks(value)
    }

    /** 0..1 的置信度。 */
    fun confidence(song: Song, candidate: CoverCandidate): Float = score(song, candidate).total

    /** 逐维度的置信度，用于解释「为什么这条能自动应用」。 */
    fun score(song: Song, candidate: CoverCandidate): MatchScore {
        val title = titleSimilarity(song.title, candidate.title.orEmpty())
        val artist = artistSimilarity(song.artist, candidate.artist.orEmpty())
        val duration = durationSimilarity(song.duration, candidate.durationMs)
        val album = albumSimilarity(song.album, candidate.album.orEmpty())

        val artistConflict = artist != null && artist < ARTIST_CONFLICT_SIMILARITY
        val remoteDuration = candidate.durationMs
        val durationConflict = song.duration > 0 && remoteDuration != null && remoteDuration > 0 &&
            abs(song.duration - remoteDuration) > HARD_DURATION_GAP_MS

        // 缺哪个维度就把它的权重从分母里去掉：本地没专辑标签不该被扣 0.10。
        var weighted = 0f
        var weight = 0f
        fun add(weight0: Float, value: Float?) {
            if (value == null) return
            weighted += weight0 * value
            weight += weight0
        }

        // 曲名永远参与：连标题都没有的候选不可能是同一首歌。
        add(W_TITLE, title)
        add(W_ARTIST, artist)
        add(W_DURATION, duration)
        add(W_ALBUM, album)

        if (weight <= 0f) {
            return MatchScore(0f, title, artist, duration, album, artistConflict, durationConflict)
        }

        var total = weighted / weight
        if (artistConflict) total *= 0.5f
        if (durationConflict) total *= 0.5f

        // 只有曲名一个信号、而且只是「模糊像」时不放行：缺歌手 / 专辑 / 时长都是常态，
        // 但那种情况下一条 0.8 分的相似标题多半是同名翻唱。完全相等仍然可信。
        val hasCorroboration = artist != null || duration != null || album != null
        if (!hasCorroboration && title < 1f) {
            total = minOf(total, AUTO_APPLY_THRESHOLD - 0.05f)
        }

        return MatchScore(
            total = total.coerceIn(0f, 1f),
            title = title,
            artist = artist,
            duration = duration,
            album = album,
            artistConflict = artistConflict,
            durationConflict = durationConflict
        )
    }

    /** 足够可信到可以自动应用（用户不用逐条确认）。 */
    fun isConfident(song: Song, candidate: CoverCandidate): Boolean =
        confidence(song, candidate) >= AUTO_APPLY_THRESHOLD

    /**
     * 按置信度从高到低排；同分时保持音源给的顺序（那本身就是相关度排序）。
     *
     * `isBestMatch` 只用来打破完全同分的次序，**不加进分数**：音源经常把同名翻唱放在第一条，
     * 让它参与打分等于每次自动刮削都偏向音源的错误猜测。
     */
    fun rank(song: Song, candidates: List<CoverCandidate>): List<CoverCandidate> =
        candidates
            .mapIndexed { index, candidate -> Triple(candidate, confidence(song, candidate), index) }
            .sortedWith(
                compareByDescending<Triple<CoverCandidate, Float, Int>> { it.second }
                    .thenByDescending { if (it.first.isBestMatch) 1 else 0 }
                    .thenBy { it.third }
            )
            .map { it.first }

    // ---------------------------------------------------------------- 维度算法

    /**
     * 曲名相似度。
     *
     * 由强到弱四档，取最先命中的那一档：完全相等 → 去版本词后相等 → 一方包含另一方 →
     * bigram 相似度（打八五折，避免「看起来还行」的候选越过自动应用线）。
     */
    private fun titleSimilarity(localTitle: String, remoteTitle: String): Float {
        val local = normalize(localTitle)
        val remote = normalize(remoteTitle)
        if (local.isEmpty() || remote.isEmpty()) return 0f
        if (local == remote) return 1f

        val localBase = normalize(baseTitle(localTitle))
        val remoteBase = normalize(baseTitle(remoteTitle))
        if (localBase.isNotEmpty() && localBase == remoteBase) return 0.92f

        // 长标题才允许「包含」：`晴天` 被 `晴天娃娃` 包含时不该算同一首。
        val shorter = min(local.length, remote.length)
        if (shorter >= 3 && (local.contains(remote) || remote.contains(local))) return 0.78f

        return (dice(local, remote) * 0.85f).coerceIn(0f, 0.85f)
    }

    /**
     * 艺术家相似度；任一方缺失（空 / `<unknown>` / `未知艺术家`）时返回 `null`，不参与计算。
     *
     * 本地标签里的多歌手写法（`周杰伦/费玉清`、`A feat. B`）与平台返回的（`周杰伦、费玉清`）
     * 必须拆开逐个比：整体字符串比较会把「合作曲目」判成完全不同的人。
     */
    private fun artistSimilarity(localArtist: String, remoteArtist: String): Float? {
        if (isPlaceholder(localArtist) || isPlaceholder(remoteArtist)) return null
        val locals = splitArtists(localArtist).map(::normalize).filter { it.isNotEmpty() }
        val remotes = splitArtists(remoteArtist).map(::normalize).filter { it.isNotEmpty() }
        if (locals.isEmpty() || remotes.isEmpty()) return null

        var best = 0f
        for (want in locals) {
            for (have in remotes) {
                best = maxOf(best, nameSimilarity(want, have))
            }
        }
        return best
    }

    /**
     * 两个歌手名是不是同一个人。
     *
     * 只认：完全相等；一方包含另一方且短的一方至少 3 个字符（`周杰伦` 与 `周杰伦 (Jay Chou)`）。
     * **不做任意位置的模糊包含** —— 那会把 `Different Artist` 判成 `Artist`。
     */
    private fun nameSimilarity(a: String, b: String): Float = when {
        a == b -> 1f
        min(a.length, b.length) >= MIN_PARTIAL_ARTIST_LENGTH && (a.contains(b) || b.contains(a)) -> 0.85f
        else -> {
            val similarity = dice(a, b)
            if (similarity >= 0.85f) 0.6f else similarity * 0.4f
        }
    }

    /** 时长分档；任一方没有时长时返回 `null`。 */
    private fun durationSimilarity(localMs: Long, remoteMs: Long?): Float? {
        if (localMs <= 0 || remoteMs == null || remoteMs <= 0) return null
        return when (abs(localMs - remoteMs)) {
            in 0L..3_000L -> 1f
            in 3_001L..10_000L -> 0.85f
            in 10_001L..20_000L -> 0.6f
            in 20_001L..40_000L -> 0.3f
            else -> 0f
        }
    }

    /** 专辑相似度；任一方缺失/占位时返回 `null`。 */
    private fun albumSimilarity(localAlbum: String, remoteAlbum: String): Float? {
        if (isPlaceholder(localAlbum) || isPlaceholder(remoteAlbum)) return null
        val local = normalize(localAlbum)
        val remote = normalize(remoteAlbum)
        if (local.isEmpty() || remote.isEmpty()) return null
        return when {
            local == remote -> 1f
            min(local.length, remote.length) >= 3 &&
                (local.contains(remote) || remote.contains(local)) -> 0.7f
            else -> dice(local, remote) * 0.6f
        }
    }

    // ---------------------------------------------------------------- 相似度内核

    /**
     * 字符 bigram 的 Dice 系数，`2|A∩B| / (|A|+|B|)`，交集按多重集合计数。
     *
     * 单字符标题（`晴`）退化成单字符集合比较 —— 否则长度为 1 的字符串没有 bigram，永远得 0。
     */
    private fun dice(a: String, b: String): Float {
        if (a.isEmpty() || b.isEmpty()) return 0f
        if (a == b) return 1f
        val bigramsA = bigrams(a).sorted()
        val bigramsB = bigrams(b).sorted()

        var i = 0
        var j = 0
        var intersect = 0
        while (i < bigramsA.size && j < bigramsB.size) {
            val compare = bigramsA[i].compareTo(bigramsB[j])
            when {
                compare == 0 -> {
                    intersect++
                    i++
                    j++
                }
                compare < 0 -> i++
                else -> j++
            }
        }
        return (2f * intersect / (bigramsA.size + bigramsB.size)).coerceIn(0f, 1f)
    }

    private fun bigrams(text: String): List<String> =
        if (text.length < 2) listOf(text)
        else (0 until text.length - 1).map { text.substring(it, it + 2) }

    /** 去掉组合附加符（`é` → `e`、`ü` → `u`），保留其余字符。 */
    private fun stripCombiningMarks(text: String): String {
        val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
        val builder = StringBuilder(decomposed.length)
        for (char in decomposed) {
            if (Character.getType(char) != Character.NON_SPACING_MARK.toInt()) {
                builder.append(char)
            }
        }
        return builder.toString()
    }

    /** `A/B`、`A、B`、`A feat. B`、`A & B` 都要拆开。 */
    private fun splitArtists(raw: String): List<String> = raw
        .split(ARTIST_SEPARATORS)
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    /** 这些值等同于「没有元数据」：MediaStore 与常见中文播放器各有一套写法。 */
    private fun isPlaceholder(value: String): Boolean =
        UNKNOWN_VALUES.contains(value.trim().lowercase())

    // ---------------------------------------------------------------- 缺失判定

    /** 空 / 占位值 / 与文件名同名的标题，都算「信息不全」。 */
    fun isMissingTitle(song: Song): Boolean = isPlaceholder(song.title) || titleLooksLikeFileName(song)

    fun isMissingArtist(song: Song): Boolean = isPlaceholder(song.artist)

    fun isMissingAlbum(song: Song): Boolean = isPlaceholder(song.album)

    fun missingFields(song: Song): Set<ScrapeField> = buildSet {
        if (isMissingTitle(song)) add(ScrapeField.TITLE)
        if (isMissingArtist(song)) add(ScrapeField.ARTIST)
        if (isMissingAlbum(song)) add(ScrapeField.ALBUM)
    }

    /**
     * 拿去搜索的版本：抹掉占位值，并把「标题其实抄自文件名」的那条拆成 曲名 + 艺术家。
     *
     * 扫描器在文件没有标题标签时用文件名当标题，`周杰伦 - 稻香` 会原样拼进搜索词，平台侧把它当成
     * 一首叫「周杰伦 - 稻香」的歌 —— 一条都搜不到。这里按 ` - ` 拆一次，**本地已有的真实标签不覆盖**：
     * 艺术家只在缺失时才用文件名里的那一段。
     *
     * 只影响搜索关键词，不写回曲库：[MetadataScraperRepositoryImpl] 的 `apply` 用的仍是原 [Song]。
     */
    fun searchSong(song: Song): Song {
        val base = song.copy(
            artist = if (isMissingArtist(song)) "" else song.artist,
            album = if (isMissingAlbum(song)) "" else song.album
        )
        if (!titleLooksLikeFileName(song)) return base

        val fileName = song.path.substringAfterLast('/').substringBeforeLast('.')
        val stripped = fileName.replace(LEADING_TRACK_NO, "").trim()
        if (stripped.isEmpty()) return base

        val parts = stripped.split(FILE_NAME_SEPARATOR, limit = 2)
        val artistPart = parts.getOrNull(0)?.trim().orEmpty()
        val titlePart = parts.getOrNull(1)?.trim().orEmpty()

        // 拆不出「艺术家 - 曲名」时，至少把曲号剥掉，别让 `01 - ` 参与检索。
        if (artistPart.isEmpty() || titlePart.isEmpty()) return base.copy(title = stripped)

        return base.copy(
            title = titlePart,
            artist = if (isMissingArtist(song)) artistPart else song.artist
        )
    }

    /**
     * 标题等于文件名（去掉扩展名与开头的曲号）—— 扫描器在文件没有标题标签时就是这么填的，
     * 界面上看着"有标题"，其实是从文件名抄来的。
     */
    private fun titleLooksLikeFileName(song: Song): Boolean {
        val name = song.path.substringAfterLast('/').substringBeforeLast('.')
        if (name.isBlank()) return false
        val stripped = name.replace(LEADING_TRACK_NO, "").trim()
        // 两侧都剥掉曲号：文件名是 `01 - 稻香`、标签抄成了 `01 - 稻香` 时也要认出来。
        val title = song.title.trim().replace(LEADING_TRACK_NO, "").trim()
        return title.isNotEmpty() &&
            title.equals(stripped, ignoreCase = true) &&
            song.title.contains(Regex("""[\s_\-]"""))
    }

    private const val MIN_PARTIAL_ARTIST_LENGTH = 3

    private val SUFFIX_BRACKETS = Regex("""[\(\[\{【（〔][^)\]】）〕]*[)\]】）〕]""")
    private val FEAT_SUFFIX = Regex("""\b(feat|ft|featuring|with)\b\.?.*$""", RegexOption.IGNORE_CASE)
    private val LEADING_TRACK_NO = Regex("""^\s*\d{1,3}\s*[-.、)）]\s*""")
    /** `Song - Live`、`Song – Remastered 2011`：要求两侧有空格，`Jay-Z` 不受影响。 */
    private val DASH_VERSION_SUFFIX = Regex("""\s+[-–—]\s+.*$""")
    private val VERSION_WORDS = Regex(
        """\b(live|remaster(?:ed)?|radio edit|album version|instrumental|karaoke|mono|stereo|acoustic|demo)\b|现场|演唱会|伴奏|纯音乐|翻唱|不插电""",
        RegexOption.IGNORE_CASE
    )
    private val NON_WORD = Regex("""[^\p{L}\p{N}]""")
    /** 文件名里的「艺术家 - 曲名」分隔：两侧必须有空格，`Jay-Z` 不受影响。 */
    private val FILE_NAME_SEPARATOR = Regex("""\s+[-–—]\s+""")
    private val ARTIST_SEPARATORS = Regex(
        """[、,，&/;；+·]|\b(feat|ft|featuring|with)\b\.?""",
        RegexOption.IGNORE_CASE
    )

    /** 这些值等同于「没有元数据」：MediaStore 与常见中文播放器各有一套写法。 */
    private val UNKNOWN_VALUES = setOf(
        "", "<unknown>", "unknown", "unknown artist", "unknown album",
        "未知", "未知艺术家", "未知歌手", "未知专辑", "未知作者", "佚名", "无"
    )
}
