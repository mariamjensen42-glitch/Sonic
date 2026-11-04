package com.cycling.data.lyrics.autosync

import org.json.JSONArray
import org.json.JSONObject

/**
 * 一个已安装模型包的 `manifest.json`。
 *
 * 契约由导出方（MeloX-AutoSync 的 `docs/ANDROID_ONNX_EXPORT_PROMPT.md`）定义，本机只读不写。
 * 每个字段都有防御性默认值 —— 未来清单多一个字段不该让播放崩掉。
 */
internal data class AutoSyncManifest(
    val language: String,
    val sourceModel: String,
    val license: String,
    val sampleRate: Int,
    val frameHopSeconds: Double,
    val inputName: String,
    /** 中文 CIF 模型的 `token_num` 输入名；英文 CTC 为 null。 */
    val tokenCountName: String?,
    val logProbOutputName: String,
    val logitsOutputName: String?,
    val blankId: Int,
    val wordDelimiterId: Int,
    val unkId: Int,
    val tokens: List<String>,
    val modelFileName: String,
) {
    /** CTC 帧步长，秒 → 毫秒。 */
    val frameHopMs: Long get() = (frameHopSeconds * 1000.0).toLong()

    /** 是否是可用的 CTC logits 模型（中文 CIF 契约不是，走 [ZhAlignmentEngine]）。 */
    val isCtcCompatible: Boolean
        get() = tokenCountName == null &&
            tokens.isNotEmpty() &&
            (logitsOutputName != null || logProbOutputName == "log_probs")

    companion object {
        fun parse(text: String): AutoSyncManifest {
            val root = JSONObject(text)
            val inputs = root.optJSONArray("inputs")
            val outputs = root.optJSONArray("outputs")
            // 英文包用单数 `input`，中文包用 `inputs`；不按语言区分，两种都认。
            val inputName = inputs?.optJSONObject(0)?.optString("name")?.takeIf { it.isNotBlank() }
                ?: root.optJSONObject("input")?.optString("name")?.takeIf { it.isNotBlank() }
                ?: "input_values"

            var logProbName = "log_probs"
            var logitsName: String? = "logits"
            if (outputs != null) {
                for (index in 0 until outputs.length()) {
                    val name = outputs.optJSONObject(index)?.optString("name").orEmpty()
                    when {
                        name.contains("log_prob", ignoreCase = true) -> logProbName = name
                        name.contains("logit", ignoreCase = true) -> logitsName = name
                    }
                }
                if (logProbName == "log_probs") {
                    val firstName = outputs.optJSONObject(0)?.optString("name").orEmpty()
                    if (firstName.isNotBlank() &&
                        !firstName.contains("log_prob", true) &&
                        !firstName.contains("logit", true)
                    ) {
                        // 中文契约：us_alphas / us_peaks，没有 CTC logits。
                        logitsName = null
                    }
                }
            }

            val specials = root.optJSONObject("special_tokens")
            val tokensJson = root.optJSONArray("tokens") ?: JSONArray()
            val tokens = List(tokensJson.length()) { tokensJson.optString(it) }
            val unkId = specials?.optInt("<unk>", -1)?.takeIf { it >= 0 }
                ?: tokens.indexOf("<unk>").takeIf { it >= 0 }
                ?: 3

            val frame = root.optJSONObject("frame")
            val frameHopSeconds = root.optDouble("frame_hop_seconds", Double.NaN)
                .takeIf { it.isFinite() && it > 0.0 }
                ?: (frame?.optDouble("decoded_frame_ms", Double.NaN)
                    ?.takeIf { it.isFinite() && it > 0.0 }?.div(1000.0))
                ?: 0.02

            val files = root.optJSONObject("files")
            val variant = files?.optString("variant").orEmpty().ifBlank { "int8" }
            val int8 = files?.optJSONObject("int8")
            val precision = files?.optJSONObject("precision")
            val chosen = when (variant) {
                "precision" -> precision ?: int8
                else -> int8 ?: precision
            }
            val modelFileName = chosen?.optString("name").orEmpty().ifBlank { "model-int8.onnx" }

            return AutoSyncManifest(
                language = root.optString("language", "en"),
                sourceModel = root.optString("source_model", ""),
                license = root.optString("license", ""),
                sampleRate = root.optInt("sample_rate", 16_000),
                frameHopSeconds = frameHopSeconds,
                inputName = inputName,
                tokenCountName = inputs?.let { array ->
                    (0 until array.length())
                        .mapNotNull { array.optJSONObject(it)?.optString("name") }
                        .firstOrNull { it != inputName && it.contains("token", ignoreCase = true) }
                },
                logProbOutputName = logProbName,
                logitsOutputName = logitsName,
                blankId = root.optInt("blank_id", 0),
                wordDelimiterId = root.optInt("word_delimiter_id", -1),
                unkId = unkId,
                tokens = tokens,
                modelFileName = modelFileName,
            )
        }
    }
}

/** 逐行语言路由：中英混排的歌，每一行都要送到对得上的引擎。 */
internal enum class LineLanguage(val tag: String) {
    Zh("zh"),
    En("en"),
    Ja("ja"),
    Unknown("und"),
}

/** 一个生成出来的显示单元（英文是词，中日是字），已经是绝对歌曲时间。 */
internal data class AlignedUnit(
    val text: String,
    val startMs: Long,
    val endMs: Long,
)

/** 一整首歌生成出来的逐字时间轴，也是落盘缓存的内容。 */
internal data class AlignmentTimeline(
    val language: String,
    val engine: String,
    /** 每一行的下标 → 该行的单元。没有对上的行不出现在里。 */
    val lines: Map<Int, List<AlignedUnit>>,
    /** 生成时的歌词内容指纹，换一份歌词就失效。 */
    val sourceHash: String,
    val createdAtMs: Long,
) {
    fun toJson(): JSONObject {
        val linesJson = JSONObject()
        for ((index, units) in lines) {
            val unitsJson = JSONArray()
            for (unit in units) {
                unitsJson.put(
                    JSONObject()
                        .put("t", unit.text)
                        .put("s", unit.startMs)
                        .put("e", unit.endMs)
                )
            }
            linesJson.put(index.toString(), unitsJson)
        }
        return JSONObject()
            .put("v", 1)
            .put("lang", language)
            .put("engine", engine)
            .put("hash", sourceHash)
            .put("created", createdAtMs)
            .put("lines", linesJson)
    }

    companion object {
        fun fromJson(root: JSONObject): AlignmentTimeline {
            val linesRoot = root.optJSONObject("lines") ?: JSONObject()
            val lines = LinkedHashMap<Int, List<AlignedUnit>>(linesRoot.length())
            for (key in linesRoot.keys()) {
                val index = key.toIntOrNull() ?: continue
                val array = linesRoot.optJSONArray(key) ?: continue
                val units = ArrayList<AlignedUnit>(array.length())
                for (unitIndex in 0 until array.length()) {
                    val unit = array.optJSONObject(unitIndex) ?: continue
                    val text = unit.optString("t")
                    if (text.isEmpty()) continue
                    units.add(
                        AlignedUnit(
                            text = text,
                            startMs = unit.optLong("s"),
                            endMs = unit.optLong("e"),
                        )
                    )
                }
                if (units.isNotEmpty()) lines[index] = units
            }
            return AlignmentTimeline(
                language = root.optString("lang", "en"),
                engine = root.optString("engine", ""),
                lines = lines,
                sourceHash = root.optString("hash"),
                createdAtMs = root.optLong("created"),
            )
        }
    }
}
