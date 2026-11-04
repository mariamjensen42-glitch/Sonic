package com.cycling.core.domain.repository

import com.cycling.core.model.lyrics.SyncedLyrics
import com.cycling.core.model.Song

/**
 * 本地模型驱动的逐字歌词对齐（AutoSync）。
 *
 * 输入是一份**只有行级时间**的歌词和一个本地音频文件，输出是把每行拆成逐字 `syllables`
 * 的同一份歌词。整条链路在本机完成：音频解码、ONNX 推理、CTC/CIF 对齐，不联网、不上传。
 *
 * 之所以放在仓库而不是用例：它是「读文件 + 跑模型 + 写缓存」的一次完整 IO 动作，
 * 缓存命中与失效规则必须和引擎在一起。
 */
interface LyricsAlignmentRepository {

    /**
     * 已安装模型的语言标签（`en` / `zh` / `ja` 的子集）。空集合表示功能不可用 ——
     * UI 据此决定要不要把入口摆出来。
     */
    suspend fun installedLanguages(): Set<String>

    /** 模型应该放在哪个目录（给用户看的路径，手动导入用）。 */
    suspend fun modelDirectory(): String

    /**
     * 读取上次生成的缓存。歌词内容或模型版本变了就返回 null。
     *
     * 独立于 [align] 暴露，是因为播放页每次进歌词都想先问一次缓存 —— 那是纯文件读，
     * 不该触发解码。
     */
    suspend fun cached(song: Song, lyrics: SyncedLyrics): SyncedLyrics?

    /**
     * 跑一次对齐并写缓存。
     *
     * @param onProgress 0f..1f；整首解码加推理在真机上约一分钟，进度必须给出去。
     * @return 升级后的歌词；模型缺失、音频不可读、或一条都没对上时返回 null。
     */
    suspend fun align(
        song: Song,
        lyrics: SyncedLyrics,
        onProgress: (Float) -> Unit = {},
    ): SyncedLyrics?
}
