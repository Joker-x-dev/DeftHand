package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.feature.ai.api.model.mcp.McpAuthorizationType
import com.joker.defthand.feature.ai.api.model.mcp.McpDiscoveryTruncation
import com.joker.defthand.feature.ai.api.model.mcp.McpProtocolMode
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpFailureCode
import com.joker.defthand.feature.ai.impl.runtime.mcp.runtime.McpConnectionStatus

/**
 * MCP 服务器列表条目。
 *
 * 配置字段来自仓库，连接字段来自连接管理，两者在 ViewModel 内合并为可直接渲染的数据；
 * 摘要包含启用工具数、工具总数、认证方式、截断状态与 OAuth 是否已授权，界面不再分别读取多个状态源。
 *
 * @param id 服务器标识
 * @param name 服务器显示名称
 * @param url JSON-RPC 端点
 * @param enabled 是否启用
 * @param protocolMode 配置的协议模式
 * @param authorizationType 认证方式
 * @param enabledToolCount 已启用远端工具数
 * @param toolCount 已发现远端工具总数
 * @param truncated 工具目录是否被截断
 * @param lastProtocolVersion 最近一次发现使用的协议版本
 * @param oauthNeedsAuthorization OAuth 服务器缺少可用凭据或已失效时为 true
 * @param status 连接状态
 * @param protocolVersion 运行期协商后的协议版本
 * @param registeredCount 已登记的工具数
 * @param failureCode 最近一次失败类别
 * @param failureDetail 最近一次失败说明
 * @author Joker.X
 */
internal data class McpServerCard(
    val id: String,
    val name: String,
    val url: String,
    val enabled: Boolean,
    val protocolMode: String = McpProtocolMode.AUTO,
    val authorizationType: String = McpAuthorizationType.NONE,
    val enabledToolCount: Int = 0,
    val toolCount: Int = 0,
    val truncated: Boolean = false,
    val lastProtocolVersion: String? = null,
    val oauthNeedsAuthorization: Boolean = false,
    val status: McpConnectionStatus = McpConnectionStatus.IDLE,
    val protocolVersion: String = "",
    val registeredCount: Int = 0,
    val failureCode: McpFailureCode? = null,
    val failureDetail: String = "",
)

/**
 * 服务器编辑草稿。
 *
 * 承载新增与编辑共用的基础连接信息、认证方式、凭据输入与高级 OAuth 覆盖项。
 * [serverId] 为空表示新增。Bearer Token 只在草稿与安全存储中出现，界面以密码输入展示，不进入列表摘要与日志。
 *
 * @param serverId 服务器标识，空字符串表示新增
 * @param name 服务器名称输入
 * @param url 端点地址输入
 * @param protocolMode 协议模式
 * @param authorizationType 认证方式
 * @param originalBearerUrl 原配置使用 Bearer 认证时的端点
 * @param token Bearer Token 输入
 * @param enabled 启用状态，编辑已有配置时沿用原值
 * @param headers 按插入顺序排列的附加请求头，行标识仅用于编辑
 * @param oauthClientId 预注册 OAuth Client ID
 * @param oauthClientSecret 预注册 OAuth Client Secret
 * @param oauthScope OAuth Scope 覆盖
 * @author Joker.X
 */
internal data class McpServerEditorDraft(
    val serverId: String = "",
    val name: String = "",
    val url: String = "",
    val protocolMode: String = McpProtocolMode.AUTO,
    val authorizationType: String = McpAuthorizationType.NONE,
    val token: String = "",
    val originalBearerUrl: String? = null,
    val enabled: Boolean = true,
    val headers: Map<Int, ProviderCustomHeader> = emptyMap(),
    val oauthClientId: String = "",
    val oauthClientSecret: String = "",
    val oauthScope: String = "",
) {

    /** 变更受保护端点后必须重新输入令牌。 */
    val tokenRequired: Boolean get() = requiresTokenFor(originalBearerUrl)

    /**
     * 对照保存基准判断能否沿用安全存储中的令牌。
     * @param bearerUrl 既有 Bearer 端点
     * @return 当前端点是否必须提供新令牌
     */
    fun requiresTokenFor(bearerUrl: String?): Boolean =
        bearerUrl != null && authorizationType == McpAuthorizationType.BEARER && bearerUrl != url.trim()

    /** 是否为新增草稿。 */
    val isNew: Boolean
        get() = serverId.isEmpty()

    /**
     * 转换为服务器配置，编辑时保留基础配置中的工具目录与发现元数据。
     *
     * @param base 编辑前的已保存配置，新增时为 null
     * @return 服务器配置
     * @author Joker.X
     */
    fun toConfig(base: McpServerConfig? = null): McpServerConfig {
        val merged = base?.copy(
            id = serverId,
            name = name,
            url = url,
            protocolMode = protocolMode,
            authorizationType = authorizationType,
            enabled = enabled,
            customHeaders = headers.values.toList(),
        ) ?: McpServerConfig(
            id = serverId,
            name = name,
            url = url,
            protocolMode = protocolMode,
            authorizationType = authorizationType,
            enabled = enabled,
            customHeaders = headers.values.toList(),
        )
        return merged.normalized()
    }

    companion object {

        /**
         * 由已保存配置构造编辑草稿。
         *
         * @param config 已保存配置
         * @return 编辑草稿
         * @author Joker.X
         */
        fun from(config: McpServerConfig): McpServerEditorDraft = McpServerEditorDraft(
            serverId = config.id,
            name = config.name,
            url = config.url,
            protocolMode = config.protocolMode,
            authorizationType = config.authorizationType,
            token = "",
            originalBearerUrl = config.url.takeIf { config.authorizationType == McpAuthorizationType.BEARER },
            enabled = config.enabled,
            headers = config.customHeaders.withIndex().associate { it.index to it.value },
        )
    }
}

/**
 * 表单校验失败描述。
 *
 * @param code 失败类别
 * @param headerIndex 出错请求头的下标，非请求头错误时为 -1
 * @author Joker.X
 */
internal data class McpEditorError(
    val code: McpEditorErrorCode,
    val headerIndex: Int = -1,
)

/**
 * 表单校验失败原因。
 *
 * @author Joker.X
 */
internal enum class McpEditorErrorCode {

    /** 名称为空。 */
    NAME_REQUIRED,

    /** 地址不是合法 HTTP 端点。 */
    INVALID_URL,

    /** 更换 Bearer 服务器地址时缺少新令牌。 */
    TOKEN_REQUIRED,

    /** 请求头名称为空或由系统管理。 */
    HEADER_NAME_FORBIDDEN,

    /** 请求头名称包含非法字符。 */
    HEADER_NAME_CHARSET,

    /** 请求头名称重复。 */
    HEADER_NAME_DUPLICATED,

    /** 请求头取值包含非可打印字符。 */
    HEADER_VALUE_INVALID,
}

/**
 * OAuth 浏览器授权流程状态。
 *
 * @author Joker.X
 */
internal sealed interface McpOAuthFlowState {

    /** 未发起授权。 */
    data object Idle : McpOAuthFlowState

    /** 正在发现授权元数据或动态注册客户端。 */
    data object Discovering : McpOAuthFlowState

    /** 等待浏览器完成授权，携带需要打开的授权地址。 */
    data class WaitingForBrowser(val authorizationUrl: String) : McpOAuthFlowState

    /** 授权或令牌交换失败。 */
    data class Failed(val message: String) : McpOAuthFlowState
}

/**
 * 连接测试状态。
 *
 * @author Joker.X
 */
internal sealed interface McpServerTestState {

    /** 未测试或测试结果已清除。 */
    data object Idle : McpServerTestState

    /** 正在测试。 */
    data object Running : McpServerTestState

    /**
     * 测试成功。
     *
     * @param protocolVersion 协商后的协议版本
     * @param serverName 服务端名称
     * @param toolCount 工具数量
     * @param truncated 工具清单是否被截断
     * @author Joker.X
     */
    data class Success(
        val protocolVersion: String,
        val serverName: String,
        val toolCount: Int,
        val truncated: Boolean = false,
    ) : McpServerTestState

    /**
     * 测试失败。
     *
     * @param code 失败类别
     * @param detail 失败说明
     * @param oauthDetected 是否检测到服务器要求 OAuth 授权
     * @author Joker.X
     */
    data class Failure(
        val code: McpFailureCode,
        val detail: String,
        val oauthDetected: Boolean = false,
    ) : McpServerTestState
}

/**
 * 操作结果提示。
 *
 * @author Joker.X
 */
internal enum class McpServersNotice {

    /** 保存成功。 */
    SAVED,

    /** 删除成功。 */
    DELETED,

    /** 保存失败。 */
    SAVE_FAILED,

    /** 删除失败。 */
    DELETE_FAILED,

    /** 启停失败。 */
    TOGGLE_FAILED,

    /** 检测到 OAuth 授权要求。 */
    OAUTH_DETECTED,

    /** 授权成功。 */
    OAUTH_AUTHORIZED,

    /** 清除 OAuth 授权。 */
    OAUTH_CLEARED,

    /** 工具刷新成功。 */
    REFRESHED,

    /** 工具刷新成功但目录被截断。 */
    REFRESHED_TRUNCATED,

    /** 工具刷新失败。 */
    REFRESH_FAILED,

    /** Bearer Token 已更新。 */
    TOKEN_UPDATED,

    /** 已切换到 Bearer 认证，需要填写新令牌。 */
    TOKEN_UPDATE_REQUIRED,

    /** OAuth 高级选项已保存。 */
    OAUTH_OPTIONS_SAVED,

    /** 服务器元数据已保存。 */
    PROFILE_SAVED,

    /** 详情页名称或地址不能保存。 */
    INVALID_PROFILE,
}

/**
 * 详情页的 OAuth 凭据摘要。
 *
 * 只包含授权状态与客户端覆盖项的非敏感展示信息，不携带访问令牌、刷新令牌与客户端密钥。
 *
 * @param isAuthorized 是否已持有可用访问令牌
 * @param needsReauthorization 是否需要重新授权
 * @param scope 已授权的 Scope
 * @param customClientId 用户预注册 Client ID
 * @param customScope 用户填写的 Scope 覆盖
 * @param hasCustomClientSecret 是否已填写预注册 Client Secret
 * @author Joker.X
 */
internal data class McpOAuthCredentialSummary(
    val isAuthorized: Boolean = false,
    val needsReauthorization: Boolean = false,
    val scope: String = "",
    val customClientId: String = "",
    val customScope: String = "",
    val hasCustomClientSecret: Boolean = false,
)

/**
 * 服务器详情数据。
 *
 * 把持久化配置、运行期连接状态与 OAuth 凭据摘要合并为详情页渲染数据。
 *
 * @param config 服务器配置快照
 * @param status 连接状态
 * @param failureCode 最近一次失败类别
 * @param failureDetail 最近一次失败说明
 * @param oauth OAuth 凭据摘要，非 OAuth 认证时为 null
 * @author Joker.X
 */
internal data class McpServerDetailData(
    val config: McpServerConfig,
    val status: McpConnectionStatus = McpConnectionStatus.IDLE,
    val failureCode: McpFailureCode? = null,
    val failureDetail: String = "",
    val oauth: McpOAuthCredentialSummary? = null,
) {

    /** 是否使用 OAuth 认证。 */
    val isOAuth: Boolean
        get() = config.authorizationType == McpAuthorizationType.OAUTH

    /** 是否已启用工具。 */
    fun isToolEnabled(toolName: String): Boolean = toolName in config.enabledToolNames

    /** 当前启用工具数。 */
    val enabledToolCount: Int
        get() = config.tools.count { tool -> tool.name in config.enabledToolNames }

    /** 工具目录被截断的原因。 */
    val truncation: McpDiscoveryTruncation?
        get() = config.toolsTruncationReason
}
