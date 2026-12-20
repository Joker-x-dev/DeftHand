package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.core.base.form.FormController
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.feature.ai.api.model.mcp.McpAuthorizationType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** MCP 编辑表单的字段校验、请求头身份与重置行为。 */
class McpEditorValidationTest {
    /** 既有服务器的非敏感配置。 */
    private val initial = McpServerEditorDraft(
        serverId = "sample",
        name = "Example",
        url = "https://example.org/mcp",
        authorizationType = McpAuthorizationType.BEARER,
        enabled = false,
    )

    /** 首次提交同时标记所有错误，删除前一行后按行标识重新计算错误位置。 */
    @Test
    fun validationTracksRowsAcrossRemovalAndReset() {
        val form = FormController(initial) { validateMcpEditorDraft(it) }
        val draft = initial.copy(
            name = "",
            url = "invalid",
            headers = mapOf(
                0 to ProviderCustomHeader("X-Test", "one"),
                -1 to ProviderCustomHeader("x-test", "two"),
                -2 to ProviderCustomHeader("X-Value", "bad\nvalue"),
            ),
        )
        form.update(draft)
        assertTrue(form.errors.value.isEmpty())
        assertEquals(McpEditorField.Name, form.validate())
        assertEquals(
            listOf(McpEditorField.Name, McpEditorField.Url, McpEditorField.Header(-1), McpEditorField.Header(-2)),
            form.errors.value.keys.toList(),
        )
        form.update(initial.copy(headers = draft.headers - 0))
        assertEquals(
            mapOf(McpEditorField.Header(-2) to McpEditorError(McpEditorErrorCode.HEADER_VALUE_INVALID, 1)),
            form.errors.value,
        )
        form.reset()
        assertEquals(initial, form.value.value)
        assertFalse(form.isDirty.value)
        assertTrue(form.errors.value.isEmpty())
    }

    /** 更换端点后禁止沿用旧令牌，匿名探测与显式切换认证模式仍可用。 */
    @Test
    fun changedEndpointRequiresFreshBearerOnlyWhenSaving() {
        val base = initial.toConfig()
        val restored = McpServerEditorDraft.from(base)
        assertFalse(restored.tokenRequired)
        val changed = restored.copy(url = "https://other.example.org/mcp")
        assertTrue(changed.tokenRequired)
        assertFalse(changed.copy(authorizationType = McpAuthorizationType.NONE).tokenRequired)
        assertTrue(validateMcpEditorDraft(initial, base).isEmpty())
        assertTrue(validateMcpEditorDraft(changed).isEmpty())
        assertEquals(McpEditorErrorCode.TOKEN_REQUIRED, validateMcpEditorDraft(changed, base)[McpEditorField.Token]?.code)
        assertTrue(validateMcpEditorDraft(changed.copy(token = "sample"), base).isEmpty())
        assertTrue(validateMcpEditorDraft(changed.copy(authorizationType = McpAuthorizationType.NONE), base).isEmpty())
    }

    /** 行标识不写入配置，编辑往返保持请求头顺序和服务器开关。 */
    @Test
    fun headerRowsRoundTripWithoutEditorIds() {
        val headers = listOf(ProviderCustomHeader("X-B", "b"), ProviderCustomHeader("X-A", "a"))
        val config = initial.copy(headers = mapOf(4 to headers[0], -2 to headers[1])).toConfig()
        val restored = McpServerEditorDraft.from(config).toConfig(config)
        assertEquals(headers, restored.customHeaders)
        assertFalse(restored.enabled)
        assertEquals(config, restored)
    }

    /** 编辑名称允许保留自身，新增与修改均忽略大小写和首尾空白检查重复。 */
    @Test
    fun headerSheetValidatesOnlyTheEditedRow() {
        val row = ProviderCustomHeader("X-Tenant", "example")
        val headers = mapOf(7 to row, -1 to ProviderCustomHeader("X-Test", "value"))
        val changed = row.copy(name = " x-tenant ")
        assertTrue(validateMcpHeader(headers, 7, changed).isEmpty())
        assertEquals(
            listOf(McpEditorErrorCode.HEADER_NAME_DUPLICATED, McpEditorErrorCode.HEADER_VALUE_INVALID),
            validateMcpHeader(headers, -1, changed.copy(value = "bad\rvalue")).keys.toList(),
        )
        assertEquals(
            McpEditorError(McpEditorErrorCode.HEADER_NAME_DUPLICATED, 1),
            validateMcpHeader(headers, -1, changed).values.single(),
        )
        assertEquals(
            McpEditorError(McpEditorErrorCode.HEADER_NAME_DUPLICATED, 2),
            validateMcpHeader(headers, null, changed).values.single(),
        )
        assertEquals(
            McpEditorErrorCode.HEADER_VALUE_INVALID,
            validateMcpHeader(headers, 7, row.copy(value = "bad\rvalue")).keys.single(),
        )
        assertEquals(
            McpEditorErrorCode.HEADER_NAME_FORBIDDEN,
            validateMcpHeader(headers, 7, row.copy(name = "Authorization")).keys.single(),
        )
    }
}
