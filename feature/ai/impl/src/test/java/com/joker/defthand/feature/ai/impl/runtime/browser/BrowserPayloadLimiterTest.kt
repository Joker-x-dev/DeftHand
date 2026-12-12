package com.joker.defthand.feature.ai.impl.runtime.browser

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Test
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 浏览器结果载荷闸门测试。
 *
 * 覆盖小载荷原样通过、正文前缀截断与续页偏移回填、元素列表裁剪与最小载荷回落。
 *
 * @author Joker.X
 */
class BrowserPayloadLimiterTest {

    /** 小载荷不被修改。 */
    @Test
    fun `小载荷原样返回`() {
        val envelope = buildJsonObject {
            put("ok", true)
            put("text", "短正文")
        }
        val text = BrowserPayloadLimiter.serialize(envelope)
        val decoded = Json.parseToJsonElement(text).jsonObject
        assertEquals("短正文", decoded["text"]?.jsonPrimitive?.content)
        assertTrue(decoded["payload_truncated"] == null)
    }

    /** 超长正文被截断并回填续页偏移。 */
    @Test
    fun `超长正文被截断`() {
        val longText = "字".repeat(30_000)
        val envelope = buildJsonObject {
            put("ok", true)
            put("text", longText)
            put("offset", 0)
            put("returned_chars", longText.length)
            put("next_offset", longText.length)
        }
        val decoded = Json.parseToJsonElement(BrowserPayloadLimiter.serialize(envelope)).jsonObject
        val text = decoded["text"]?.jsonPrimitive?.content.orEmpty()
        assertTrue(text.length < longText.length)
        assertTrue(text.length > 0)
        assertEquals(true, decoded["payload_truncated"]?.jsonPrimitive?.content?.toBoolean())
        assertEquals(text.length, decoded["returned_chars"]?.jsonPrimitive?.content?.toInt())
        assertEquals(text.length, decoded["next_offset"]?.jsonPrimitive?.content?.toInt())
    }

    /** 元素列表超限时丢弃尾部并标记。 */
    @Test
    fun `元素列表超限时裁剪`() {
        val envelope = buildJsonObject {
            put("ok", true)
            put("elements", buildJsonArray {
                repeat(60) { index ->
                    add(buildJsonObject {
                        put("selector", "#item-" + index + "-" + "x".repeat(200))
                        put("text", "y".repeat(200))
                    })
                }
            })
            put("element_count", 60)
        }
        val decoded = Json.parseToJsonElement(BrowserPayloadLimiter.serialize(envelope)).jsonObject
        assertEquals(true, decoded["elements_truncated"]?.jsonPrimitive?.content?.toBoolean())
        assertEquals(true, decoded["truncated"]?.jsonPrimitive?.content?.toBoolean())
        val remaining = (decoded["elements"] as? JsonArray)?.size ?: 60
        assertTrue(remaining < 60)
        assertEquals(remaining, decoded["element_count"]?.jsonPrimitive?.content?.toInt())
    }

    /** 极端载荷回落为最小载荷。 */
    @Test
    fun `极端载荷回落为最小载荷`() {
        val envelope = buildJsonObject {
            put("ok", false)
            put("tool", "browser_use")
            put("action", "navigate")
            put("status", "error")
            put("code", "BROWSER_SCRIPT_FAILED")
            put("message", "m".repeat(20_000))
        }
        val text = BrowserPayloadLimiter.serialize(envelope)
        assertTrue(text.toByteArray(Charsets.UTF_8).size <= BrowserPayloadLimiter.MAX_BYTES)
        val decoded = Json.parseToJsonElement(text).jsonObject
        assertEquals(true, decoded["payload_truncated"]?.jsonPrimitive?.content?.toBoolean())
        assertEquals("BROWSER_SCRIPT_FAILED", decoded["code"]?.jsonPrimitive?.content)
    }
}
