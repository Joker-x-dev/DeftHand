package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.api.datastore.AiWebSearchBackend
import com.joker.defthand.feature.ai.api.datastore.AiWebToolSettings
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 网页工具设置默认值测试。
 *
 * 确认新装用户的设置一定是「工具导航时不打开浏览器页面」，默认搜索为内置免配置实现，
 * 并且旧版本保存的内容不会因为删除搜索接口字段而无法读取：未知字段直接忽略，
 * 已删除的搜索后端取值回落内置实现，已保存的浏览器页面开关原样保留。
 *
 * 解码使用与设置存储一致的容错配置：忽略未知字段、非法取值回落字段默认值。
 *
 * @author Joker.X
 */
class AiWebToolSettingsDefaultsTest {

    /** 与设置存储一致的容错编解码配置。 */
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    @Test
    fun defaultSettingsKeepBrowserPageClosed() {
        assertFalse(AiWebToolSettings.DEFAULT.openBrowserPageOnUse)
        assertFalse(AiWebToolSettings().openBrowserPageOnUse)
    }

    @Test
    fun defaultSearchBackendIsBuiltin() {
        assertEquals(AiWebSearchBackend.DUCKDUCKGO_HTML, AiWebToolSettings.DEFAULT.searchBackend)
    }

    @Test
    fun defaultLimitsStayInDocumentedRange() {
        val settings = AiWebToolSettings.DEFAULT
        assertTrue(settings.fetchTimeoutSeconds in AiWebToolSettings.MIN_FETCH_TIMEOUT_SECONDS..AiWebToolSettings.MAX_FETCH_TIMEOUT_SECONDS)
        assertTrue(settings.fetchMaxChars in AiWebToolSettings.MIN_FETCH_MAX_CHARS..AiWebToolSettings.MAX_FETCH_MAX_CHARS)
    }

    @Test
    fun decodingLegacyPayloadDropsRemovedSearchConfig() {
        val legacy =
            """{"searchBackend":"CUSTOM_ENDPOINT","searchBaseUrl":"https://search.example.com","searchApiKey":"secret"}"""

        val settings = json.decodeFromString(AiWebToolSettings.serializer(), legacy)

        assertFalse(settings.openBrowserPageOnUse)
        assertEquals(AiWebSearchBackend.DUCKDUCKGO_HTML, settings.searchBackend)
    }

    @Test
    fun decodingSavedPayloadKeepsSwitchEnabled() {
        val enabled = json.encodeToString(
            AiWebToolSettings.serializer(),
            AiWebToolSettings(openBrowserPageOnUse = true),
        )

        val settings = json.decodeFromString(AiWebToolSettings.serializer(), enabled)

        assertTrue(settings.openBrowserPageOnUse)
    }
}
