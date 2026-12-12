package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import java.util.UUID
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Provider 请求头构建。
 *
 * 统一设置客户端身份与用户自定义请求头，并按服务商主机补充会话路由头。
 * 账号订阅通道的认证头由订阅凭据层在发送前补充，不属于本类的职责。
 *
 * @author Joker.X
 */
internal object ProviderRequestHeaders {

    /** 客户端身份，服务商据此识别调用来源。 */
    const val USER_AGENT = "DeftHand"

    /** 需要按会话路由的主机。 */
    private const val SESSION_ROUTING_HOST = "opencode.ai"

    /**
     * 合并请求头。
     *
     * @param builder 请求头构建器
     * @param baseUrl 服务商基础地址，用于判断会话路由需求
     * @param customHeaders 用户声明的自定义请求头
     * @param sessionId 会话标识，同一会话路由到同一后端即可保持连续性
     * @author Joker.X
     */
    fun mergeInto(
        builder: Headers.Builder,
        baseUrl: String,
        customHeaders: List<ProviderCustomHeader>,
        sessionId: String = UUID.randomUUID().toString(),
    ) {
        builder.set("User-Agent", USER_AGENT)
        CustomHeaderFilter.mergeInto(builder, customHeaders)
        if (baseUrl.toHttpUrlOrNull()?.host == SESSION_ROUTING_HOST) {
            builder.set(
                "x-opencode-session",
                UUID.nameUUIDFromBytes(sessionId.toByteArray(Charsets.UTF_8)).toString(),
            )
        }
    }
}
