package com.joker.defthand.feature.ai.api.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

/**
 * 宽松布尔序列化器。
 *
 * 兼容后端以 `true/false`、`1/0`、字符串或 `null` 形式下发的布尔字段，
 * 避免 MySQL `tinyint(1)` 序列化成数字导致反序列化失败。
 *
 * @author Joker.X
 */
object LenientBooleanSerializer : KSerializer<Boolean> {

    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("LenientBoolean", PrimitiveKind.BOOLEAN)

    override fun deserialize(decoder: Decoder): Boolean {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeBoolean()
        val element = jsonDecoder.decodeJsonElement()
        return when (element) {
            is JsonPrimitive -> element.booleanOrNull
                ?: element.intOrNull?.let { it != 0 }
                ?: element.content.toBooleanStrictOrNull()
                ?: false

            else -> false
        }
    }

    override fun serialize(encoder: Encoder, value: Boolean) = encoder.encodeBoolean(value)
}

/**
 * 模型默认推理配置。
 *
 * 对应后端 `ai_model.defaultConfig`，与客户端 `model_allowlist.json` 的字段一致。
 *
 * @param topK 采样 Top-K
 * @param topP 采样 Top-P
 * @param temperature 采样温度
 * @param maxContextLength 最大上下文长度
 * @param maxTokens 最大生成 token 数（默认记忆长度）
 * @param accelerators 加速器候选，如 "gpu,cpu"
 * @param visionAccelerator 视觉编码器加速器，如 "gpu"
 * @author Joker.X
 */
@Serializable
data class AiModelDefaultConfig(
    val topK: Int? = null,
    val topP: Double? = null,
    val temperature: Double? = null,
    val maxContextLength: Int? = null,
    val maxTokens: Int? = null,
    val accelerators: String? = null,
    val visionAccelerator: String? = null,
)

/**
 * AI 端侧模型。
 *
 * 对应后端 `ai_model` 表记录，由 `POST /app/ai/model/page` 分页返回；键名与实体一致。
 *
 * @param id 主键 ID
 * @param name 模型名称（客户端内部唯一标识）
 * @param modelId HuggingFace 仓库标识
 * @param modelFile 仓库内模型文件名
 * @param description 模型简介
 * @param sizeInBytes 模型文件大小（字节，字符串）
 * @param minDeviceMemoryInGb 最低设备内存（GB）
 * @param commitHash 固定版本提交哈希
 * @param llmSupportImage 是否支持图片输入
 * @param llmSupportAudio 是否支持音频输入
 * @param capabilities 能力声明，如 ["speculative_decoding"]
 * @param defaultConfig 默认推理配置
 * @param taskTypes 支持的任务类型
 * @param bestForTaskTypes 最适合的任务类型
 * @param capabilityToTaskTypes 能力到任务类型的映射
 * @param updatableModelFiles 可更新的模型文件
 * @param updateInfo 更新说明
 * @param extraDataFiles 额外数据文件
 * @param variantLabel 变体标签
 * @param url 下载地址
 * @param status 状态 0-停用 1-启用
 * @param sort 排序权重，越小越靠前
 * @param createTime 创建时间
 * @param updateTime 更新时间
 * @param tenantId 租户 ID
 * @author Joker.X
 */
@Serializable
data class AiModel(
    val id: Long = 0,
    val name: String = "",
    val modelId: String = "",
    val modelFile: String = "",
    val description: String? = null,
    val sizeInBytes: String = "0",
    val minDeviceMemoryInGb: Int? = null,
    val commitHash: String = "",
    @Serializable(with = LenientBooleanSerializer::class)
    val llmSupportImage: Boolean = false,
    @Serializable(with = LenientBooleanSerializer::class)
    val llmSupportAudio: Boolean = false,
    val capabilities: List<String> = emptyList(),
    val defaultConfig: AiModelDefaultConfig? = null,
    val taskTypes: List<String> = emptyList(),
    val bestForTaskTypes: List<String> = emptyList(),
    val capabilityToTaskTypes: JsonElement? = null,
    val updatableModelFiles: JsonElement? = null,
    val updateInfo: String? = null,
    val extraDataFiles: JsonElement? = null,
    val variantLabel: String? = null,
    val url: String? = null,
    val status: Int = 0,
    val sort: Int = 0,
    val createTime: String? = null,
    val updateTime: String? = null,
    val tenantId: Long? = null,
)
