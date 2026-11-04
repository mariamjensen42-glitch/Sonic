package com.cycling.core.lyrics.autosync

import kotlin.math.floor

/**
 * 中文 `fa-zh` 后处理：`us_alphas` / `us_peaks` → 每个 token 的时间。
 *
 * 与 MeloX-AutoSync `android_export/zh/postprocess_reference.py`（FunASR
 * `ts_prediction_lfr6_standard` 的独立实现）逐行对齐。中文包**不是** CTC 模型，
 * 所以 [CtcForcedAligner] 永远不会用在它上面。
 *
 * 常量由已发布的包冻结（`manifest.json.postprocess`）：TIME_RATE 0.02 s、
 * force_time_shift -1.5、START_END_THRESHOLD 5、MAX_TOKEN_DURATION 12、峰值阈值 1 - 1e-4。
 */
internal object ZhCifPostprocess {

    /** 10.0 * 6 / 1000 / 3：上采样后每帧的秒数。 */
    const val TIME_RATE = 0.02

    private const val START_END_THRESHOLD = 5.0
    private const val MAX_TOKEN_DURATION = 12.0
    private const val FORCE_TIME_SHIFT = -1.5
    private const val PEAK_THRESHOLD = 1.0 - 1e-4

    data class TokenSpan(val startMs: Long, val endMs: Long)

    /**
     * @param alphas `us_alphas`，截到 `T_enc * 3` 个上采样帧。
     * @param peaks `us_peaks`，同样截断。
     * @param tokenCount 文本 token 数（`token_num` 输入减一）。
     * @return 按顺序每个 token 一个 span；输出不可用时为空（调用方保留行级时间）。
     */
    fun tokens(alphasIn: FloatArray, peaksIn: FloatArray, tokenCount: Int): List<TokenSpan> {
        if (tokenCount <= 0 || alphasIn.isEmpty() || peaksIn.isEmpty()) return emptyList()

        var alphas = alphasIn
        var peaks = peaksIn
        var firePlace = firePlace(peaks)
        if (firePlace.size != tokenCount + 1) {
            // 与参考实现一致：先按 token 数把 alpha 质量重新归一，再顺序重算峰值。
            val mass = alphas.sum().toDouble()
            if (mass <= 0.0) return emptyList()
            val scale = mass / (tokenCount + 1)
            alphas = FloatArray(alphas.size) { (alphas[it] / scale).toFloat() }
            peaks = cifWoHidden(alphas)
            firePlace = firePlace(peaks)
        }
        if (firePlace.isEmpty()) return emptyList()

        val numFrames = peaks.size.toDouble()
        val starts = ArrayList<Double>(tokenCount + 2)
        val ends = ArrayList<Double>(tokenCount + 2)
        val silence = ArrayList<Boolean>(tokenCount + 2)

        if (firePlace[0] > START_END_THRESHOLD) {
            starts.add(0.0)
            ends.add(firePlace[0] * TIME_RATE)
            silence.add(true)
        }

        for (index in 0 until firePlace.size - 1) {
            starts.add(firePlace[index] * TIME_RATE)
            ends.add(firePlace[index + 1] * TIME_RATE)
            silence.add(false)
            if (firePlace[index + 1] - firePlace[index] > MAX_TOKEN_DURATION) {
                // 单个 token 不得占超过 MAX_TOKEN_DURATION 帧：多出来的部分变成显式静音，
                // 而不是把这个 token 拉长。
                val split = firePlace[index] + MAX_TOKEN_DURATION
                ends[ends.size - 1] = split * TIME_RATE
                starts.add(split * TIME_RATE)
                ends.add(firePlace[index + 1] * TIME_RATE)
                silence.add(true)
            }
        }
        if (starts.isEmpty()) return emptyList()

        if (numFrames - firePlace.last() > START_END_THRESHOLD) {
            val tail = (numFrames + firePlace.last()) * 0.5
            ends[ends.size - 1] = tail * TIME_RATE
            starts.add(tail * TIME_RATE)
            ends.add(numFrames * TIME_RATE)
            silence.add(true)
        } else {
            ends[ends.size - 1] = numFrames * TIME_RATE
        }

        val result = ArrayList<TokenSpan>(tokenCount)
        for (index in starts.indices) {
            if (silence[index]) continue
            result.add(
                TokenSpan(
                    startMs = (starts[index] * 1000.0).toLong(),
                    endMs = (ends[index] * 1000.0).toLong(),
                )
            )
        }
        return result
    }

    /** 越过阈值的峰值下标，整体平移固定的 -1.5。 */
    private fun firePlace(peaks: FloatArray): DoubleArray {
        val hits = ArrayList<Double>(peaks.size)
        for (index in peaks.indices) {
            if (peaks[index] >= PEAK_THRESHOLD) hits.add(index + FORCE_TIME_SHIFT)
        }
        return hits.toDoubleArray()
    }

    /**
     * 顺序 CIF 积分器（参考实现的 `cif_wo_hidden_loop`）：累计和越过阈值就触发，
     * 并把累计和精确减去一个阈值，于是报出的是触发后的余量。
     */
    private fun cifWoHidden(alphas: FloatArray): FloatArray {
        val fires = FloatArray(alphas.size)
        var integrate = 0.0
        for (index in alphas.indices) {
            integrate += alphas[index]
            fires[index] = integrate.toFloat()
            if (integrate >= PEAK_THRESHOLD) integrate -= PEAK_THRESHOLD
        }
        return fires
    }

    /** [cifWoHidden] 的闭式等价写法，留作交叉校验。 */
    internal fun cifWoHiddenClosedForm(alphas: FloatArray): FloatArray {
        val fires = FloatArray(alphas.size)
        var sum = 0.0
        var completedBefore = 0.0
        for (index in alphas.indices) {
            sum += alphas[index]
            fires[index] = (sum - completedBefore * PEAK_THRESHOLD).toFloat()
            completedBefore = floor(sum / PEAK_THRESHOLD)
        }
        return fires
    }
}
