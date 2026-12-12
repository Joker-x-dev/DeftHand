package com.joker.defthand.feature.ai.impl.runtime.browser

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 浏览器 DOM 脚本转义测试。
 *
 * 覆盖 JSON 字面量转义、选择器与输入文本注入，以及包装脚本信封结构。
 *
 * @author Joker.X
 */
class BrowserDomScriptsTest {

    /** 字面量转义引号、反斜杠、换行与控制字符。 */
    @Test
    fun `字面量转义特殊字符`() {
        val original = "a\"b\\c\nd\te\u0000f"
        val literal = BrowserDomScripts.literal(original)
        assertTrue(literal.startsWith("\""))
        assertTrue(literal.endsWith("\""))
        // 字面量必须是合法 JSON，并能还原原始文本。
        val decoded = Json.parseToJsonElement(literal).jsonPrimitive.content
        assertEquals(original, decoded)
    }

    /** 选择器中的引号不能跳出脚本字符串。 */
    @Test
    fun `选择器引号被转义`() {
        val selector = "a[title=\"x\"]); alert('pwn'); //"
        val script = BrowserDomActions.text(selector, 0, 1_000)
        val literal = JsonPrimitive(selector).toString()
        assertTrue(script.contains(literal))
        val decoded = Json.parseToJsonElement(literal).jsonPrimitive.content
        assertEquals(selector, decoded)
    }

    /** 输入文本中的引号与反斜杠被转义。 */
    @Test
    fun `输入文本被转义`() {
        val text = "say \"hi\" \\n; window.pwned = true;"
        val script = BrowserDomActions.type(null, 10, 20, text, submit = false)
        val literal = JsonPrimitive(text).toString()
        assertTrue(script.contains(literal))
        assertEquals(text, Json.parseToJsonElement(literal).jsonPrimitive.content)
        assertTrue(script.contains("resolveTarget(null, 10, 20)"))
    }

    /** 包装脚本保留动作体并统一信封。 */
    @Test
    fun `包装脚本保留动作体`() {
        val wrapped = BrowserDomScripts.wrap("return { ok_value: 1 };")
        assertTrue(wrapped.contains("return { ok_value: 1 };"))
        assertTrue(wrapped.contains("JSON.stringify({ ok: true, value: value === undefined ? null : value })"))
        assertTrue(wrapped.contains("TARGET_NOT_FOUND"))
    }

    /** 元素查找使用默认选择器集合。 */
    @Test
    fun `元素查找使用默认选择器`() {
        val script = BrowserDomActions.findElements(null)
        val defaultSelector = BrowserDomScripts.literal(
            "a,button,input,textarea,select,[role=\"button\"],[role=\"link\"]," +
                "[contenteditable=\"true\"],[tabindex]",
        )
        assertTrue(script.contains(defaultSelector))
        assertTrue(script.contains("contenteditable"))
    }

    /** 滚动方向与像素写入脚本。 */
    @Test
    fun `滚动参数写入脚本`() {
        val script = BrowserDomActions.scroll(null, BrowserDomActions.DIRECTION_UP, 300)
        assertTrue(script.contains("var delta = -300;"))
        assertTrue(script.contains("\"up\""))
    }
}
