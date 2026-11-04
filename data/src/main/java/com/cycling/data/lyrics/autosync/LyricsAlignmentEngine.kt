package com.cycling.data.lyrics.autosync

import android.content.Context
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import timber.log.Timber

/** 送进对齐引擎的一行：只要文本、起止时间和它在原文档里的下标。 */
internal data class AlignmentInputLine(
    val index: Int,
    val text: String,
    val startMs: Int,
    val endMs: Int,
)

/**
 * 把「只有行级时间」的歌词升级成逐字时间轴。全程在本机：解码 → 推理 → 对齐 → 缓存。
 *
 * **任何一行失败都原样保留行级时间**，绝不编时间：模型没把握的行不出现在结果里，
 * 由调用方决定那一行继续按行高亮。
 */
internal class LyricsAlignmentEngine(private val context: Context) {

    /**
     * @param installed 已安装模型的语言集合（`en` / `zh` / `ja`）。
     * @return 生成的时间轴；一条都没对上时返回 null。
     */
    suspend fun align(
        audioFile: File,
        lines: List<AlignmentInputLine>,
        installed: Set<String>,
        onProgress: (Float) -> Unit = {},
    ): AlignmentTimeline? {
        if (lines.isEmpty()) return null
        val plan = buildPlan(lines, installed)
        if (plan.isEmpty()) {
            Timber.i("autosync: nothing alignable (installed=%s)", installed)
            return null
        }

        val range = decodeRange(lines)
        val pcm = AutoSyncAudioDecoder.decode(
            file = audioFile,
            targetSampleRate = SAMPLE_RATE,
            startMs = range.first,
            endMs = range.second,
            timeoutMs = (30_000L + (range.second - range.first) / 2).coerceAtMost(180_000L),
        )
        pcm.use {
            return alignRouted(
                lines = lines,
                pcm = pcm,
                range = range,
                plan = plan,
                onProgress = onProgress,
            )
        }
    }

    /** 每行的语言计划；没有对应模型的语言直接不进计划。 */
    private fun buildPlan(
        lines: List<AlignmentInputLine>,
        installed: Set<String>,
    ): List<Pair<Int, LineLanguage>> {
        val plan = ArrayList<Pair<Int, LineLanguage>>(lines.size)
        for (line in lines) {
            if (!AutoSyncText.isAlignable(line.text)) {
                Timber.d("autosync: line %d skipped (credits/instrumental)", line.index)
                continue
            }
            val language = AutoSyncText.detectLineLanguage(line.text)
            if (language == LineLanguage.Unknown) {
                Timber.d(
                    "autosync: line %d skipped (no usable language in %s)",
                    line.index,
                    line.text.take(24),
                )
                continue
            }
            if (language.tag !in installed) {
                Timber.i("autosync: no installed model for %s", language.tag)
                continue
            }
            plan += line.index to language
        }
        return plan
    }

    private suspend fun alignRouted(
        lines: List<AlignmentInputLine>,
        pcm: AutoSyncPcmFile,
        range: Pair<Long, Long>,
        plan: List<Pair<Int, LineLanguage>>,
        onProgress: (Float) -> Unit,
    ): AlignmentTimeline? {
        if (pcm.sampleCount * 1000L / SAMPLE_RATE < MIN_LINE_MS) return null
        val totalMs = range.first + pcm.sampleCount * 1000L / SAMPLE_RATE
        val byIndex = lines.associateBy { it.index }
        val positionByIndex = lines.withIndex().associate { it.value.index to it.index }
        val aligned = LinkedHashMap<Int, List<AlignedUnit>>()
        val enginesUsed = LinkedHashMap<String, String>()
        val planned = plan.size
        var processed = 0
        var lastReported = -1

        // 同一时刻只驻留一个语言模型：按语言分组串行跑，组间把上一个关掉再开下一个。
        val groups = plan.groupBy({ it.second }, { it.first })
            .entries
            .sortedBy { (_, indices) -> indices.first() }

        for ((language, indices) in groups) {
            currentCoroutineContext().ensureActive()
            val handle = openEngine(language) ?: continue
            enginesUsed[language.tag] = handle.label
            try {
                for (index in indices) {
                    currentCoroutineContext().ensureActive()
                    // 进度按「已处理行数 / 计划行数」算，跨语言分组不会回退。
                    processed++
                    val bucket = processed * 100 / planned.coerceAtLeast(1)
                    if (bucket != lastReported) {
                        lastReported = bucket
                        onProgress(bucket / 100f)
                    }
                    val line = byIndex[index] ?: continue
                    val position = positionByIndex[index] ?: continue
                    val window = windowFor(position, lines, totalMs) ?: continue
                    val startSample = ((window.first - range.first) * SAMPLE_RATE / 1000L)
                        .toInt().coerceIn(0, pcm.sampleCount)
                    val endSample = ((window.second - range.first) * SAMPLE_RATE / 1000L)
                        .toInt().coerceIn(startSample, pcm.sampleCount)
                    if (endSample - startSample < SAMPLE_RATE / 10) {
                        Timber.d("autosync: line %d skipped (window shorter than 100ms)", index)
                        continue
                    }
                    val snippet = pcm.readWindow(startSample, endSample)
                    val units = runCatching { handle.alignLine(line.text, snippet) }
                        .onFailure { error ->
                            if (error is CancellationException) throw error
                            Timber.w(error, "autosync: line %d (%s) inference failed", index, language.tag)
                        }
                        .getOrNull()
                    if (units.isNullOrEmpty()) continue
                    val windowed = sanitize(units, snippet.size * 1000L / SAMPLE_RATE)
                    if (windowed.isEmpty()) continue
                    aligned[index] = windowed.map {
                        AlignedUnit(it.text, window.first + it.startMs, window.first + it.endMs)
                    }
                }
            } finally {
                handle.close()
            }
        }

        if (aligned.isEmpty()) {
            Timber.i("autosync: alignment produced nothing usable")
            return null
        }
        return AlignmentTimeline(
            language = enginesUsed.keys.sorted().joinToString("+"),
            engine = enginesUsed.entries.joinToString("+") { "${it.key}:${it.value}" },
            lines = aligned,
            sourceHash = "",
            createdAtMs = System.currentTimeMillis(),
        )
    }

    // ---------------------------------------------------------------- 引擎

    private interface LineEngineHandle {
        val label: String
        /** 窗口相对毫秒的单元；模型拒绝时返回空。 */
        fun alignLine(text: String, snippet: FloatArray): List<AlignedUnit>
        fun close()
    }

    private fun openEngine(language: LineLanguage): LineEngineHandle? {
        val manifest = AutoSyncModelStore.manifest(context, language.tag) ?: return null
        val path = AutoSyncModelStore.modelPath(context, language.tag) ?: return null
        return when (language) {
            LineLanguage.En -> OnnxCtcEngine.open(path, manifest)?.let { CtcHandle(it) }
            LineLanguage.Ja -> OnnxCtcEngine.open(path, manifest)?.let { JaHandle(it) }
            LineLanguage.Zh -> ZhAlignmentEngine.open(path, manifest)?.let { ZhHandle(it) }
            LineLanguage.Unknown -> null
        }
    }

    /** 英文：归一化 → 字符 token → CTC → 按空格聚成词。 */
    private inner class CtcHandle(private val engine: OnnxCtcEngine) : LineEngineHandle {
        override val label: String get() = engine.manifest.sourceModel
        override fun alignLine(text: String, snippet: FloatArray): List<AlignedUnit> {
            val normalized = AutoSyncText.normalizeEn(text)
            val tokenIds = AutoSyncText.tokenIds(normalized, engine.manifest)
            if (tokenIds.isEmpty()) return emptyList()
            val alignment = engine.alignWindow(snippet, tokenIds)
            if (!alignment.feasible) {
                Timber.i("autosync: CTC alignment not feasible %s", alignment.reasons)
                return emptyList()
            }
            return AutoSyncText.groupWords(
                originalText = text,
                normalized = normalized,
                tokenIds = tokenIds,
                spans = alignment.spans,
                manifest = engine.manifest,
                frameHopSeconds = engine.manifest.frameHopSeconds,
            )
        }

        override fun close() = engine.close()
    }

    /**
     * 日文：假名 → 48 音素 → CTC → 每字符 span。
     *
     * 汉字需要 OpenJTalk + NAIST 词典（MeloX 用 NDK 编了 `.so`），本实现**没有**打包；
     * 这类行会被明确拒绝，不会用「加载成功」冒充「对齐成功」。
     */
    private inner class JaHandle(private val engine: OnnxCtcEngine) : LineEngineHandle {
        override val label: String get() = engine.manifest.sourceModel
        override fun alignLine(text: String, snippet: FloatArray): List<AlignedUnit> {
            val units = JaG2p.units(text) ?: run {
                Timber.i("autosync: Japanese line needs OpenJTalk (kanji/ー/latin); skipped")
                return emptyList()
            }
            val manifest = engine.manifest
            val lookup = HashMap<String, Int>(manifest.tokens.size * 2)
            manifest.tokens.forEachIndexed { index, token -> lookup.putIfAbsent(token, index) }
            // 词表外的音素直接跳过，不要退化成 UNK。
            val ids = ArrayList<Int>(units.size * 2)
            val kept = ArrayList<Int>(units.size * 2)
            units.forEachIndexed { unitIndex, unit ->
                for (phoneme in unit.phonemes) {
                    lookup[phoneme]?.let {
                        ids += it
                        kept += unitIndex
                    }
                }
            }
            if (ids.isEmpty()) return emptyList()
            val alignment = engine.alignWindow(snippet, ids)
            if (!alignment.feasible) {
                Timber.i("autosync: Japanese CTC not feasible %s", alignment.reasons)
                return emptyList()
            }
            val spansByUnit = HashMap<Int, Pair<Int, Int>>(units.size)
            alignment.spans.forEachIndexed { position, span ->
                val unitIndex = kept.getOrNull(position) ?: return@forEachIndexed
                if (span == null) return@forEachIndexed
                val current = spansByUnit[unitIndex]
                spansByUnit[unitIndex] = if (current == null) {
                    span.startFrame to span.endFrame
                } else {
                    current.first to max(current.second, span.endFrame)
                }
            }
            val hop = manifest.frameHopSeconds
            return units.mapIndexedNotNull { unitIndex, unit ->
                val span = spansByUnit[unitIndex] ?: return@mapIndexedNotNull null
                AlignedUnit(
                    text = unit.text,
                    startMs = (span.first * hop * 1000.0).roundToLong(),
                    endMs = ((span.second + 1) * hop * 1000.0).roundToLong(),
                )
            }
        }

        override fun close() = engine.close()
    }

    /** 中文：单字 token → CIF 后处理 → 映射回原文字符。 */
    private inner class ZhHandle(private val engine: ZhAlignmentEngine) : LineEngineHandle {
        override val label: String get() = engine.manifest.sourceModel
        override fun alignLine(text: String, snippet: FloatArray): List<AlignedUnit> {
            if (!ZhText.isAlignableForChinese(text)) {
                Timber.i("autosync: Chinese line refused (mixed script)")
                return emptyList()
            }
            val normalized = ZhText.normalize(text)
            val tokenIds = ZhText.tokenIds(normalized, engine.manifest)
            if (tokenIds.isEmpty()) return emptyList()
            val spans = engine.alignWindow(snippet, tokenIds) ?: return emptyList()
            return chineseUnits(text, normalized, engine.manifest, spans)
        }

        override fun close() = engine.close()
    }

    /**
     * 把 token span 映射回原文的字符。
     *
     * `normalize` 只会删字符，所以贪心扫描就能还原每个归一化字符在原文里的位置。
     * 映射不精确时整行拒绝：时间落不到屏幕上那个字上，就不报。
     */
    private fun chineseUnits(
        original: String,
        normalized: String,
        manifest: AutoSyncManifest,
        spans: List<ZhCifPostprocess.TokenSpan>,
    ): List<AlignedUnit> {
        if (spans.isEmpty() || normalized.isEmpty()) return emptyList()
        val lookup = HashMap<String, Int>(manifest.tokens.size * 2)
        manifest.tokens.forEachIndexed { index, token -> lookup.putIfAbsent(token, index) }
        val keptPositions = ArrayList<Int>(normalized.length)
        for (index in normalized.indices) {
            if (lookup.containsKey(normalized[index].toString())) keptPositions.add(index)
        }
        if (keptPositions.size != spans.size) return emptyList()

        val toOriginal = HashMap<Int, Int>(normalized.length * 2)
        var cursor = 0
        for (index in original.indices) {
            if (cursor < normalized.length && original[index] == normalized[cursor]) {
                toOriginal[cursor] = index
                cursor++
            }
        }
        if (cursor != normalized.length) return emptyList()

        val units = ArrayList<AlignedUnit>(spans.size)
        for (index in spans.indices) {
            val originalIndex = toOriginal[keptPositions[index]] ?: return emptyList()
            val character = original[originalIndex]
            if (character.isWhitespace()) continue
            units.add(AlignedUnit(character.toString(), spans[index].startMs, spans[index].endMs))
        }
        return units
    }

    // ---------------------------------------------------------------- 几何

    private fun decodeRange(lines: List<AlignmentInputLine>): Pair<Long, Long> {
        val first = lines.firstOrNull()?.startMs?.coerceAtLeast(0)?.toLong() ?: 0L
        val last = lines.lastOrNull()?.endMs?.coerceAtLeast(first.toInt())?.toLong() ?: first
        val start = (first - RANGE_LEAD_MS).coerceAtLeast(0L)
        val end = last + RANGE_TAIL_MS
        return start to end.coerceAtLeast(start + 1_000L)
    }

    /**
     * 一行的音频窗口，与参考引擎一致：从这一行的时间戳到下一行开始，两边各留 padding
     * 但不越界，并封顶，避免把很长的器乐尾段喂给模型。
     */
    private fun windowFor(
        position: Int,
        lines: List<AlignmentInputLine>,
        totalMs: Long,
    ): Pair<Long, Long>? {
        val line = lines[position]
        val nextStart = lines.getOrNull(position + 1)?.startMs?.toLong()
        var start = max(0L, line.startMs - PADDING_MS)
        var end = min(nextStart?.takeIf { it > line.startMs } ?: totalMs, totalMs)
        end = min(totalMs, end + PADDING_MS)
        if (end - line.startMs > MAX_LINE_MS) end = min(totalMs, line.startMs + MAX_LINE_MS)
        if (end <= start) end = min(totalMs, start + MAX_LINE_MS)
        if (end - start < MIN_LINE_MS) return null
        return start to end
    }

    /** 把单元夹进窗口，并强制单调、时长大于零。 */
    private fun sanitize(units: List<AlignedUnit>, windowMs: Long): List<AlignedUnit> {
        if (units.isEmpty()) return units
        val result = ArrayList<AlignedUnit>(units.size)
        var lastEnd = 0L
        units.forEach { unit ->
            var start = unit.startMs.coerceIn(0L, windowMs)
            var end = unit.endMs.coerceIn(0L, windowMs)
            if (end < start) {
                val swap = start
                start = end
                end = swap
            }
            if (start < lastEnd) start = lastEnd
            if (end <= start) end = min(windowMs, start + 10L)
            if (end <= start) return@forEach
            result.add(AlignedUnit(unit.text, start, end))
            lastEnd = end
        }
        return result
    }

    private companion object {
        const val SAMPLE_RATE = 16_000
        const val PADDING_MS = 300L
        const val MAX_LINE_MS = 12_000L
        const val MIN_LINE_MS = 250L
        const val RANGE_LEAD_MS = 5_000L
        const val RANGE_TAIL_MS = 15_000L
    }
}
