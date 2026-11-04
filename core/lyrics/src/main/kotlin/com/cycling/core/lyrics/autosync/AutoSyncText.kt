package com.cycling.core.lyrics.autosync

import java.text.Normalizer
import java.util.Locale
import kotlin.math.roundToLong

/**
 * 文本侧的对齐契约：归一化、token 映射、以及「字符 span → 显示单元」的分组。
 *
 * 与 MeloX-AutoSync `lyrics/normalize.py` + `models/wav2vec2_ctc.py::_align_words` 对齐。
 * tokenizer 行为按 `facebook/wav2vec2-base-960h` 的 `Wav2Vec2CTCTokenizer` 核对过：
 * 空格 → `|`（id 4）、表外字符 → `<unk>`（id 3）、blank = 0。
 */
internal object AutoSyncText {

    private val NON_KEEP = Regex("[^A-Za-z0-9' ]+")
    private val WHITESPACE = Regex("\\s+")
    private val WORD = Regex("[A-Za-z0-9']+")

    private val SPECIAL_TOKENS = setOf("<pad>", "<s>", "</s>", "<unk>", "|", " ")

    /** NFKC → 直引号 → 去掉不支持的标点 → 大写。 */
    fun normalizeEn(text: String): String {
        var value = Normalizer.normalize(text, Normalizer.Form.NFKC)
        value = value.replace('\u2019', '\'').replace('\u2018', '\'')
        value = NON_KEEP.replace(value, " ")
        value = WHITESPACE.replace(value, " ").trim()
        return value.uppercase(Locale.ROOT)
    }

    /**
     * 中日归一化：NFKC 之后只保留 CJK、假名和数字。
     *
     * 拉丁字母是**按包的设计**丢掉的 —— 所以 [ZhText.isAlignableForChinese] 会直接拒绝
     * 混了拉丁的行，而不是悄悄丢字还给出逐字时间。
     */
    fun normalizeCjk(text: String): String {
        val value = Normalizer.normalize(text, Normalizer.Form.NFKC)
        return CJK_KEEP_DROP.replace(value, "")
    }

    private val CJK_KEEP_DROP = Regex(
        "[^\\u3400-\\u4dbf\\u4e00-\\u9fff\\uf900-\\ufaff" +
            "\\u3041-\\u309f\\u30a0-\\u30ff\\uff10-\\uff19\\d]+",
    )

    fun tokenIds(normalized: String, manifest: AutoSyncManifest): List<Int> {
        val lookup = HashMap<String, Int>(manifest.tokens.size * 2)
        manifest.tokens.forEachIndexed { index, token -> lookup.putIfAbsent(token, index) }
        val delimiter = manifest.wordDelimiterId.takeIf { it >= 0 }
            ?: lookup["|"]
            ?: 4
        return normalized.map { character ->
            if (character == ' ') delimiter else lookup[character.toString()] ?: manifest.unkId
        }
    }

    /**
     * 字符 span 按空格聚成显示词：`|`/空格 关闭当前词，其余特殊 token 跳过但**不**关闭，
     * 原文词数与分组数一致时用原文（保留大小写与标点），否则用归一化后的词。
     *
     * @return 相对窗口毫秒。
     */
    fun groupWords(
        originalText: String,
        normalized: String,
        tokenIds: List<Int>,
        spans: List<CtcForcedAligner.Span?>,
        manifest: AutoSyncManifest,
        frameHopSeconds: Double,
    ): List<AlignedUnit> {
        val groups = ArrayList<MutableList<CtcForcedAligner.Span>>()
        var current = ArrayList<CtcForcedAligner.Span>()
        for (index in tokenIds.indices) {
            val token = manifest.tokens.getOrNull(tokenIds[index]) ?: continue
            if (token == "|" || token == " ") {
                if (current.isNotEmpty()) {
                    groups.add(current)
                    current = ArrayList()
                }
                continue
            }
            if (token in SPECIAL_TOKENS) continue
            val span = spans.getOrNull(index) ?: continue
            current.add(span)
        }
        if (current.isNotEmpty()) groups.add(current)
        if (groups.isEmpty()) return emptyList()

        val originalWords = WORD.findAll(originalText).map { it.value }.toList()
        val normalizedWords = normalized.split(' ').filter { it.isNotEmpty() }
        val display = if (originalWords.size == groups.size) originalWords else normalizedWords

        return groups.mapIndexed { index, group ->
            val startSeconds = group.first().startFrame * frameHopSeconds
            // endFrame 是闭区间，+1 才对得上参考实现的结尾。
            val endSeconds = (group.last().endFrame + 1) * frameHopSeconds
            AlignedUnit(
                text = display.getOrNull(index).orEmpty(),
                startMs = (startSeconds * 1000.0).roundToLong(),
                endMs = (endSeconds * 1000.0).roundToLong(),
            )
        }
    }

    /**
     * 单行语言判定，决定这一行送去哪个引擎。
     *
     * 混排的行故意判成 [LineLanguage.Unknown]：两套包都会丢字，宁可保留行级时间也不假装。
     */
    fun detectLineLanguage(text: String): LineLanguage {
        var latin = 0
        var han = 0
        var kana = 0
        for (character in text) {
            val code = character.code
            when {
                character in 'A'..'Z' || character in 'a'..'z' -> latin++
                code in 0x3040..0x30FF -> kana++
                code in 0x4E00..0x9FFF -> han++
            }
        }
        if (kana > 0) return LineLanguage.Ja
        if (latin > 0 && han > 0) return LineLanguage.Unknown
        if (latin > 0) return LineLanguage.En
        if (han > 0) return LineLanguage.Zh
        return LineLanguage.Unknown
    }

    /**
     * 制作信息、纯器乐标记这类行永远不对齐：给没人唱的字附上看起来很自信的时间，
     * 比没有时间更糟。
     */
    fun isAlignable(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.length < 2) return false
        if (trimmed.all { !it.isLetterOrDigit() }) return false
        val lower = trimmed.lowercase(Locale.ROOT)
        if (CREDIT_MARKERS.any { lower.contains(it) }) return false
        if (INSTRUMENTAL_MARKERS.any { lower.contains(it) }) return false
        return true
    }

    private val CREDIT_MARKERS = listOf(
        "作词", "作詞", "作曲", "编曲", "編曲", "制作人", "監製", "监制", "混音", "母带", "母帶",
        "录音", "錄音", "吉他", "贝斯", "貝斯", "鼓 ", "弦乐", "和声", "和聲", "出品", "发行", "發行",
        "produced by", "written by", "composed by", "arranged by", "lyrics by", "music by",
        "mixed by", "mastered by", "recording by", "op:", "sp:", "op：", "sp：",
    )

    private val INSTRUMENTAL_MARKERS = listOf(
        "间奏", "間奏", "前奏", "尾奏", "纯音乐", "純音樂", "instrumental", "[music]", "（music）",
    )
}

/**
 * 中文包自己的文本规则。
 *
 * 包的归一化会丢掉拉丁字母，所以含字母的行无法「完整」对齐 —— 丢掉字母却仍给出整行逐字时间
 * 是错的，这类行保留行级时间。
 */
internal object ZhText {

    private val LATIN = Regex("[A-Za-z]")

    fun isAlignableForChinese(text: String): Boolean {
        if (!AutoSyncText.isAlignable(text)) return false
        // 连一句 "OK" 都会被这个包静默删掉，混排行一律保留行级时间。
        return !LATIN.containsMatchIn(text)
    }

    /** 单字 token；词表里没有的（标点、空格、被丢掉的拉丁）直接跳过。 */
    fun tokenIds(normalized: String, manifest: AutoSyncManifest): List<Int> {
        if (manifest.tokens.isEmpty()) return emptyList()
        val lookup = HashMap<String, Int>(manifest.tokens.size * 2)
        manifest.tokens.forEachIndexed { index, token -> lookup.putIfAbsent(token, index) }
        val ids = ArrayList<Int>(normalized.length)
        for (character in normalized) {
            if (character.isWhitespace()) continue
            lookup[character.toString()]?.let(ids::add)
        }
        return ids
    }

    fun normalize(text: String): String = AutoSyncText.normalizeCjk(text)
}
