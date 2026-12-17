package com.joker.defthand.feature.ai.impl.component

import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 语音波形感知音量映射测试。 */
class VoiceWaveLevelTest {

    /** 静音输入保持零电平，不产生自走的动态波形。 */
    @Test
    fun silenceStaysAtZero() {
        assertEquals(0f, perceivedVoiceLevel(0f), 0.0001f)
        assertEquals(0f, perceivedVoiceLevel(-0.5f), 0.0001f)
    }

    /** 正常说话的低幅度 RMS 经过开方曲线后得到比线性映射更明显的柱高。 */
    @Test
    fun quietSpeechIsBoosted() {
        val raw = 0.06f
        val perceived = perceivedVoiceLevel(raw)
        assertTrue(perceived > raw * 3f)
        assertEquals(sqrt(raw), perceived, 0.0001f)
    }

    /** 映射单调递增且输出限制在归一化范围内。 */
    @Test
    fun mappingIsMonotonicAndBounded() {
        assertEquals(1f, perceivedVoiceLevel(1f), 0.0001f)
        assertEquals(1f, perceivedVoiceLevel(4.2f), 0.0001f)
        assertTrue(perceivedVoiceLevel(0.2f) < perceivedVoiceLevel(0.5f))
        assertTrue(perceivedVoiceLevel(0.5f) < perceivedVoiceLevel(0.9f))
    }
}
