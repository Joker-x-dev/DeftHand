package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.feature.ai.api.model.mcp.McpAuthorizationType
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.CustomHeaderFilter

/** 表单字段，动态请求头通过稳定行标识关联错误。 */
internal sealed interface McpEditorField {
    /** 服务器名称。 */
    data object Name : McpEditorField

    /** 服务端点。 */
    data object Url : McpEditorField

    /** 端点变更时需要重新提供的令牌。 */
    data object Token : McpEditorField

    /**
     * 请求头字段。
     * @property id 编辑会话中的行标识
     */
    data class Header(val id: Int) : McpEditorField
}

/**
 * MCP 服务器表单校验。
 *
 * 校验名称、端点地址与附加请求头：名称为空、地址不是 HTTP 端点、请求头名称由系统管理或包含
 * 非法字符、名称重复、取值含非可打印字符都会返回具体错误位置，供界面定位到对应输入行。
 * 请求头名称的保留字集合复用供应商配置的过滤器，避免两处维护同一份禁止名单。
 *
 * @param draft 编辑草稿
 * @param base 保存前的配置，连接测试和新增时为空
 * @return 按界面顺序排列的字段错误，每个请求头保留首个错误
 * @author Joker.X
 */
internal fun validateMcpEditorDraft(
    draft: McpServerEditorDraft,
    base: McpServerConfig? = null,
): Map<McpEditorField, McpEditorError> = buildMap {
    if (draft.name.isBlank()) {
        put(McpEditorField.Name, McpEditorError(McpEditorErrorCode.NAME_REQUIRED))
    }
    if (!McpServerConfig.isValidHttpEndpoint(draft.url)) {
        put(McpEditorField.Url, McpEditorError(McpEditorErrorCode.INVALID_URL))
    }
    // 旧令牌仅允许在同一端点复用。
    if (base?.authorizationType == McpAuthorizationType.BEARER &&
        draft.authorizationType == McpAuthorizationType.BEARER &&
        draft.token.isBlank() && base.url != draft.toConfig(base).url
    ) {
        put(McpEditorField.Token, McpEditorError(McpEditorErrorCode.TOKEN_REQUIRED))
    }
    val names = mutableSetOf<String>()
    draft.headers.entries.forEachIndexed { index, (id, header) ->
        val issue = headerIssue(header, !names.add(header.name.trim().lowercase()))
        if (issue != null) put(McpEditorField.Header(id), McpEditorError(issue, index))
    }
}

/** 合法的 HTTP 字段名取值。 */
private val HEADER_NAME_PATTERN = Regex("[!#\\x24%&'*+.^_\u0060|~0-9A-Za-z-]+")

/**
 * 校验单个请求头，编辑时排除当前行，避免与自身重名。
 * @param headers 父表单请求头
 * @param id 行标识，新增时为空
 * @param candidate 弹层草稿
 * @return 当前行的错误，合法时为空
 */
internal fun validateMcpHeader(
    headers: Map<Int, ProviderCustomHeader>,
    id: Int?,
    candidate: ProviderCustomHeader,
): McpEditorError? {
    val duplicate = headers.any { (key, header) ->
        key != id && header.name.trim().equals(candidate.name.trim(), ignoreCase = true)
    }
    val issue = headerIssue(candidate, duplicate) ?: return null
    val index = if (id == null) headers.size else headers.keys.indexOf(id)
    return McpEditorError(issue, index)
}

/**
 * 整页与弹层共用的请求头规则。
 * @param header 待校验的请求头
 * @param duplicate 名称是否重复
 * @return 首个不合规原因
 */
private fun headerIssue(header: ProviderCustomHeader, duplicate: Boolean): McpEditorErrorCode? {
    val name = header.name.trim()
    return when {
        CustomHeaderFilter.isForbidden(name) -> McpEditorErrorCode.HEADER_NAME_FORBIDDEN
        !HEADER_NAME_PATTERN.matches(name) -> McpEditorErrorCode.HEADER_NAME_CHARSET
        // 请求头取值仅允许可打印 ASCII 与制表符。
        header.value.any { it != '\t' && it !in ' '..'~' } -> McpEditorErrorCode.HEADER_VALUE_INVALID
        duplicate -> McpEditorErrorCode.HEADER_NAME_DUPLICATED
        else -> null
    }
}
