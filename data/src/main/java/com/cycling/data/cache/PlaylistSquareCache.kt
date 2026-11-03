package com.cycling.data.cache

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import timber.log.Timber

/**
 * 歌单广场的文件缓存。
 *
 * 为什么不进 Room：见 ADR-0002 —— 广场数据是可丢弃的浏览数据，不参与任何本地查询、
 * 不被外键引用，为它加 3~4 张表并写迁移，风险与收益不成比例。
 *
 * 一 key 一 JSON 文件，写在 `filesDir/playlist_square/` 下。写入走 `.tmp` + 原子 rename，
 * 进程被杀也不会留下半截 JSON；读取时先反序列化，**坏文件当作未命中**并顺手删掉 ——
 * 半截缓存比没有缓存更糟：不删的话每次进页面都会读到同一份坏数据。
 */
@Singleton
class PlaylistSquareCache @Inject constructor(
    @ApplicationContext context: Context
) {

    private val root = File(context.filesDir, DIRECTORY)

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * 读一条缓存。
     *
     * @return 未命中 / 文件损坏时为 null；[Entry.fresh] 为 false 表示已过 TTL，
     *   数据仍可用（界面先渲染再静默刷新）。
     */
    fun read(key: String): Entry? {
        val file = fileOf(key)
        if (!file.isFile || file.length() == 0L) return null
        val payload = runCatching { file.readText() }.getOrElse {
            Timber.w(it, "PlaylistSquareCache: 读 %s 失败", key)
            return null
        }
        val parsed = runCatching { json.parseToJsonElement(payload) as? JsonObject }
            .getOrNull()
        if (parsed == null) {
            Timber.w("PlaylistSquareCache: %s 不是合法 JSON，按未命中处理", key)
            runCatching { file.delete() }
            return null
        }
        val age = System.currentTimeMillis() - file.lastModified()
        return Entry(payload = parsed, fresh = age in 0 until TTL_MILLIS)
    }

    /** 写一条缓存。失败只记日志：缓存写不进去不该让整个页面失败。 */
    fun write(key: String, payload: JsonObject) {
        val target = fileOf(key)
        val tmp = File(root, "${target.name}.tmp")
        runCatching {
            root.mkdirs()
            tmp.writeText(payload.toString())
            moveAtomically(tmp, target)
        }.onFailure {
            Timber.w(it, "PlaylistSquareCache: 写 %s 失败", key)
            runCatching { tmp.delete() }
        }
    }

    /** 清空整个缓存目录（调试 / 数据损坏时用）。 */
    fun clear() {
        runCatching { root.deleteRecursively() }
    }

    private fun moveAtomically(tmp: File, target: File) {
        runCatching {
            Files.move(
                tmp.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
        }.getOrElse {
            // 某些文件系统不支持原子替换（外置存储、部分模拟器镜像），退化成普通覆盖。
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun fileOf(key: String): File = File(root, "${key.toFileName()}.json")

    /** key 只由本模块生成，仍然过一道：任何路径分隔符跑进来都会写到目录外面去。 */
    private fun String.toFileName(): String =
        map { if (it.isLetterOrDigit() || it == '_' || it == '-') it else '_' }.joinToString("")

    data class Entry(val payload: JsonObject, val fresh: Boolean)

    /** 缓存根目录名与保鲜期对测试开放：过期判断靠文件的 `lastModified`，测试要能精确摆位。 */
    internal companion object {
        internal const val DIRECTORY = "playlist_square"

        /** 广场数据的保鲜期。过了就静默刷新，但旧数据继续显示。 */
        internal const val TTL_MILLIS = 30 * 60 * 1000L
    }
}
