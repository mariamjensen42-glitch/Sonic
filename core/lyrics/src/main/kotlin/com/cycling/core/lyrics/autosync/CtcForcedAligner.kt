package com.cycling.core.lyrics.autosync

/**
 * CTC 强制对齐（Viterbi）。
 *
 * 与 MeloX-AutoSync `src/autosync/alignment/ctc.py::forced_align` 逐行对齐：状态布局、
 * `-1e30` 的哨兵值、以及「并列取先者（stay 优于 advance）」的 tie-break 都保持一致，
 * 两份实现的每个 span 必须相同。
 */
internal object CtcForcedAligner {

    /** 与参考实现相同的哨兵值；`-inf` 参与运算会变 NaN，所以不用真 -inf。 */
    const val NEG_INF: Double = -1e30

    /** 单个 token 占超过这个比例的帧视为塌缩：模型没区分开，DP 把整段塞进了一个状态。 */
    private const val MAX_SPAN_FRACTION = 0.5

    data class Span(
        val token: Int,
        /** 含端点的帧下标。 */
        val startFrame: Int,
        val endFrame: Int,
        /** 该 token 占用帧上的平均对数概率。 */
        val score: Double,
    ) {
        val numFrames: Int get() = endFrame - startFrame + 1
    }

    data class Alignment(
        val spans: List<Span?>,
        val totalLogProb: Double,
        val feasible: Boolean,
        val requiredFrames: Int,
        val reasons: List<String>,
        val meanScore: Double,
    )

    /**
     * CTC 规则下发出 [targets] 至少需要多少帧：每个 token 至少一帧，
     * 每两个**相同的相邻** token 之间还要插一个 blank。
     */
    fun minimumFrames(targets: List<Int>): Int {
        if (targets.isEmpty()) return 0
        var extra = 0
        for (k in 0 until targets.size - 1) {
            if (targets[k] == targets[k + 1]) extra++
        }
        return targets.size + extra
    }

    /**
     * @param logProbs `T x C` 对数概率（通常是 logits 做 log-softmax 之后），外层是帧。
     * @param targets 目标 token id，不含 blank。
     * @param blank CTC blank 的下标。
     */
    fun align(
        logProbs: Array<DoubleArray>,
        targets: List<Int>,
        blank: Int = 0,
    ): Alignment {
        val t = logProbs.size
        val c = logProbs.firstOrNull()?.size ?: 0
        val n = targets.size
        val required = minimumFrames(targets)

        if (n == 0) {
            return Alignment(emptyList(), 0.0, true, required, emptyList(), 0.0)
        }
        if (c > 0) {
            for (token in targets) {
                require(token in 0 until c) { "target token $token out of range [0, $c)" }
            }
        }
        if (t == 0) {
            return Alignment(
                spans = List(n) { null },
                totalLogProb = NEG_INF,
                feasible = false,
                requiredFrames = required,
                reasons = listOf("no frames (T=0)"),
                meanScore = 0.0,
            )
        }
        if (t < required) {
            return Alignment(
                spans = List(n) { null },
                totalLogProb = NEG_INF,
                feasible = false,
                requiredFrames = required,
                reasons = listOf("too few frames: T=$t < required=$required for $n tokens"),
                meanScore = 0.0,
            )
        }

        // 扩展状态：blank, t0, blank, t1, blank …
        val s = 2 * n + 1
        val ext = IntArray(s) { blank }
        for (k in 0 until n) ext[2 * k + 1] = targets[k]

        var dp = DoubleArray(s) { NEG_INF }
        dp[0] = logProbs[0][ext[0]]
        if (s > 1) dp[1] = logProbs[0][ext[1]]

        // backPtr[frame - 1][state] ∈ {0: stay, 1: 从 s-1 来, 2: 从 s-2 来}
        val backPtr = Array((t - 1).coerceAtLeast(0)) { ByteArray(s) }
        val fromPrev = DoubleArray(s)
        val fromTwo = DoubleArray(s)
        var next = DoubleArray(s)

        for (frame in 1 until t) {
            val prev = dp
            fromPrev[0] = NEG_INF
            for (state in 1 until s) fromPrev[state] = prev[state - 1]
            fromTwo[0] = NEG_INF
            if (s > 1) fromTwo[1] = NEG_INF
            if (s > 2) {
                for (state in 2 until s) {
                    // 跨过 blank 只在两侧 token 不同时合法（相同 token 之间必须有 blank）。
                    fromTwo[state] = if (ext[state] != ext[state - 2]) prev[state - 2] else NEG_INF
                }
            }
            val lp = logProbs[frame]
            for (state in 0 until s) {
                var bestValue = prev[state]
                var idx = 0
                val value2 = fromPrev[state]
                if (value2 > bestValue) {
                    bestValue = value2
                    idx = 1
                }
                val value3 = fromTwo[state]
                if (value3 > bestValue) {
                    bestValue = value3
                    idx = 2
                }
                backPtr[frame - 1][state] = idx.toByte()
                next[state] = bestValue + lp[ext[state]]
            }
            val recycled = dp
            dp = next
            next = recycled
        }

        val total = dp.max()
        val endState = if (s == 1) {
            0
        } else if (dp[s - 1] >= dp[s - 2]) {
            s - 1
        } else {
            s - 2
        }

        val path = IntArray(t)
        var state = endState
        for (frame in t - 1 downTo 0) {
            path[frame] = state
            if (frame > 0) state -= backPtr[frame - 1][state].toInt()
        }

        val spans = ArrayList<Span?>(n)
        val missing = ArrayList<Int>()
        for (k in 0 until n) {
            val tokenState = 2 * k + 1
            var first = -1
            var last = -1
            for (frame in 0 until t) {
                if (path[frame] == tokenState) {
                    if (first < 0) first = frame
                    last = frame
                }
            }
            if (first < 0) {
                spans.add(null)
                missing.add(k)
                continue
            }
            val token = targets[k]
            var sum = 0.0
            for (frame in first..last) sum += logProbs[frame][token]
            spans.add(Span(token, first, last, sum / (last - first + 1)))
        }

        val reasons = ArrayList<String>(4)
        if (!total.isFinite() || total <= NEG_INF / 2) {
            reasons.add("all paths have -inf probability")
        }
        if (missing.isNotEmpty()) {
            reasons.add("${missing.size} token(s) received zero frames: ${missing.take(8)}")
        }
        if (!spansAreMonotonic(spans)) {
            reasons.add("spans are not monotonic")
        }
        reasons.addAll(degeneracyReasons(spans, t))

        val validScores = spans.filterNotNull().map { it.score }
        val meanScore = if (validScores.isEmpty()) 0.0 else validScores.average()
        return Alignment(
            spans = spans,
            totalLogProb = total,
            feasible = reasons.isEmpty(),
            requiredFrames = required,
            reasons = reasons,
            meanScore = meanScore,
        )
    }

    private fun spansAreMonotonic(spans: List<Span?>): Boolean {
        var previousEnd = -1
        for (span in spans) {
            if (span == null) continue
            if (span.startFrame <= previousEnd) return false
            if (span.endFrame < span.startFrame) return false
            previousEnd = span.endFrame
        }
        return true
    }

    private fun degeneracyReasons(spans: List<Span?>, t: Int): List<String> {
        val valid = spans.filterNotNull()
        if (valid.isEmpty() || t <= 0) return listOf("no usable spans")
        val top = valid.maxOf { it.numFrames }
        val fraction = top.toDouble() / t.toDouble()
        return if (valid.size >= 4 && fraction > MAX_SPAN_FRACTION) {
            listOf("collapsed: one token spans ${(fraction * 100).toInt()}% of the audio")
        } else {
            emptyList()
        }
    }

    /** 单帧 logits 的数值稳定 log-softmax。 */
    fun logSoftmax(logits: FloatArray): DoubleArray {
        var max = Float.NEGATIVE_INFINITY
        for (value in logits) if (value > max) max = value
        var sum = 0.0
        for (value in logits) sum += kotlin.math.exp((value - max).toDouble())
        val logSum = kotlin.math.ln(sum)
        return DoubleArray(logits.size) { (logits[it] - max) - logSum }
    }
}
