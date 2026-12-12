package com.joker.defthand.feature.ai.api.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

/**
 * 用户自建的云端模型接口配置。
 *
 * 支持三种接口协议：OpenAI 兼容、Anthropic Messages、Gemini generateContent；可保存多条。
 *
 * @param id 唯一标识
 * @param name 展示名称
 * @param baseUrl 接口地址（Base URL）
 * @param apiKey 接口密钥
 * @param model 模型名称，请求时使用的 model 字段
 * @param format 接口协议：openai / anthropic / gemini
 * @param supportVision 是否支持图片输入，关闭时只发送文本
 * @param contextLength 上下文长度，0 表示自动或不限
 * @param maxOutput 最大输出 token，0 表示使用服务端默认
 * @author Joker.X
 */
@Immutable
@Serializable
data class CloudModel(
    val id: String = "",
    val name: String = "",
    val baseUrl: String = "",
    val apiKey: String = "",
    val model: String = "",
    val format: String = FORMAT_OPENAI,
    val supportVision: Boolean = false,
    val contextLength: Int = 0,
    val maxOutput: Int = 0,
) {
    /** 配置是否完整可用于推理。 */
    val ready: Boolean
        get() = baseUrl.isNotBlank() && model.isNotBlank()

    companion object {
        /** OpenAI 兼容接口协议。 */
        const val FORMAT_OPENAI = "openai"

        /** Anthropic Messages 接口协议。 */
        const val FORMAT_ANTHROPIC = "anthropic"

        /** Gemini generateContent 接口协议。 */
        const val FORMAT_GEMINI = "gemini"

        /** 全部可选协议。 */
        val FORMATS = listOf(FORMAT_OPENAI, FORMAT_ANTHROPIC, FORMAT_GEMINI)
    }
}
