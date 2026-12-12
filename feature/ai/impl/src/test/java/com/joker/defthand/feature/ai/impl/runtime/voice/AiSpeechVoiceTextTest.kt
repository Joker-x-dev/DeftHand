package com.joker.defthand.feature.ai.impl.runtime.voice

import kotlin.test.assertEquals
import org.junit.Test

/**
 * 识别文本回填测试。
 *
 * 覆盖空输入、中文直接拼接、英文补空格与已有文本保留；输入框回填与自动发送都使用同一合并逻辑。
 *
 * @author Joker.X
 */
class AiSpeechVoiceTextTest {

    /** 没有识别结果时保留原文本。 */
    @Test
    fun `空识别结果保留原文本`() {
        assertEquals("已有内容", mergeVoiceText("已有内容", "  "))
        assertEquals("", mergeVoiceText("", ""))
    }

    /** 原文本为空时直接使用识别结果。 */
    @Test
    fun `空输入直接使用识别结果`() {
        assertEquals("你好", mergeVoiceText("", " 你好 "))
    }

    /** 中文之间与中文和标点之间不补空格。 */
    @Test
    fun `中文直接拼接`() {
        assertEquals("你好世界", mergeVoiceText("你好", "世界"))
        assertEquals("你好，世界", mergeVoiceText("你好", "，世界"))
    }

    /** 英文与数字两侧补一个空格。 */
    @Test
    fun `英文补空格`() {
        assertEquals("hello world", mergeVoiceText("hello", "world"))
        assertEquals("第 2 项", mergeVoiceText("第 2", "项"))
        assertEquals("hello 世界", mergeVoiceText("hello", "世界"))
    }

    /** 原文本尾部空白被收敛为一个分隔。 */
    @Test
    fun `尾部空白收敛`() {
        assertEquals("你好世界", mergeVoiceText("你好  ", "世界"))
    }
}
