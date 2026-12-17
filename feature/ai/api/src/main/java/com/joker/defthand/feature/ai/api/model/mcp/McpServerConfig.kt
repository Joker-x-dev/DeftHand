package com.joker.defthand.feature.ai.api.model.mcp

import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import java.net.URI
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * MCP 协议模式。
 *
 * [AUTO] 先按现代无状态协议发现，服务端不兼容时自动回落到带 initialize 协商的旧协议；
 * [LATEST] 与 [LEGACY] 分别固定现代与旧协议，供用户显式指定。
 *
 * @author Joker.X
 */
object McpProtocolMode {

    /** 自动协商。 */
    const val AUTO = "auto"

    /** 现代无状态协议版本。 */
    const val LATEST = "2026-07-28"

    /** 旧版会话协议版本。 */
    const val LEGACY = "2025-11-25"

    /** 可持久化的全部模式。 */
    val values: List<String> = listOf(AUTO, LATEST, LEGACY)

    /**
     * 收敛协议模式取值。
     *
     * @param value 持久化或界面输入的取值
     * @return 合法取值，非法或缺失时回落 [AUTO]
     * @author Joker.X
     */
    fun normalize(value: String): String = value.trim().takeIf { it in values } ?: AUTO
}

/**
 * MCP 认证方式。
 *
 * [NONE] 不携带认证信息；[BEARER] 使用用户填写的令牌；[OAUTH] 使用浏览器授权得到的 OAuth 2.1 凭据。
 * 凭据本体只保存于安全存储，配置模型只记录认证方式。
 *
 * @author Joker.X
 */
object McpAuthorizationType {

    /** 无认证。 */
    const val NONE = "none"

    /** Bearer 令牌认证。 */
    const val BEARER = "bearer"

    /** OAuth 2.1 认证。 */
    const val OAUTH = "oauth"

    /** 可持久化的全部认证方式。 */
    val values: List<String> = listOf(NONE, BEARER, OAUTH)

    /**
     * 收敛认证方式取值。
     *
     * @param value 持久化或界面输入的取值
     * @return 合法取值，非法或缺失时回落 [NONE]
     * @author Joker.X
     */
    fun normalize(value: String): String = value.trim().takeIf { it in values } ?: NONE
}

/**
 * 工具发现截断原因。
 *
 * 工具发现触及保护上界或检测到异常分页行为时记录原因，供界面与日志展示。
 *
 * @param wireValue 持久化使用的线值
 * @author Joker.X
 */
@Serializable
enum class McpDiscoveryTruncation(val wireValue: String) {

    /** 达到单服务器工具数量上限。 */
    @SerialName("tool_limit")
    TOOL_LIMIT("tool_limit"),

    /** 达到分页页数上限。 */
    @SerialName("page_limit")
    PAGE_LIMIT("page_limit"),

    /** 达到工具目录字符预算。 */
    @SerialName("size_limit")
    SIZE_LIMIT("size_limit"),

    /** 服务端分页游标重复。 */
    @SerialName("cursor_loop")
    CURSOR_LOOP("cursor_loop"),
    ;

    companion object {

        /**
         * 按线值读取截断原因。
         *
         * @param value 线值或枚举名
         * @return 匹配的截断原因，无法识别时为 null
         * @author Joker.X
         */
        fun fromWireValue(value: String?): McpDiscoveryTruncation? =
            entries.firstOrNull { entry -> entry.wireValue == value || entry.name == value }
    }
}

/**
 * 远端 MCP 工具声明。
 *
 * 名称、说明与参数 Schema 来自服务端，客户端只做长度约束；注解提示用于界面标识只读与可能修改数据的工具。
 *
 * @param name 远端工具名
 * @param title 服务端展示标题，可能为空
 * @param description 面向模型与用户的用途说明
 * @param inputSchemaJson 参数 JSON Schema 文本
 * @param readOnlyHint 是否声明只读
 * @param destructiveHint 是否声明可能破坏性修改
 * @param idempotentHint 是否声明幂等
 * @param openWorldHint 是否声明访问外部开放世界
 * @author Joker.X
 */
@Serializable
data class McpToolDefinition(
    val name: String,
    val title: String = "",
    val description: String = "",
    val inputSchemaJson: String = "{}",
    val readOnlyHint: Boolean? = null,
    val destructiveHint: Boolean? = null,
    val idempotentHint: Boolean? = null,
    val openWorldHint: Boolean? = null,
) {

    /** 界面展示名称：优先标题，缺省回落远端工具名。 */
    val displayName: String
        get() = title.ifBlank { name }
}

/**
 * MCP 服务器配置。
 *
 * 描述一个通过 HTTP 访问的 MCP 服务端：名称用于界面展示与外部工具名分组，[url] 是 JSON-RPC
 * 端点，[customHeaders] 承载服务端要求的额外请求头。认证凭据不进入本模型，由安全存储单独保存；
 * 工具目录、启用集合、协议版本、刷新时间、TTL 与截断原因随配置持久化，供列表、详情与运行期快照使用。
 *
 * [id] 在已保存列表中唯一，空字符串表示尚未分配；[enabled] 控制该服务器是否参与工具发现与运行。
 * [sortOrder] 决定列表顺序，[createdAt] 记录创建时间。停用服务器的 [activeTools] 为空。
 *
 * @param id 服务器唯一标识，空字符串表示尚未分配
 * @param name 服务器显示名称
 * @param url JSON-RPC 端点地址
 * @param enabled 是否启用该服务器
 * @param customHeaders 附加请求头
 * @param protocolMode 协议模式，取值见 [McpProtocolMode]
 * @param authorizationType 认证方式，取值见 [McpAuthorizationType]
 * @param tools 最近一次发现得到的远端工具目录
 * @param enabledToolNames 已启用工具的远端名称集合
 * @param createdAt 创建时间，毫秒时间戳
 * @param sortOrder 列表排序序号
 * @param lastRefreshedAt 最近一次刷新完成时间
 * @param lastProtocolVersion 最近一次发现使用的协议版本
 * @param toolsExpireAt 工具目录过期时间，null 表示不按 TTL 过期
 * @param toolsTruncationReason 工具目录被截断的原因
 * @author Joker.X
 */
@Serializable
data class McpServerConfig(
    val id: String = "",
    val name: String = "",
    val url: String = "",
    val enabled: Boolean = true,
    val customHeaders: List<ProviderCustomHeader> = emptyList(),
    val protocolMode: String = McpProtocolMode.AUTO,
    val authorizationType: String = McpAuthorizationType.NONE,
    val tools: List<McpToolDefinition> = emptyList(),
    val enabledToolNames: Set<String> = emptySet(),
    val createdAt: Long = System.currentTimeMillis(),
    val sortOrder: Int = 0,
    val lastRefreshedAt: Long? = null,
    val lastProtocolVersion: String? = null,
    val toolsExpireAt: Long? = null,
    val toolsTruncationReason: McpDiscoveryTruncation? = null,
) {

    /** 是否具备发起请求的必要字段：名称与合法 HTTP 端点均必需。 */
    val ready: Boolean
        get() = name.isNotBlank() && endpointValid

    /** 是否为可发起请求的 HTTP 端点。 */
    val endpointValid: Boolean
        get() = isValidHttpEndpoint(url)

    /** 本次运行中该服务器实际生效的工具：服务器停用时为空，否则取已启用工具。 */
    val activeTools: List<McpToolDefinition>
        get() = if (!enabled) emptyList() else tools.filter { tool -> tool.name in enabledToolNames }

    /**
     * 收敛取值。
     *
     * 持久化内容可能来自旧版本或被外部改写：标识、名称、地址去除首尾空白；协议模式与认证方式回落合法取值；
     * 地址不是 HTTP 端点时保留原文，由界面提示用户修正而不是静默丢弃；重复或非法请求头由调用方在保存前
     * 校验，这里只去除空白名称与空白取值的条目。
     *
     * @return 收敛后的配置
     * @author Joker.X
     */
    fun normalized(): McpServerConfig = copy(
        id = id.trim(),
        name = name.trim(),
        url = url.trim(),
        protocolMode = McpProtocolMode.normalize(protocolMode),
        authorizationType = McpAuthorizationType.normalize(authorizationType),
        customHeaders = customHeaders
            .map { header -> ProviderCustomHeader(header.name.trim(), header.value) }
            .filter { header -> header.name.isNotEmpty() },
        tools = tools.map { tool -> tool.copy(name = tool.name.trim()) }.filter { tool -> tool.name.isNotEmpty() },
        enabledToolNames = enabledToolNames.map { name -> name.trim() }.filter { it.isNotEmpty() }.toSet(),
    )

    companion object {

        /**
         * 判断文本是否为可用的 HTTP 端点。
         *
         * 只接受 http 与 https；缺少主机或包含空白的地址视为非法，使界面在保存前给出明确提示，
         * 而不是让请求层抛出难以理解的异常。
         *
         * @param value 待校验地址
         * @return 是可用 HTTP 端点时为 true
         * @author Joker.X
         */
        fun isValidHttpEndpoint(value: String): Boolean {
            val text = value.trim()
            if (text.isEmpty() || text.any { it.isWhitespace() }) return false
            val uri = runCatching { URI(text) }.getOrNull() ?: return false
            val scheme = uri.scheme?.lowercase() ?: return false
            if (scheme != "http" && scheme != "https") return false
            return !uri.host.isNullOrBlank()
        }
    }
}
