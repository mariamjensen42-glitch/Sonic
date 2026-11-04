package com.cycling.data.lyrics.autosync

import android.content.Context
import java.io.File

/**
 * 解析已安装的对齐模型，**从不联网**。
 *
 * 一个语言「已安装」= 目录里同时有 `manifest.json` 和它指名的量化 ONNX 文件。
 * 两个位置按顺序认：
 *
 *  1. app 的外部私有目录 `Android/data/<pkg>/files/autosync/<lang>/` —— `adb push` 就能放进去，
 *  2. app 的内部私有目录 `files/autosync/<lang>/`。
 *
 * 权重几十上百 MB 且单独授权，默认一个都不打包：没有模型时功能就是不可用，不会假装能用。
 */
internal object AutoSyncModelStore {

    private const val ROOT = "autosync"

    /** 根目录（外部优先）；手动导入时按这个路径放文件。 */
    fun root(context: Context): File =
        File(context.getExternalFilesDir(null) ?: context.filesDir, ROOT).also { it.mkdirs() }

    /** 有哪些语言装好了，按字母排序保证展示稳定。 */
    fun installedLanguages(context: Context): List<String> {
        val languages = sortedSetOf<String>()
        for (directory in searchRoots(context)) {
            directory.listFiles()?.forEach { child ->
                if (child.isDirectory && File(child, "manifest.json").isFile) {
                    languages.add(child.name)
                }
            }
        }
        return languages.filter { language ->
            val directory = languageDirectory(context, language) ?: return@filter false
            val parsed = runCatching {
                AutoSyncManifest.parse(File(directory, "manifest.json").readText())
            }.getOrNull() ?: return@filter false
            File(directory, parsed.modelFileName).isFile
        }
    }

    fun manifest(context: Context, language: String): AutoSyncManifest? {
        val directory = languageDirectory(context, language) ?: return null
        val file = File(directory, "manifest.json")
        if (!file.isFile) return null
        return runCatching { AutoSyncManifest.parse(file.readText()) }.getOrNull()
    }

    /** manifest 指名的 ONNX 文件的绝对路径。ORT 只能读真实文件，不能读 asset。 */
    fun modelPath(context: Context, language: String): String? {
        val manifest = manifest(context, language) ?: return null
        val directory = languageDirectory(context, language) ?: return null
        val model = File(directory, manifest.modelFileName)
        return model.takeIf { it.isFile && it.length() > 0L }?.absolutePath
    }

    /** 缓存好的逐字时间轴放哪。 */
    fun timelineDirectory(context: Context): File =
        File(context.filesDir, "$ROOT/timelines").also { it.mkdirs() }

    private fun searchRoots(context: Context): List<File> = buildList {
        context.getExternalFilesDir(null)?.let { add(File(it, ROOT)) }
        add(File(context.filesDir, ROOT))
    }

    private fun languageDirectory(context: Context, language: String): File? =
        searchRoots(context).firstOrNull { File(File(it, language), "manifest.json").isFile }
            ?.let { File(it, language) }
}
