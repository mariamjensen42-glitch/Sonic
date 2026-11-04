package com.cycling.core.network.qqmusic

import com.cycling.core.model.QQMusicSession
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import timber.log.Timber

/**
 * `musicu.fcg` 的协议层。
 *
 * QQ 音乐这套接口的形状只有一个：`comm` 里放客户端标识与 `g_tk`，`req_0` 里放
 * `module` / `method` / `param`，业务字段全在 `req_0.data` 下面，错误码也在 `req_0.code`。
 * App 里已经有六七个客户端各自搓了一遍这份 payload（登录、用户歌单、vkey…），
 * 这里**只服务歌单广场**——不回头改别的客户端：它们各自带着细微差异（有的要带 Cookie、
 * 有的带 `req_1`），顺手统一的回归风险远大于收益。
 *
 * 两个关键点：
 * 1. **游客态能读**：`g_tk` 用 `5381` 的固定值、`uin` 写 0，接口照常返回数据。
 * 2. **UA 必须是浏览器**：见 [withQqWebUserAgent]。
 */
@Singleton
class QQMusicMusicuClient @Inject constructor(
    sharedClient: OkHttpClient,
    private val sessionProvider: QQMusicSessionProvider
) {

    private val client = sharedClient.newBuilder()
        .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .withQqWebUserAgent()
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * 调用一支 `musicu` 接口，返回 `req_0.data`。
     *
     * 网络失败、响应不可解析、业务码非 0 一律抛 [IOException]：调用方只需要区分
     * 「拿到数据」和「没拿到」，不需要逐层判断错误码。
     */
    suspend fun call(
        module: String,
        method: String,
        param: JsonObject = JsonObject(emptyMap())
    ): JsonObject = withContext(Dispatchers.IO) {
        val session = sessionProvider.current()
        val gtk = session?.let { qqHash33(it.musicKey, WEB_GTK_SEED) } ?: WEB_GTK_SEED
        val payload = buildJsonObject {
            put(
                "comm",
                buildJsonObject {
                    put("ct", 24)
                    put("cv", WEB_CLIENT_VERSION)
                    put("platform", "yqq.json")
                    put("chid", "0")
                    put("uin", session?.uin?.toLongOrNull() ?: 0L)
                    put("g_tk", gtk)
                    put("g_tk_new_20200303", gtk)
                    put("format", "json")
                    put("inCharset", "utf-8")
                    put("outCharset", "utf-8")
                    put("notice", 0)
                    put("need_new_code", 1)
                }
            )
            put(
                "req_0",
                buildJsonObject {
                    put("module", module)
                    put("method", method)
                    put("param", param)
                }
            )
        }

        val request = Request.Builder()
            .url(MUSICU_URL)
            .header("Accept", "application/json, text/plain, */*")
            .header("Referer", "$QQ_WEB/")
            .apply { session?.cookie?.takeIf(String::isNotBlank)?.let { header("Cookie", it) } }
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE.toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("QQ 音乐 $module/$method 返回 HTTP ${response.code}")
            }
            if (body.isBlank()) throw IOException("QQ 音乐 $module/$method 返回空响应")

            val moduleData = runCatching {
                json.parseToJsonElement(body).jsonObject.obj("req_0")
            }.getOrNull()
                ?: throw IOException("QQ 音乐 $module/$method 响应缺少 req_0")

            val code = moduleData.string("code").toIntOrNull() ?: 0
            if (code != 0) {
                val message = moduleData.string("message").ifBlank { moduleData.string("msg") }
                Timber.w("QQMusicMusicu: %s/%s code=%s subcode=%s", module, method, code, moduleData.string("subcode"))
                throw IOException(message.ifBlank { "QQ 音乐 $module/$method 错误码 $code" })
            }
            moduleData.obj("data") ?: JsonObject(emptyMap())
        }
    }

    private fun JsonObject.string(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it != "null" }.orEmpty()

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

    private companion object {
        const val MUSICU_URL = "https://u.y.qq.com/cgi-bin/musicu.fcg"
        const val QQ_WEB = "https://y.qq.com"
        const val WEB_CLIENT_VERSION = 4_747_474
        const val CALL_TIMEOUT_SECONDS = 20L
        const val JSON_MEDIA_TYPE = "application/json; charset=utf-8"

        /** 游客态的 `g_tk` 固定值；登录后用 `qqHash33(musicKey, 5381)` 覆盖。 */
        const val WEB_GTK_SEED = 5381
    }
}
