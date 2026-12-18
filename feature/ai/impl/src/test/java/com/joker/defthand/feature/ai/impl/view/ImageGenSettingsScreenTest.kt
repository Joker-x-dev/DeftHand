package com.joker.defthand.feature.ai.impl.view

import com.joker.defthand.feature.ai.api.datastore.AiSpeechRegion
import com.joker.defthand.feature.ai.api.datastore.ImageGenBackend
import com.joker.defthand.feature.ai.api.datastore.OpenAiImageConfig
import com.joker.defthand.feature.ai.impl.R
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AI 生图设置页展示辅助与文案资源测试。
 *
 * 验证关联来源接口地址回退、图库容量格式化和中英文资源集合一致，避免表单缺少字段标签或出现未翻译文案。
 *
 * @author Joker.X
 */
class ImageGenSettingsScreenTest {

    @Test
    fun linkedEndpointKeepsConfiguredProviderAddress() {
        assertEquals(
            "https://relay.example.com/v1",
            linkedEndpointDisplay(
                backend = ImageGenBackend.OPENAI_COMPATIBLE,
                configuredBaseUrl = " https://relay.example.com/v1 ",
                qwenRegion = AiSpeechRegion.BEIJING,
            ),
        )
    }

    @Test
    fun linkedEndpointFallsBackToChannelDefault() {
        assertEquals(
            OpenAiImageConfig.DEFAULT_BASE_URL,
            linkedEndpointDisplay(
                backend = ImageGenBackend.OPENAI_COMPATIBLE,
                configuredBaseUrl = "",
                qwenRegion = AiSpeechRegion.BEIJING,
            ),
        )
        assertEquals(
            "https://dashscope-intl.aliyuncs.com",
            linkedEndpointDisplay(
                backend = ImageGenBackend.QWEN,
                configuredBaseUrl = "   ",
                qwenRegion = AiSpeechRegion.SINGAPORE,
            ),
        )
        assertEquals(
            "https://ark.cn-beijing.volces.com/api/v3",
            linkedEndpointDisplay(
                backend = ImageGenBackend.DOUBAO,
                configuredBaseUrl = "",
                qwenRegion = AiSpeechRegion.BEIJING,
            ),
        )
    }

    @Test
    fun qualityOptionsStayAlignedWithRequestValues() {
        assertEquals(listOf("auto", "low", "medium", "high"), imageGenOpenAiQualityOptions)
        assertEquals("auto", normalizeImageGenOpenAiQuality("auto"))
        assertEquals("high", normalizeImageGenOpenAiQuality(" HIGH "))
        assertEquals("low", normalizeImageGenOpenAiQuality("low"))
        assertEquals("medium", normalizeImageGenOpenAiQuality("medium"))
    }

    @Test
    fun legacyQualityValueFallsBackToAutoSafely() {
        assertEquals("auto", normalizeImageGenOpenAiQuality(""))
        assertEquals("auto", normalizeImageGenOpenAiQuality("ultra"))
        assertEquals("auto", normalizeImageGenOpenAiQuality("   "))
        assertEquals("auto", normalizeImageGenOpenAiQuality("high-ish"))
        assertEquals("auto", normalizeImageGenOpenAiQuality("AUTO"))
    }

    @Test
    fun storageSizeFormattingStaysStable() {
        assertEquals("0 B", formatImageStorageSize(0L))
        assertEquals("512 B", formatImageStorageSize(512L))
        assertEquals("1.5 KB", formatImageStorageSize(1536L))
        assertEquals("22.9 MB", formatImageStorageSize(24_000_000L))
    }

    @Test
    fun localizedImageGenStringsStayInSync() {
        val english = imageGenStrings("src/main/res/values/strings_imagegen.xml")
        val chinese = imageGenStrings("src/main/res/values-zh/strings_imagegen.xml")

        assertEquals(emptySet<String>(), english.keys - chinese.keys)
        assertEquals(emptySet<String>(), chinese.keys - english.keys)

        val labels = listOf(
            "imagegen_section_general",
            "imagegen_section_connection",
            "imagegen_section_trial",
            "imagegen_field_model_id",
            "imagegen_field_base_url",
            "imagegen_field_api_key",
            "imagegen_field_api_key_hint",
            "imagegen_field_openai_quality",
            "imagegen_quality_option_auto",
            "imagegen_quality_option_low",
            "imagegen_quality_option_medium",
            "imagegen_quality_option_high",
            "imagegen_field_vertex_project",
            "imagegen_field_vertex_location",
            "imagegen_default_aspect_ratio",
            "imagegen_default_resolution",
            "imagegen_current_value",
            "imagegen_link_auto_match",
            "imagegen_link_standalone",
        )
        labels.forEach { name ->
            assertTrue("默认英文资源缺少 " + name, english.containsKey(name))
            assertTrue("中文资源缺少 " + name, chinese.containsKey(name))
        }
        assertFalse("默认英文表单文案不应包含中文字符", english.values.any { it.any { char -> char in '\u4e00'..'\u9fff' } })
        assertTrue("中文表单主标签应使用中文", chinese.getValue("imagegen_field_base_url").isNotBlank())
        assertEquals("Base URL", english.getValue("imagegen_field_base_url"))
        assertEquals("接口地址", chinese.getValue("imagegen_field_base_url"))
        assertEquals("Image quality", english.getValue("imagegen_field_openai_quality"))
        assertEquals("生成质量", chinese.getValue("imagegen_field_openai_quality"))
        assertEquals("Auto", english.getValue("imagegen_quality_option_auto"))
        assertEquals("自动", chinese.getValue("imagegen_quality_option_auto"))
    }

    @Test
    fun imageGenSettingsFieldsExposePersistentLabels() {
        val ids = R.string::class.java.declaredFields.map { field -> field.name }.toSet()
        val required = listOf(
            "imagegen_field_model_id",
            "imagegen_field_base_url",
            "imagegen_field_api_key",
            "imagegen_field_openai_quality",
            "imagegen_gemini_platform",
            "imagegen_qwen_region",
            "imagegen_linked_key_configured",
            "imagegen_linked_key_missing",
            "imagegen_status_testing",
            "imagegen_status_saving",
        )
        required.forEach { name -> assertTrue("缺少表单标签资源 " + name, name in ids) }
        assertFalse(
            "接口地址使用常驻字段标题，不依赖仅空值时可见的占位标签",
            "imagegen_field_base_url_optional" in ids,
        )
        assertFalse("质量字段改为下拉选择后不再保留手输占位", "imagegen_field_openai_quality_placeholder" in ids)
        assertFalse("质量字段改为下拉选择后不再保留手输说明", "imagegen_field_openai_quality_hint" in ids)
    }

    /**
     * 读取指定资源文件中的字符串条目。
     *
     * @param relativePath 模块内相对资源路径
     * @return 资源名到文案的映射
     */
    private fun imageGenStrings(relativePath: String): Map<String, String> {
        val moduleRelative = File(relativePath)
        val file = if (moduleRelative.exists()) moduleRelative else File("feature/ai/impl", relativePath)
        assertTrue("找不到资源文件 " + file.path, file.exists())
        return Regex("<string name=\"([^\"]+)\">(.*?)</string>")
            .findAll(file.readText())
            .associate { match -> match.groupValues[1] to match.groupValues[2] }
    }
}
