package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.CustomHeaderFilter

/**
 * MCP 服务器表单校验。
 *
 * 校验名称、端点地址与附加请求头：名称为空、地址不是 HTTP 端点、请求头名称由系统管理或包含
 * 非法字符、名称重复、取值含非可打印字符都会返回具体错误位置，供界面定位到对应输入行。
 * 请求头名称的保留字集合复用供应商配置的过滤器，避免两处维护同一份禁止名单。
 *
 * @param draft 编辑草稿
 * @return 校验错误，全部合法时为 null
 * @author Joker.X
 */
internal fun validateMcpEditorDraft(draft: McpServerEditorDraft): McpEditorError? {
    if (draft.name.isBlank()) {
        return McpEditorError(McpEditorErrorCode.NAME_REQUIRED)
    }
    if (!McpServerConfig.isValidHttpEndpoint(draft.url)) {
        return McpEditorError(McpEditorErrorCode.INVALID_URL)
    }
    val names = mutableSetOf<String>()
    draft.headers.forEachIndexed { index, header ->
        val name = header.name.trim()
        if (CustomHeaderFilter.isForbidden(name)) {
            return McpEditorError(McpEditorErrorCode.HEADER_NAME_FORBIDDEN, index)
        }
        if (!HEADER_NAME_PATTERN.matches(name)) {
            return McpEditorError(McpEditorErrorCode.HEADER_NAME_CHARSET, index)
        }
        // 请求头取值只允许可打印 ASCII 与制表符，避免写入非法报文。
        if (header.value.any { character -> character != '\t' && character !in ' '..'~' }) {
            return McpEditorError(McpEditorErrorCode.HEADER_VALUE_INVALID, index)
        }
        if (!names.add(name.lowercase())) {
            return McpEditorError(McpEditorErrorCode.HEADER_NAME_DUPLICATED, index)
        }
    }
    return null
}

/** 合法的 HTTP 字段名取值。 */
private val HEADER_NAME_PATTERN = Regex("[!#\\x24%&'*+.^_\u0060|~0-9A-Za-z-]+")
