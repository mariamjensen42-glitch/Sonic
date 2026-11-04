package com.cycling.core.lyrics.autosync

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.LongBuffer
import timber.log.Timber

/**
 * 中文 `fa-zh` 推理：PCM + 文本 token 数进，逐 token 时间出。
 *
 * 它故意**不是** [OnnxCtcEngine]：中文包是 monotonic-alignment/CIF 模型，多一个 `token_num`
 * 输入、输出是 `us_alphas` / `us_peaks`，由 [ZhCifPostprocess] 解码。喂给 CTC 的 Viterbi
 * 只会得到没有意义的结果。
 */
internal class ZhAlignmentEngine private constructor(
    val manifest: AutoSyncManifest,
    private val tokenNumName: String,
    private val session: OrtSession,
    private val environment: OrtEnvironment,
) : AutoCloseable {

    private var scratch: FloatBuffer = allocateFloats(1)

    private fun allocateFloats(samples: Int): FloatBuffer =
        ByteBuffer.allocateDirect(samples * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()

    /**
     * @return 每个文本 token 一个 span；输出无法转成可用时间轴时返回 null（调用方保留行级时间）。
     */
    @Synchronized
    fun alignWindow(pcm: FloatArray, tokenIds: List<Int>): List<ZhCifPostprocess.TokenSpan>? {
        if (tokenIds.isEmpty() || pcm.isEmpty()) return null
        if (scratch.capacity() < pcm.size) scratch = allocateFloats(pcm.size)
        scratch.clear()
        scratch.put(pcm)
        scratch.rewind()
        scratch.limit(pcm.size)

        // token_num 比实际 token 多一：模型侧留了一个边界位置。
        val tokenNum = LongBuffer.wrap(longArrayOf(tokenIds.size.toLong() + 1L))
        OnnxTensor.createTensor(environment, scratch, longArrayOf(1, pcm.size.toLong())).use { audio ->
            OnnxTensor.createTensor(environment, tokenNum, longArrayOf(1)).use { count ->
                val inputs = HashMap<String, OnnxTensor>(2)
                inputs[manifest.inputName] = audio
                inputs[tokenNumName] = count
                session.run(inputs).use { result ->
                    val alphas = readVector(result, "us_alphas") ?: return null
                    val peaks = readVector(result, "us_peaks") ?: return null
                    return ZhCifPostprocess.tokens(alphas, peaks, tokenIds.size)
                        .takeIf { it.isNotEmpty() }
                }
            }
        }
    }

    private fun readVector(result: OrtSession.Result, name: String): FloatArray? {
        val value = result.get(name).orElse(null) as? OnnxTensor ?: return null
        val shape = value.info.shape
        val length = shape.fold(1L) { acc, dim -> acc * dim }.toInt()
        val data = FloatArray(length)
        value.floatBuffer.get(data)
        return data
    }

    override fun close() {
        runCatching { session.close() }
    }

    companion object {
        fun open(path: String, manifest: AutoSyncManifest): ZhAlignmentEngine? {
            val tokenNumName = manifest.tokenCountName ?: return null
            if (manifest.tokens.isEmpty()) return null
            return runCatching {
                val environment = OrtEnvironment.getEnvironment()
                val options = OrtSession.SessionOptions().apply {
                    setIntraOpNumThreads(2)
                    setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                }
                ZhAlignmentEngine(
                    manifest = manifest,
                    tokenNumName = tokenNumName,
                    session = environment.createSession(path, options),
                    environment = environment,
                )
            }.onFailure { Timber.w(it, "autosync: cannot open Chinese model at %s", path) }
                .getOrNull()
        }
    }
}
