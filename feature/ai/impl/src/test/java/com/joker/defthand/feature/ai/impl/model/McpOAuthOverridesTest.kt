package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.model.mcp.McpOAuthCredential
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/**
 * OAuth 客户端高级覆盖项合并测试。
 *
 * 验证留空 Secret 保留已保存密钥、输入新 Secret 替换密钥、清空 Client ID 与 Scope 生效，
 * 且访问令牌、刷新令牌及端点元数据在合并后保持不变。
 *
 * @author Joker.X
 */
class McpOAuthOverridesTest {

    /** 构造含令牌与既有覆盖项的凭据。 */
    private fun credential() = McpOAuthCredential(
        accessToken = "access-token",
        refreshToken = "refresh-token",
        expiresAt = 12_000L,
        scope = "notes:read",
        clientId = "registered-client",
        clientSecret = "registered-secret",
        issuer = "https://auth.example.com",
        tokenEndpoint = "https://auth.example.com/token",
        resource = "https://notes.example.com/mcp",
        customClientId = "custom-client",
        customClientSecret = "custom-secret",
        customScope = "notes:read notes:write",
    )

    /** 只修改 Client ID 时其余覆盖项与令牌保持不变。 */
    @Test
    fun `留空Secret保留已保存密钥`() {
        val original = credential()

        val updated = original.withEditedOAuthOverrides(
            clientId = "  another-client ",
            clientSecret = "  ",
            scope = "notes:read notes:write",
        )

        assertEquals("another-client", updated.customClientId)
        assertEquals("custom-secret", updated.customClientSecret)
        assertEquals("notes:read notes:write", updated.customScope)
        assertEquals("access-token", updated.accessToken)
        assertEquals("refresh-token", updated.refreshToken)
        assertEquals(original.copy(customClientId = "another-client"), updated)
    }

    /** 输入新 Secret 时替换并去除首尾空白。 */
    @Test
    fun `输入新Secret替换原值`() {
        val updated = credential().withEditedOAuthOverrides("custom-client", " next-secret ", "notes:read notes:write")

        assertEquals("next-secret", updated.customClientSecret)
        assertEquals("access-token", updated.accessToken)
    }

    /** 清空 Client ID 与 Scope 后凭据仍保留令牌并标记已授权。 */
    @Test
    fun `清空覆盖项后仍保留已授权令牌`() {
        val updated = credential().withEditedOAuthOverrides("", "", "")

        assertEquals("", updated.customClientId)
        assertEquals("", updated.customScope)
        assertEquals("custom-secret", updated.customClientSecret)
        assertTrue(updated.isAuthorized)
        assertFalse(updated.needsReauthorization)
    }

    /** 尚无凭据时空白输入生成空覆盖项且不产生授权状态。 */
    @Test
    fun `无原凭据时合并空白覆盖项`() {
        val updated = McpOAuthCredential().withEditedOAuthOverrides("  ", "", "  ")

        assertEquals(McpOAuthCredential(), updated)
        assertFalse(updated.isAuthorized)
    }
}
