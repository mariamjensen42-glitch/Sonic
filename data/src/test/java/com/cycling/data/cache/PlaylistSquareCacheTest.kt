package com.cycling.data.cache

import android.content.Context
import io.mockk.every
import io.mockk.mockk
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * 广场文件缓存的单测。
 *
 * 断言的是外部可观察的行为：写进去能读回来、过期后仍然读得到但标记为不新鲜、
 * 坏文件按未命中处理（而不是把用户带进一个解析失败的页面）。
 */
class PlaylistSquareCacheTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var cache: PlaylistSquareCache

    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() {
        val filesDir = temporaryFolder.newFolder("files")
        context = mockk<Context>()
        every { context.filesDir } returns filesDir
        cache = PlaylistSquareCache(context)
    }

    @Test
    fun `写入后能读回同一份数据`() {
        val payload = json.parseToJsonElement("""{"HasMore":true,"List":[]}""").jsonObject

        cache.write("recommend_p1", payload)

        val entry = cache.read("recommend_p1")
        assertNotNull(entry)
        assertEquals(payload, entry!!.payload)
        assertTrue(entry.fresh)
    }

    @Test
    fun `未命中返回 null`() {
        assertNull(cache.read("charts"))
    }

    @Test
    fun `超过 TTL 后数据仍在但标记为不新鲜`() {
        cache.write("charts", json.parseToJsonElement("""{"group":[]}""").jsonObject)
        expire("charts.json")

        val entry = cache.read("charts")
        assertNotNull(entry)
        assertFalse(entry!!.fresh)
        // 过期不等于作废：界面先渲染旧内容，再静默刷新。
        assertEquals("[]", entry.payload["group"].toString())
    }

    @Test
    fun `损坏的缓存文件按未命中处理`() {
        val file = File(
            File(context.filesDir, PlaylistSquareCache.DIRECTORY),
            "charts.json"
        )
        file.parentFile?.mkdirs()
        file.writeText("{ 这不是 JSON")

        assertNull(cache.read("charts"))
        // 坏文件顺手删掉：不删的话每次进页面都会读到同一份坏数据。
        assertFalse(file.exists())
    }

    @Test
    fun `写入是原子的 不留下临时文件`() {
        cache.write("recommend_p1", json.parseToJsonElement("""{"List":[]}""").jsonObject)

        val dir = File(context.filesDir, PlaylistSquareCache.DIRECTORY)
        val leftovers = dir.listFiles()?.filter { it.name.endsWith(".tmp") }.orEmpty()
        assertTrue(leftovers.isEmpty())
        assertEquals(1, dir.listFiles()?.size)
    }

    @Test
    fun `key 里的路径分隔符被清掉`() {
        cache.write("../../evil", json.parseToJsonElement("""{"List":[]}""").jsonObject)

        val dir = File(context.filesDir, PlaylistSquareCache.DIRECTORY)
        assertTrue(dir.listFiles()?.all { it.parentFile == dir } ?: true)
    }

    /** 把缓存文件的修改时间往前推，超出保鲜期。 */
    private fun expire(fileName: String) {
        val file = File(File(context.filesDir, PlaylistSquareCache.DIRECTORY), fileName)
        val expired = System.currentTimeMillis() - PlaylistSquareCache.TTL_MILLIS - 60_000L
        assertTrue(file.setLastModified(expired))
    }
}
