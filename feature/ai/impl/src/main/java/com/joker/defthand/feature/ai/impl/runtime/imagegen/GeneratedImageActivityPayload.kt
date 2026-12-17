package com.joker.defthand.feature.ai.impl.runtime.imagegen

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/**
 * AI 生图展示负载。
 *
 * 通过工具结果的 command 通道传输，支持运行中占位、成功结果与失败原因，并随会话消息持久化回放。
 *
 * @param version 负载版本
 * @param prompt 用户提示词摘要
 * @param aspectRatio 画面宽高比
 * @param resolution 实际使用的清晰度档位
 * @param model 生图模型标识
 * @param backend 生图渠道
 * @param requestedCount 请求张数
 * @param referenceCount 实际使用的参考图数量
 * @param images 生成结果图片
 * @param errorMessage 失败原因，无错误时为 null
 * @author Joker.X
 */
@Immutable
@Serializable
internal data class GeneratedImageActivityPayload(
    val version: Int = VERSION,
    val prompt: String = "",
    val aspectRatio: String = "auto",
    val resolution: String = "",
    val model: String = "",
    val backend: String = "",
    val requestedCount: Int = 1,
    val referenceCount: Int = 0,
    val images: List<GeneratedImageItem> = emptyList(),
    val errorMessage: String? = null,
) {

    /**
     * 单张生成结果。
     *
     * @param id 受管图片标识
     * @param filePath 图片文件绝对路径
     * @param mimeType 图片 MIME 类型
     * @param width 图片宽度
     * @param height 图片高度
     * @author Joker.X
     */
    @Immutable
    @Serializable
    data class GeneratedImageItem(
        val id: String,
        val filePath: String,
        val mimeType: String = "image/png",
        val width: Int = 0,
        val height: Int = 0,
    )

    /**
     * 编码为 JSON 文本。
     *
     * @return JSON 文本
     * @author Joker.X
     */
    fun encode(): String = json.encodeToString(GeneratedImageActivityPayload.serializer(), this)

    companion object {
        /** 当前负载版本。 */
        const val VERSION = 1

        /** 提示词摘要字符上限。 */
        const val PROMPT_LIMIT = 600

        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        /**
         * 解析持久化的展示负载。
         *
         * @param raw 工具命令文本
         * @return 生图负载，文本不是有效负载时为 null
         * @author Joker.X
         */
        fun decode(raw: String?): GeneratedImageActivityPayload? {
            if (raw.isNullOrBlank()) return null
            val trimmed = raw.trim()
            if (!trimmed.startsWith("{")) return null
            return runCatching { json.decodeFromString(GeneratedImageActivityPayload.serializer(), trimmed) }.getOrNull()
        }

        /**
         * 从工具调用参数构造运行中的初始负载。
         *
         * @param argumentsJson 工具调用参数 JSON 文本
         * @return 初始负载，参数不是合法对象时为 null
         * @author Joker.X
         */
        fun initialFromArguments(argumentsJson: String): GeneratedImageActivityPayload? {
            val args = runCatching { json.parseToJsonElement(argumentsJson) as? JsonObject }.getOrNull() ?: return null
            val prompt = args.string("prompt").trim().take(PROMPT_LIMIT)
            val ratio = args.string("aspect_ratio").trim().ifEmpty { "auto" }
            val resolution = args.string("resolution").trim()
            val count = (args["count"] as? JsonPrimitive)?.intOrNull?.coerceIn(1, 4) ?: 1
            val refCount = (args["reference_images"] as? JsonArray)?.size ?: 0
            return GeneratedImageActivityPayload(
                prompt = prompt,
                aspectRatio = ratio,
                resolution = resolution,
                requestedCount = count,
                referenceCount = refCount,
            )
        }

        /**
         * 从工具调用参数构造列表页摘要需要的初始负载。
         *
         * @param argumentsJson 工具调用参数 JSON 文本
         * @return 初始负载，参数非法时为 null
         * @author Joker.X
         */
        fun summarizeArguments(argumentsJson: String): String? {
            val args = runCatching { json.parseToJsonElement(argumentsJson) as? JsonObject }.getOrNull() ?: return null
            val refCount = (args["reference_images"] as? JsonArray)?.size ?: 0
            val count = (args["count"] as? JsonPrimitive)?.intOrNull?.coerceIn(1, 4) ?: 1
            val action = if (refCount > 0) "编辑图片" else "生成图片"
            return if (count > 1) "$action · $count 张" else action
        }

        private fun JsonObject.string(key: String): String = (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
    }
}
