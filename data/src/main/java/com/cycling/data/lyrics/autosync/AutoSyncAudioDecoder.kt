package com.cycling.data.lyrics.autosync

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.SystemClock
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber

/**
 * 在播放线程之外解码，并把抗混叠的单声道 PCM 流式写进临时文件。
 *
 * 之所以不用 ExoPlayer：这里要的是「文件 → 指定区间的 16 kHz 单声道浮点」，而 ExoPlayer
 * 的输出是播放语义（音效、音量、变速全在里面）。MediaCodec 直连 MediaExtractor 更短也更准。
 */
internal object AutoSyncAudioDecoder {

    suspend fun decode(
        file: File,
        targetSampleRate: Int = 16_000,
        startMs: Long = 0L,
        endMs: Long = Long.MAX_VALUE,
        timeoutMs: Long = 20_000L,
        shouldContinue: (suspend () -> Boolean)? = null,
        mp3FramesPerBuffer: Int = 16,
    ): AutoSyncPcmFile {
        require(targetSampleRate > 0 && startMs >= 0L && endMs > startMs)
        require(mp3FramesPerBuffer in 1..16)
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        val temporary = File.createTempFile("autosync-pcm-", ".tmp", file.parentFile)
        var published = false
        val worker = HandlerThread("SonicAutoSyncDecode", Process.THREAD_PRIORITY_DEFAULT)
        try {
            worker.start()
            extractor.setDataSource(file.absolutePath)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: error("autosync: source has no audio track")
            extractor.selectTrack(track)
            val inputFormat = extractor.getTrackFormat(track)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: error("audio MIME unavailable")
            // Android 的 MP3 seek 估算保不住样本级原点（加了 preroll 也不行），
            // 所以 MP3 从头解、只留需要的；其他带索引的容器可以 seek + 短预热。
            if (startMs > 0L && mime != "audio/mpeg") {
                extractor.seekTo((startMs - 1000L).coerceAtLeast(0L) * 1000L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }
            val decoder = MediaCodec.createDecoderByType(mime)
            codec = decoder
            // AOSP 的 c2.android.mp3.decoder 明确支持一个输入缓冲里放多帧；
            // 其他解码器保持一帧一个 access unit，它们的契约不保证支持拼接包。
            val batchSize = if (mime == "audio/mpeg" && decoder.name == "c2.android.mp3.decoder") {
                mp3FramesPerBuffer
            } else {
                1
            }
            val packet = if (batchSize > 1) ByteBuffer.allocate(8192) else null
            var inputEnded = false
            var sourceRate = inputFormat.intOr(MediaFormat.KEY_SAMPLE_RATE, 44_100)
            var channels = inputFormat.intOr(MediaFormat.KEY_CHANNEL_COUNT, 2)
            var encoding = AudioFormat.ENCODING_PCM_16BIT
            var samples = 0
            val startedAt = SystemClock.elapsedRealtime()
            val completion = CompletableDeferred<Unit>()

            FileOutputStream(temporary).channel.use { output ->
                val bytes = ByteBuffer.allocate(4096 * Float.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
                var resampler: AutoSyncStreamingResampler? = null
                val converter = PcmConverter()
                fun resampler(): AutoSyncStreamingResampler = resampler ?: AutoSyncStreamingResampler(
                    sourceRate, targetSampleRate,
                ) { block, size ->
                    bytes.clear()
                    bytes.asFloatBuffer().put(block, 0, size)
                    bytes.limit(size * Float.SIZE_BYTES)
                    while (bytes.hasRemaining()) output.write(bytes)
                    samples += size
                }.also { resampler = it }

                decoder.setCallback(object : MediaCodec.Callback() {
                    override fun onInputBufferAvailable(codec: MediaCodec, index: Int) {
                        if (inputEnded || completion.isCompleted) return
                        try {
                            val buffer = checkNotNull(codec.getInputBuffer(index))
                            buffer.clear()
                            val pts = extractor.sampleTime
                            var size = 0
                            for (frame in 0 until batchSize) {
                                val framePts = extractor.sampleTime
                                // 多喂一点过请求的结尾，冲掉解码器延迟；只有裁过的输出会进 PCM 文件。
                                val read = if (framePts < 0L ||
                                    (endMs != Long.MAX_VALUE && framePts >= endMs * 1000L + 500_000L)
                                ) {
                                    -1
                                } else {
                                    extractor.readSampleData(packet ?: buffer, if (packet == null) size else 0)
                                }
                                if (read < 0) break
                                if (size + read > buffer.capacity()) {
                                    check(size > 0) { "compressed frame exceeds codec input capacity" }
                                    break // 不推进：这个包属于下一个缓冲。
                                }
                                if (packet != null) {
                                    packet.position(0)
                                    packet.limit(read)
                                    buffer.put(packet)
                                    packet.clear()
                                }
                                size += read
                                extractor.advance()
                            }
                            if (size == 0) {
                                codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputEnded = true
                            } else {
                                codec.queueInputBuffer(index, 0, size, pts, 0)
                            }
                        } catch (error: Throwable) {
                            completion.completeExceptionally(error)
                        }
                    }

                    override fun onOutputFormatChanged(codec: MediaCodec, format: MediaFormat) {
                        try {
                            val newRate = format.intOr(MediaFormat.KEY_SAMPLE_RATE, sourceRate)
                            check(resampler == null || newRate == sourceRate) {
                                "audio sample rate changed mid-stream"
                            }
                            sourceRate = newRate
                            channels = format.intOr(MediaFormat.KEY_CHANNEL_COUNT, channels)
                            encoding = format.intOr(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                        } catch (error: Throwable) {
                            completion.completeExceptionally(error)
                        }
                    }

                    override fun onOutputBufferAvailable(
                        codec: MediaCodec,
                        index: Int,
                        info: MediaCodec.BufferInfo,
                    ) {
                        if (completion.isCompleted) return
                        try {
                            try {
                                if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                                    val buffer = checkNotNull(codec.getOutputBuffer(index))
                                    buffer.position(info.offset)
                                    buffer.limit(info.offset + info.size)
                                    converter.consume(
                                        buffer.slice().order(ByteOrder.LITTLE_ENDIAN),
                                        channels,
                                        encoding,
                                        sourceRate,
                                        info.presentationTimeUs,
                                        startMs,
                                        endMs,
                                        resampler(),
                                    )
                                }
                            } finally {
                                codec.releaseOutputBuffer(index, false)
                            }
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                resampler?.finish()
                                completion.complete(Unit)
                            }
                        } catch (error: Throwable) {
                            completion.completeExceptionally(error)
                        }
                    }

                    override fun onError(codec: MediaCodec, error: MediaCodec.CodecException) {
                        completion.completeExceptionally(error)
                    }
                }, Handler(worker.looper))

                try {
                    decoder.configure(inputFormat, null, null, 0)
                    decoder.start()
                    withTimeout(timeoutMs) {
                        while (!completion.isCompleted) {
                            currentCoroutineContext().ensureActive()
                            if (shouldContinue?.invoke() == false) {
                                throw CancellationException("autosync cancelled")
                            }
                            withTimeoutOrNull(500L) { completion.await() }
                        }
                        completion.await()
                    }
                } finally {
                    // 先停回调，再关输出流与 extractor。
                    runCatching { decoder.stop() }
                    runCatching { decoder.release() }
                    codec = null
                }
            }
            Timber.i("autosync: PCM ready samples=$samples in ${SystemClock.elapsedRealtime() - startedAt}ms")
            return AutoSyncPcmFile(temporary, samples, targetSampleRate).also { published = true }
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            extractor.release()
            if (!published) temporary.delete()
            worker.quitSafely()
        }
    }

    private fun MediaFormat.intOr(key: String, fallback: Int): Int =
        if (containsKey(key)) getInteger(key) else fallback

    /** 复用块缓冲；绝不会分配与歌曲时长成正比的数组。 */
    private class PcmConverter {
        private var shorts = ShortArray(0)
        private var floats = FloatArray(0)
        private var mono = FloatArray(0)
        private var framesWritten = 0L
        private val silence = FloatArray(4096)

        fun consume(
            buffer: ByteBuffer,
            channels: Int,
            encoding: Int,
            rate: Int,
            ptsUs: Long,
            startMs: Long,
            endMs: Long,
            resampler: AutoSyncStreamingResampler,
        ) {
            require(channels > 0)
            val bytesPerSample = when (encoding) {
                AudioFormat.ENCODING_PCM_FLOAT -> 4
                AudioFormat.ENCODING_PCM_16BIT -> 2
                AudioFormat.ENCODING_PCM_8BIT -> 1
                else -> error("unsupported PCM encoding $encoding")
            }
            val frames = buffer.remaining() / (bytesPerSample * channels)
            // MediaExtractor 会 seek 到请求区间之前的关键帧，所以按输出 PTS 裁，
            // 而不是按输入包裁 —— 否则整首歌的时间轴会整体偏移。
            var first = frameAt(startMs * 1000L - ptsUs, rate).coerceIn(0L, frames.toLong()).toInt()
            val last = if (endMs == Long.MAX_VALUE) {
                frames
            } else {
                frameAt(endMs * 1000L - ptsUs, rate).coerceIn(0L, frames.toLong()).toInt()
            }
            if (last <= first) return
            // gapless trimming 会把第一个输出 PTS 往前推：PCM 文件仍锚在 startMs，
            // 真实空隙补静音，重叠部分丢掉。
            val origin = ((ptsUs - startMs * 1000L) * rate.toDouble() / 1_000_000.0).roundToLong()
            val nextFrame = origin + first
            if (nextFrame > framesWritten) {
                var gap = nextFrame - framesWritten
                while (gap > 0L) {
                    val size = minOf(gap, silence.size.toLong()).toInt()
                    resampler.append(silence, size)
                    framesWritten += size
                    gap -= size
                }
            } else if (nextFrame < framesWritten) {
                first += minOf(framesWritten - nextFrame, (last - first).toLong()).toInt()
            }
            if (last <= first) return
            val values = frames * channels
            if (mono.size < last - first) mono = FloatArray(last - first)
            when (encoding) {
                AudioFormat.ENCODING_PCM_16BIT -> {
                    if (shorts.size < values) shorts = ShortArray(values)
                    buffer.asShortBuffer().get(shorts, 0, values)
                    for (frame in first until last) {
                        var sum = 0f
                        for (channel in 0 until channels) sum += shorts[frame * channels + channel]
                        mono[frame - first] = sum / (32768f * channels)
                    }
                }
                AudioFormat.ENCODING_PCM_FLOAT -> {
                    if (floats.size < values) floats = FloatArray(values)
                    buffer.asFloatBuffer().get(floats, 0, values)
                    for (frame in first until last) {
                        var sum = 0f
                        for (channel in 0 until channels) {
                            sum += floats[frame * channels + channel].coerceIn(-1f, 1f)
                        }
                        mono[frame - first] = sum / channels
                    }
                }
                else -> {
                    for (frame in first until last) {
                        var sum = 0f
                        for (channel in 0 until channels) {
                            sum += (buffer.get(frame * channels + channel).toInt() and 255) - 128
                        }
                        mono[frame - first] = sum / (128f * channels)
                    }
                }
            }
            resampler.append(mono, last - first)
            framesWritten += last - first
        }

        private fun frameAt(deltaUs: Long, rate: Int): Long =
            // 缓冲 PTS 是整数微秒，反推样本栅格时四舍五入，避免仅仅因为这点损失丢帧。
            if (deltaUs <= 0L) 0L else (deltaUs * rate + 500_000L) / 1_000_000L
    }
}
