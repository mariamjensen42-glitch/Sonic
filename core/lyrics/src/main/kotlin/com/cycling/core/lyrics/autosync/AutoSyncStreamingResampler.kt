package com.cycling.core.lyrics.autosync

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * 零相位、63 抽头抗混叠重采样，工作内存恒定。
 *
 * 只计算输出栅格真正用到的滤波样本；半个核的前瞻在 EOF 用零填充冲掉，不计入时间戳。
 */
internal class AutoSyncStreamingResampler(
    private val sourceRate: Int,
    private val targetRate: Int,
    private val output: (FloatArray, Int) -> Unit,
) {
    init {
        require(sourceRate > 0 && targetRate > 0)
    }

    private val kernel = if (targetRate < sourceRate) lowPassKernel() else null
    private val half = if (kernel == null) 0 else TAPS / 2
    private val history = FloatArray(128)
    private val block = FloatArray(4096)
    private var blockSize = 0
    private var inputCount = 0L
    private var outputCount = 0L
    private var finished = false

    fun append(samples: FloatArray, size: Int = samples.size) {
        check(!finished)
        require(size in 0..samples.size)
        for (index in 0 until size) {
            history[inputCount.toInt() and (history.size - 1)] = samples[index]
            inputCount++
            emitReady(flush = false)
        }
    }

    fun finish() {
        check(!finished)
        emitReady(flush = true)
        flushBlock()
        finished = true
    }

    private fun emitReady(flush: Boolean) {
        val finalCount = if (inputCount == 0L) 0L else
            (inputCount * targetRate / sourceRate).coerceAtLeast(1L)
        while (true) {
            if (flush && outputCount >= finalCount) return
            // 整数运算，避免分数相位漂移。
            val numerator = outputCount * sourceRate
            val base = numerator / targetRate
            val remainder = numerator % targetRate
            val future = base + half + if (remainder == 0L) 0 else 1
            if (!flush && future >= inputCount) return
            val first = filtered(base)
            val value = if (remainder == 0L) first else {
                val second = if (base + 1 < inputCount) filtered(base + 1) else first
                first + (second - first) * (remainder.toFloat() / targetRate)
            }
            block[blockSize++] = value
            outputCount++
            if (blockSize == block.size) flushBlock()
        }
    }

    private fun filtered(index: Long): Float {
        val coefficients = kernel ?: return sample(index)
        var sum = 0f
        for (tap in coefficients.indices) sum += sample(index + tap - half) * coefficients[tap]
        return sum
    }

    private fun sample(index: Long): Float {
        if (index < 0L || index >= inputCount) return 0f
        check(inputCount - index <= history.size) { "resampler history underrun" }
        return history[index.toInt() and (history.size - 1)]
    }

    private fun flushBlock() {
        if (blockSize == 0) return
        output(block, blockSize)
        blockSize = 0
    }

    private fun lowPassKernel(): FloatArray {
        val cutoff = 0.9 * targetRate.toDouble() / sourceRate
        val coefficients = FloatArray(TAPS)
        var sum = 0.0
        for (index in coefficients.indices) {
            val x = index - TAPS / 2
            val sinc = if (abs(x.toDouble()) < 1e-6) cutoff else sin(PI * cutoff * x) / (PI * x)
            val window = 0.54 - 0.46 * cos(2.0 * PI * index / (TAPS - 1))
            coefficients[index] = (sinc * window).toFloat()
            sum += coefficients[index]
        }
        for (index in coefficients.indices) coefficients[index] = (coefficients[index] / sum).toFloat()
        return coefficients
    }

    private companion object {
        const val TAPS = 63
    }
}
