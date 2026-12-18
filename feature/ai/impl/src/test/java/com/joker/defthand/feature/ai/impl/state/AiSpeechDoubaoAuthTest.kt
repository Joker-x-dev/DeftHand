package com.joker.defthand.feature.ai.impl.state

import com.joker.defthand.feature.ai.api.datastore.AiDoubaoSpeechConfig
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import kotlin.test.assertEquals
import org.junit.Test

/**
 * 豆包旧版鉴权字段方向归属测试。
 *
 * 识别页与播报页分别编辑各自的豆包配置，开启旧版鉴权与填写 AppId 只修改当前方向。
 *
 * @author Joker.X
 */
class AiSpeechDoubaoAuthTest {

    /** 识别页开启旧版鉴权并填写 AppId，只修改识别配置。 */
    @Test
    fun `识别旧版鉴权只修改识别配置`() {
        val initial = base()
        val enabled = initial.withDoubaoAuth(AiSpeechEditDirection.RECOGNITION) { it.copy(legacyAuth = true) }
        val filled = enabled.withDoubaoAuth(AiSpeechEditDirection.RECOGNITION) { it.copy(appId = "asr-app") }
        assertEquals(true, filled.doubaoAsr.legacyAuth)
        assertEquals("asr-app", filled.doubaoAsr.appId)
        assertEquals("tts-app", filled.doubao.appId)
        assertEquals(false, filled.doubao.legacyAuth)
        assertEquals("tts-model", filled.doubao.resourceId)
    }

    /** 播报页开启旧版鉴权并填写 AppId，只修改播报配置。 */
    @Test
    fun `播报旧版鉴权只修改播报配置`() {
        val initial = base()
        val enabled = initial.withDoubaoAuth(AiSpeechEditDirection.SYNTHESIS) { it.copy(legacyAuth = true) }
        val filled = enabled.withDoubaoAuth(AiSpeechEditDirection.SYNTHESIS) { it.copy(appId = "new-app") }
        assertEquals(true, filled.doubao.legacyAuth)
        assertEquals("new-app", filled.doubao.appId)
        assertEquals("asr-app", filled.doubaoAsr.appId)
        assertEquals(false, filled.doubaoAsr.legacyAuth)
        assertEquals("asr-model", filled.doubaoAsr.resourceId)
    }

    /** 两个方向取值不同且互不干扰的设置。 */
    private fun base(): AiSpeechSettings = AiSpeechSettings(
        doubao = AiDoubaoSpeechConfig(
            legacyAuth = false,
            appId = "tts-app",
            resourceId = "tts-model",
        ),
        doubaoAsr = AiDoubaoSpeechConfig(
            legacyAuth = false,
            appId = "asr-app",
            resourceId = "asr-model",
        ),
    )
}
