package com.joker.defthand.feature.ai.api.model.mcp

import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import java.net.URI
import kotlinx.serialization.Serializable

/**
 * MCP 服务器配置。
 *
 * 描述一个通过 HTTP 访问的 MCP 服务端：名称用于界面展示与外部工具名分组，[url] 是 JSON-RPC
 * 端点，[bearerToken] 用于 Bearer 认证，[customHeaders] 承载服务端要求的额外请求头。
 * 配置只保存用户声明；工具清单、协议版本与连接状态属于运行期数据，由连接管理维护，不落库，
 * 避免外部服务端的工具声明覆盖本地配置。
 *
 * [id] 在已保存列表中唯一，空字符串表示尚未分配；[enabled] 控制该服务器是否参与工具发现，
 * 停用后其远端工具不再发布给模型。
 *
 * 安全边界：Bearer Token 以明文保存在本地键值存储，与供应商 API Key 同一保护策略；
 * 任何日志、异常信息与界面明文列表都不得输出 Token。
 *
 * @param id 服务器唯一标识，空字符串表示尚未分配
 * @param name 服务器显示名称
 * @param url JSON-RPC 端点地址
 * @param bearerToken Bearer 认证令牌，空字符串表示不携带认证头
 * @param enabled 是否启用该服务器
 * @param customHeaders 附加请求头
 * @author Joker.X
 */
@Serializable
data class McpServerConfig(
    val id: String = "",
    val name: String = "",
    val url: String = "",
    val bearerToken: String = "",
    val enabled: Boolean = true,
    val customHeaders: List<ProviderCustomHeader> = emptyList(),
) {

    /** 是否携带 Bearer 认证头。 */
    val hasBearerToken: Boolean
        get() = bearerToken.isNotBlank()

    /** 是否为可发起请求的 HTTP 端点。 */
    val endpointValid: Boolean
        get() = isValidHttpEndpoint(url)

    /**
     * 收敛取值。
     *
     * 持久化内容可能来自旧版本或被外部改写：标识、名称、地址与令牌去除首尾空白；地址不是
     * HTTP 端点时保留原文，由界面提示用户修正而不是静默丢弃；重复或非法请求头由调用方在保存前
     * 校验，这里只去除空白名称与空白取值的条目。
     *
     * @return 收敛后的配置
     * @author Joker.X
     */
    fun normalized(): McpServerConfig = copy(
        id = id.trim(),
        name = name.trim(),
        url = url.trim(),
        bearerToken = bearerToken.trim(),
        customHeaders = customHeaders
            .map { header -> ProviderCustomHeader(header.name.trim(), header.value) }
            .filter { header -> header.name.isNotEmpty() },
    )

    /**
     * 判断配置是否具备发起请求的必要字段。
     *
     * 名称与 HTTP 端点始终必需；Bearer 认证与自定义请求头都是可选项，由服务端决定。
     */
    val ready: Boolean
        get() = name.isNotBlank() && endpointValid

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
