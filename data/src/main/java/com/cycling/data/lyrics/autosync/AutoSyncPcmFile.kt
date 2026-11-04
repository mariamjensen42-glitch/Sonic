package com.cycling.data.lyrics.autosync

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** 临时的 16 kHz 单声道 PCM。堆上永远只保留一个歌词窗口。 */
internal class AutoSyncPcmFile(
    private val file: File,
    val sampleCount: Int,
    val sampleRate: Int,
) : AutoCloseable {
    private val channel = RandomAccessFile(file, "r").channel

    fun readWindow(startSample: Int, endSample: Int): FloatArray {
        require(startSample in 0..sampleCount && endSample in startSample..sampleCount)
        val result = FloatArray(endSample - startSample)
        val bytes = ByteBuffer.allocate(minOf(result.size, 4096) * Float.SIZE_BYTES)
            .order(ByteOrder.LITTLE_ENDIAN)
        channel.position(startSample.toLong() * Float.SIZE_BYTES)
        var offset = 0
        while (offset < result.size) {
            val size = minOf(result.size - offset, 4096)
            bytes.clear()
            bytes.limit(size * Float.SIZE_BYTES)
            while (bytes.hasRemaining()) check(channel.read(bytes) >= 0) { "truncated autosync PCM" }
            bytes.flip()
            bytes.asFloatBuffer().get(result, offset, size)
            offset += size
        }
        return result
    }

    override fun close() {
        try {
            channel.close()
        } finally {
            file.delete()
        }
    }
}
