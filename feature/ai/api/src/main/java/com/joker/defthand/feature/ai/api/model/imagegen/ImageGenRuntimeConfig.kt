package com.joker.defthand.feature.ai.api.model.imagegen

import com.joker.defthand.feature.ai.api.datastore.ImageGenAspectRatio
import com.joker.defthand.feature.ai.api.datastore.ImageGenBackend
import com.joker.defthand.feature.ai.api.datastore.ImageGenGeminiEndpoint
import com.joker.defthand.feature.ai.api.datastore.ImageGenResolution
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader

/**
 * 合并凭据后的只读生图运行时配置。
 *
 * 请求认证头、接口地址与默认档位在执行入口统一解析，工具与页面不自行拼装。
 *
 * @param enabled 生图功能是否启用
 * @param backend 生图渠道
 * @param model 生图模型标识
 * @param baseUrl 实际请求的接口地址
 * @param apiKey 实际使用的 API Key
 * @param defaultAspectRatio 默认宽高比
 * @param defaultResolution 默认清晰度档位
 * @param customHeaders 随请求发送的自定义请求头
 * @param geminiEndpointMode Gemini 接入平台
 * @param vertexProject Vertex AI 项目标识
 * @param vertexLocation Vertex AI 地域
 * @param openAiQuality OpenAI 画质配置
 * @param watermark 是否添加水印
 * @param promptExtend 是否开启提示词润色
 * @author Joker.X
 */
data class ImageGenRuntimeConfig(
    val enabled: Boolean,
    val backend: ImageGenBackend,
    val model: String,
    val baseUrl: String,
    val apiKey: String,
    val defaultAspectRatio: ImageGenAspectRatio = ImageGenAspectRatio.AUTO,
    val defaultResolution: ImageGenResolution = ImageGenResolution.R_1K,
    val customHeaders: List<ProviderCustomHeader> = emptyList(),
    val geminiEndpointMode: String = ImageGenGeminiEndpoint.AI_STUDIO,
    val vertexProject: String = "",
    val vertexLocation: String = ImageGenGeminiEndpoint.DEFAULT_VERTEX_LOCATION,
    val openAiQuality: String = "auto",
    val watermark: Boolean = false,
    val promptExtend: Boolean = true,
) {

    /** 当前模型的能力规格。 */
    val capability: ImageGenModelCapability
        get() = ImageGenModelCapability.resolve(backend, model, baseUrl)

    /** 收敛到模型能力后的默认清晰度档位。 */
    val effectiveDefaultResolution: ImageGenResolution
        get() = capability.clampResolution(defaultResolution)

    /** 是否具备发起生图请求的必要条件。 */
    val isReady: Boolean
        get() = enabled && apiKey.isNotBlank() && model.isNotBlank() && baseUrl.isNotBlank()

    /**
     * 配置摘要，不包含密钥。
     *
     * @return 仅包含渠道、模型与可用性的脱敏文本
     * @author Joker.X
     */
    override fun toString(): String =
        "ImageGenRuntimeConfig(enabled=$enabled, backend=${backend.wireValue}, model=$model, ready=$isReady)"
}
