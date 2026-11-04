package com.cycling.core.lyrics.autosync

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.Collections
import timber.log.Timber

/**
 * 本地 CTC 声学引擎（ONNX Runtime）。
 *
 * 这里是**唯一**碰模型的地方：喂进一行窗口的 16 kHz 原始 PCM，拿回帧级对数概率交给
 * [CtcForcedAligner]。特征归一化烘在模型图里，所以这边故意不做任何预处理。
 *
 * 推理不出设备、不联网。
 */
internal class OnnxCtcEngine private constructor(
    val manifest: AutoSyncManifest,
    private val session: OrtSession,
    private val environment: OrtEnvironment,
) : AutoCloseable {

    /** 复用的输入缓冲，按见过的最长窗口增长。 */
    private var scratch: FloatBuffer = allocate(1)

    private fun allocate(samples: Int): FloatBuffer =
        ByteBuffer.allocateDirect(samples * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()

    /**
     * 跑一个窗口，返回窗口相对时间的 CTC 对齐。
     * 窗口与行的语义归调用方，这里只管帧。
     */
    @Synchronized
    fun alignWindow(pcm: FloatArray, tokenIds: List<Int>): CtcForcedAligner.Alignment {
        if (tokenIds.isEmpty()) {
            return CtcForcedAligner.align(emptyArray(), emptyList(), manifest.blankId)
        }
        if (scratch.capacity() < pcm.size) scratch = allocate(pcm.size)
        scratch.clear()
        scratch.put(pcm)
        scratch.rewind()
        scratch.limit(pcm.size)

        OnnxTensor.createTensor(environment, scratch, longArrayOf(1, pcm.size.toLong())).use { input ->
            // singletonMap 而不是 mapOf：ORT 的 run() 要 Map<String, OnnxValue>，
            // Kotlin 的不变型 Map<String, OnnxTensor> 推不过去。
            session.run(Collections.singletonMap(manifest.inputName, input)).use { result ->
                return CtcForcedAligner.align(readLogProbs(result), tokenIds, manifest.blankId)
            }
        }
    }

    private fun readLogProbs(result: OrtSession.Result): Array<DoubleArray> {
        val preferred = result.get(manifest.logProbOutputName).orElse(null)
        if (preferred is OnnxTensor) return flatten(preferred)
        val logits = manifest.logitsOutputName?.let { result.get(it).orElse(null) }
        if (logits is OnnxTensor) return flattenWithLogSoftmax(logits)
        error("model exposes neither ${manifest.logProbOutputName} nor logits")
    }

    private fun flatten(tensor: OnnxTensor): Array<DoubleArray> {
        val shape = tensor.info.shape
        require(shape.size == 3) { "expected [1, T, V] log-probs, got ${shape.toList()}" }
        val frames = shape[1].toInt()
        val symbols = shape[2].toInt()
        val flat = FloatArray(frames * symbols)
        tensor.floatBuffer.get(flat)
        return Array(frames) { frame ->
            DoubleArray(symbols) { symbol -> flat[frame * symbols + symbol].toDouble() }
        }
    }

    private fun flattenWithLogSoftmax(tensor: OnnxTensor): Array<DoubleArray> {
        val shape = tensor.info.shape
        require(shape.size == 3) { "expected [1, T, V] logits, got ${shape.toList()}" }
        val frames = shape[1].toInt()
        val symbols = shape[2].toInt()
        val flat = FloatArray(frames * symbols)
        tensor.floatBuffer.get(flat)
        val row = FloatArray(symbols)
        return Array(frames) { frame ->
            System.arraycopy(flat, frame * symbols, row, 0, symbols)
            CtcForcedAligner.logSoftmax(row)
        }
    }

    override fun close() {
        runCatching { session.close() }
    }

    companion object {
        /**
         * 打开一个模型。中文的 `fa-zh`（us_alphas/us_peaks）不是 CTC 契约，这里返回 null，
         * 由 [ZhAlignmentEngine] 处理 —— 喂错解码器只会得到无意义的时间。
         */
        fun open(path: String, manifest: AutoSyncManifest): OnnxCtcEngine? {
            if (!manifest.isCtcCompatible) {
                Timber.i("autosync: %s uses a non-CTC contract; skipped", manifest.language)
                return null
            }
            return runCatching {
                val environment = OrtEnvironment.getEnvironment()
                val options = OrtSession.SessionOptions().apply {
                    setIntraOpNumThreads(2)
                    setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                }
                val session = environment.createSession(path, options)
                OnnxCtcEngine(manifest, session, environment)
            }.onFailure { Timber.w(it, "autosync: cannot open ONNX model at %s", path) }
                .getOrNull()
        }
    }
}
