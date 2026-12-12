package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import kotlin.test.assertEquals
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 消息正文折算测试。
 *
 * 系统指令合并依赖正文折算，多模态片段与纯文本必须得到同一份可读文本。
 *
 * @author Joker.X
 */
class ProviderMessageContentTest {

    /** 纯文本正文原样返回。 */
    @Test
    fun `纯文本正文原样返回`() {
        assertEquals("你好", providerMessageText(JsonPrimitive("你好")))
    }

    /** 缺失与 JSON null 折算为空文本。 */
    @Test
    fun `缺失与 null 折算为空文本`() {
        assertEquals("", providerMessageText(null))
        assertEquals("", providerMessageText(JsonNull))
    }

    /** 文本片段数组以换行拼接。 */
    @Test
    fun `文本片段数组以换行拼接`() {
        val content = buildJsonArray {
            add(buildJsonObject { put("type", "text"); put("text", "第一段") })
            add(buildJsonObject { put("type", "input_text"); put("text", "第二段") })
        }
        assertEquals("第一段\n第二段", providerMessageText(content))
    }

    /** 非文本片段不参与折算。 */
    @Test
    fun `非文本片段不参与折算`() {
        val content = buildJsonArray {
            add(buildJsonObject { put("type", "image_url"); put("image_url", "https://example.com/a.png") })
            add(buildJsonObject { put("type", "output_text"); put("text", "结论") })
        }
        assertEquals("结论", providerMessageText(content))
    }

    /** 空数组折算为空文本。 */
    @Test
    fun `空数组折算为空文本`() {
        assertEquals("", providerMessageText(JsonArray(emptyList())))
    }
}
