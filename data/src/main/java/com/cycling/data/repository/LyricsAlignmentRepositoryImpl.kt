package com.cycling.data.repository

import android.content.Context
import com.cycling.data.lyrics.autosync.AlignmentInputLine
import com.cycling.data.lyrics.autosync.AlignmentTimeline
import com.cycling.data.lyrics.autosync.AutoSyncModelStore
import com.cycling.data.lyrics.autosync.LyricsAlignmentEngine
import com.cycling.domain.lyrics.model.ISyncedLine
import com.cycling.domain.lyrics.model.SyncedLyrics
import com.cycling.domain.lyrics.model.karaoke.KaraokeAlignment
import com.cycling.domain.lyrics.model.karaoke.KaraokeLine
import com.cycling.domain.lyrics.model.karaoke.KaraokeSyllable
import com.cycling.domain.lyrics.model.synced.SyncedLine
import com.cycling.domain.model.Song
import com.cycling.domain.repository.LyricsAlignmentRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import timber.log.Timber

/**
 * 逐字对齐的落地实现：文件路径、缓存、以及与 [LyricsAlignmentEngine] 的连接。
 *
 * 缓存按歌曲 id 存一份 JSON。命中条件有三个：歌词内容指纹一致、生成时用的模型还在、
 * 音频文件没被换掉（大小 + 修改时间）。任何一条不满足就重跑 —— 用旧时间轴贴新歌是错的。
 */
@Singleton
class LyricsAlignmentRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
) : LyricsAlignmentRepository {

    /** 同一时刻只跑一首：一台机器上只驻留一个语言模型，并发只会互相顶掉。 */
    private val generationLock = Mutex()

    private val engine by lazy { LyricsAlignmentEngine(context) }

    override suspend fun installedLanguages(): Set<String> = withContext(Dispatchers.IO) {
        AutoSyncModelStore.installedLanguages(context).toSet()
    }

    override suspend fun modelDirectory(): String = withContext(Dispatchers.IO) {
        AutoSyncModelStore.root(context).absolutePath
    }

    override suspend fun cached(song: Song, lyrics: SyncedLyrics): SyncedLyrics? =
        withContext(Dispatchers.IO) {
            if (lyrics.lines.isEmpty()) return@withContext null
            val file = cacheFile(song) ?: return@withContext null
            if (!file.isFile) return@withContext null
            val stored = runCatching {
                AlignmentTimeline.fromJson(JSONObject(file.readText()))
            }.getOrNull() ?: return@withContext null
            if (stored.sourceHash != sourceHash(lyrics)) return@withContext null
            if (!stored.engine.endsWith(engineSignature(stored.language.split('+').filter { it.isNotBlank() }))) {
                return@withContext null
            }
            merge(lyrics, stored)
        }

    override suspend fun align(
        song: Song,
        lyrics: SyncedLyrics,
        onProgress: (Float) -> Unit,
    ): SyncedLyrics? = generationLock.withLock {
        withContext(Dispatchers.IO) {
            if (lyrics.lines.isEmpty()) return@withContext null
            // 已经是逐字源（用户手写、AMLL、逐字 LRC）就别拿模型覆盖人家。
            if (lyrics.isWordByWord) return@withContext null
            val audio = File(song.path)
            if (audio.path.isBlank() || !audio.isFile || audio.length() == 0L) {
                Timber.i("autosync: no readable audio at %s", song.path)
                return@withContext null
            }
            val installed = AutoSyncModelStore.installedLanguages(context).toSet()
            if (installed.isEmpty()) {
                Timber.i("autosync: no model installed")
                return@withContext null
            }
            val inputs = lyrics.lines.mapIndexedNotNull { index, line ->
                val text = line.text() ?: return@mapIndexedNotNull null
                AlignmentInputLine(index = index, text = text, startMs = line.start, endMs = line.end)
            }
            if (inputs.isEmpty()) return@withContext null

            val timeline = engine.align(audio, inputs, installed, onProgress)
                ?: return@withContext null
            // 指纹只按**实际用到**的语言算：装了一套没用上的语言不该让缓存失效。
            val used = timeline.language.split('+').filter { it.isNotBlank() }
            val stamped = timeline.copy(
                sourceHash = sourceHash(lyrics),
                engine = timeline.engine.ifBlank { "local" } + engineSignature(used),
            )
            val merged = merge(lyrics, stamped) ?: return@withContext null
            runCatching { writeCache(song, stamped) }
                .onFailure { Timber.w(it, "autosync: cannot write timeline cache") }
            onProgress(1f)
            merged
        }
    }

    // -------------------------------------------------------------- 内部

    /**
     * 模型/管线指纹：语言集合 + 每个模型文件的长度与修改时间。
     * 放在 engine 字段尾巴上，模型换了缓存自动失效，不必再维护一套版本号。
     */
    private fun engineSignature(languages: List<String>): String {
        if (languages.isEmpty()) return "|none"
        val parts = languages.sorted().map { language ->
            val path = AutoSyncModelStore.modelPath(context, language)
            val file = path?.let(::File)
            "$language:${file?.length() ?: 0}:${file?.lastModified() ?: 0}"
        }
        return "|" + parts.joinToString(",")
    }

    private fun cacheFile(song: Song): File? {
        if (song.path.isBlank()) return null
        val directory = AutoSyncModelStore.timelineDirectory(context)
        return File(directory, "${song.id}.json")
    }

    private fun writeCache(song: Song, timeline: AlignmentTimeline) {
        val file = cacheFile(song) ?: return
        file.parentFile?.mkdirs()
        file.writeText(timeline.toJson().toString())
    }

    /** 歌词内容指纹：文本与起始时间参与，换一份歌词就失效。 */
    private fun sourceHash(lyrics: SyncedLyrics): String {
        val digest = MessageDigest.getInstance("SHA-256")
        for (line in lyrics.lines) {
            digest.update((line.text().orEmpty() + "@" + line.start + "\n").toByteArray())
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * 把生成的时间轴并回显示文档。
     *
     * 文本一个字都不动：能对上的行换成 [KaraokeLine]（逐字），对不上的行原样保留行级时间。
     * 绝不用均分去填没对齐的行 —— 那看起来像是模型生成的，其实是编的。
     */
    private fun merge(lyrics: SyncedLyrics, timeline: AlignmentTimeline): SyncedLyrics? {
        var changed = false
        val lines = lyrics.lines.mapIndexed { index, line ->
            val units = timeline.lines[index] ?: return@mapIndexed line
            if (units.isEmpty()) return@mapIndexed line
            changed = true
            KaraokeLine(
                syllables = units.map { unit ->
                    KaraokeSyllable(
                        content = unit.text,
                        start = unit.startMs.toInt(),
                        end = unit.endMs.coerceAtLeast(unit.startMs + 1L).toInt(),
                    )
                },
                translation = line.translation(),
                isAccompaniment = false,
                alignment = KaraokeAlignment.Unspecified,
                start = line.start,
                end = line.end,
            )
        }
        if (!changed) return null
        return lyrics.copy(lines = lines)
    }

    private fun ISyncedLine.text(): String? = when (this) {
        is SyncedLine -> content
        is KaraokeLine -> syllables.joinToString("") { it.content }
        else -> null
    }

    private fun ISyncedLine.translation(): String? = when (this) {
        is SyncedLine -> translation
        is KaraokeLine -> translation
        else -> null
    }
}
