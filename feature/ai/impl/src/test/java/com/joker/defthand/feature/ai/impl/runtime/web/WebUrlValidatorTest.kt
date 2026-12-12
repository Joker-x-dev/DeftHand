package com.joker.defthand.feature.ai.impl.runtime.web

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 网页地址校验测试。
 *
 * 覆盖允许的 HTTP(S) 地址、被拒绝的 scheme、空地址、内嵌凭据、控制字符与长度上限。
 *
 * @author Joker.X
 */
class WebUrlValidatorTest {

    /** 普通 HTTP(S) 地址通过校验。 */
    @Test
    fun `http 与 https 地址通过校验`() {
        assertEquals("https://example.com/a?b=1", WebUrlValidator.validate("https://example.com/a?b=1").toString())
        assertEquals("http://example.com/", WebUrlValidator.validate("  http://example.com  ").toString())
    }

    /** 非 HTTP(S) scheme 被拒绝。 */
    @Test
    fun `非 http scheme 被拒绝`() {
        listOf("file:///etc/passwd", "javascript:alert(1)", "content://media/external/1", "data:text/html,hi")
            .forEach { raw ->
                val failure = assertFailsWith<WebToolException> { WebUrlValidator.validate(raw) }
                assertEquals("WEB_INVALID_URL", failure.code)
                assertFalse(WebUrlValidator.isAllowed(raw))
            }
    }

    /** 空地址与缺少 scheme 被拒绝。 */
    @Test
    fun `空地址与缺少 scheme 被拒绝`() {
        assertEquals("WEB_INVALID_URL", assertFailsWith<WebToolException> { WebUrlValidator.validate("") }.code)
        assertEquals(
            "WEB_INVALID_URL",
            assertFailsWith<WebToolException> { WebUrlValidator.validate("example.com/a") }.code,
        )
    }

    /** 内嵌凭据被拒绝。 */
    @Test
    fun `内嵌凭据被拒绝`() {
        assertEquals(
            "WEB_INVALID_URL",
            assertFailsWith<WebToolException> { WebUrlValidator.validate("https://user:pass@example.com/") }.code,
        )
    }

    /** 控制字符与超长地址被拒绝。 */
    @Test
    fun `控制字符与超长地址被拒绝`() {
        assertEquals(
            "WEB_INVALID_URL",
            assertFailsWith<WebToolException> { WebUrlValidator.validate("https://example.com/\u0000") }.code,
        )
        val longUrl = "https://example.com/" + "a".repeat(WebUrlValidator.MAX_URL_LENGTH)
        assertEquals("WEB_INVALID_URL", assertFailsWith<WebToolException> { WebUrlValidator.validate(longUrl) }.code)
    }

    /** fragment 被移除以复用同一份正文。 */
    @Test
    fun `fragment 被移除`() {
        assertEquals(
            "https://example.com/doc",
            WebUrlValidator.validate("https://example.com/doc#section-2").toString(),
        )
    }

    /** 允许判断与校验结果一致。 */
    @Test
    fun `允许判断与校验结果一致`() {
        assertTrue(WebUrlValidator.isAllowed("https://example.com"))
        assertFalse(WebUrlValidator.isAllowed("ftp://example.com"))
    }
}
