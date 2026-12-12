package com.joker.defthand.feature.ai.impl.runtime.voice

import kotlin.test.assertEquals
import org.junit.Test

/**
 * 识别结果清理测试。
 *
 * 覆盖口癖词、连续空白与重复标点；清理只做整理，不改变表达内容。
 *
 * @author Joker.X
 */
class AiSpeechTranscriptRefinerTest {

    /** 去掉句首口癖词与多余空白。 */
    @Test
    fun `清理口癖与空白`() {
        assertEquals("帮我 打开设置", AiSpeechTranscriptRefiner.refine(" 嗯，帮我  打开设置 "))
        assertEquals("打开地图", AiSpeechTranscriptRefiner.refine("那个，打开地图"))
    }

    /** 合并重复标点。 */
    @Test
    fun `合并重复标点`() {
        assertEquals("真的吗？", AiSpeechTranscriptRefiner.refine("真的吗？？？"))
    }

    /** 空白文本保持空白。 */
    @Test
    fun `空白文本保持空白`() {
        assertEquals("", AiSpeechTranscriptRefiner.refine("   "))
    }
}
