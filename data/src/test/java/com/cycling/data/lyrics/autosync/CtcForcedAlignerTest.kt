package com.cycling.data.lyrics.autosync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 对齐内核的定点测试。
 *
 * 这里只钉**行为契约**（可行/不可行、单调性、语言路由、假名音素），不钉模型精度 ——
 * 精度要靠真机跑模型，JVM 单测里没有 ONNX。
 */
class CtcForcedAlignerTest {

    /** 词表：[blank, a, b]。给目标 token 0、其他 -10，就足以让 Viterbi 走出唯一路径。 */
    private fun frames(vararg winners: Int, vocab: Int = 3): Array<DoubleArray> =
        Array(winners.size) { frame ->
            DoubleArray(vocab) { symbol -> if (symbol == winners[frame]) 0.0 else -10.0 }
        }

    @Test
    fun `aligns two tokens into monotonic spans`() {
        val result = CtcForcedAligner.align(
            logProbs = frames(0, 1, 1, 0, 2, 2),
            targets = listOf(1, 2),
            blank = 0,
        )

        assertTrue(result.feasible)
        assertEquals(2, result.spans.size)
        val first = requireNotNull(result.spans[0])
        val second = requireNotNull(result.spans[1])
        assertEquals(1, first.startFrame)
        assertEquals(2, first.endFrame)
        assertEquals(4, second.startFrame)
        assertEquals(5, second.endFrame)
    }

    @Test
    fun `refuses when there are fewer frames than CTC needs`() {
        // 两个相同 token 之间必须有一个 blank，所以至少要 3 帧。
        val result = CtcForcedAligner.align(
            logProbs = frames(1),
            targets = listOf(1, 1),
            blank = 0,
        )

        assertFalse(result.feasible)
        assertEquals(3, result.requiredFrames)
        assertTrue(result.reasons.any { it.startsWith("too few frames") })
    }

    @Test
    fun `blank between identical tokens is required`() {
        val result = CtcForcedAligner.align(
            logProbs = frames(1, 0, 1),
            targets = listOf(1, 1),
            blank = 0,
        )

        assertTrue(result.feasible)
        assertEquals(0, requireNotNull(result.spans[0]).startFrame)
        assertEquals(2, requireNotNull(result.spans[1]).startFrame)
    }

    @Test
    fun `line language routes by script`() {
        assertEquals(LineLanguage.En, AutoSyncText.detectLineLanguage("hello world"))
        assertEquals(LineLanguage.Zh, AutoSyncText.detectLineLanguage("你好世界"))
        assertEquals(LineLanguage.Ja, AutoSyncText.detectLineLanguage("君の名は"))
        // 混排：两套包都会丢字，宁可不对齐。
        assertEquals(LineLanguage.Unknown, AutoSyncText.detectLineLanguage("hello 世界"))
    }

    @Test
    fun `kana maps to phonemes and kanji is refused`() {
        val units = requireNotNull(JaG2p.units("さくら"))
        assertEquals(listOf("さ", "く", "ら"), units.map { it.text })
        assertEquals(listOf("s", "a"), units.first().phonemes)

        // 汉字需要 OpenJTalk，没有就整行拒绝。
        assertNull(JaG2p.units("桜"))
    }

    @Test
    fun `credits and instrumental lines are not alignable`() {
        assertFalse(AutoSyncText.isAlignable("作词：某某"))
        assertFalse(AutoSyncText.isAlignable("间奏"))
        assertTrue(AutoSyncText.isAlignable("we were both young when I first saw you"))
    }
}
