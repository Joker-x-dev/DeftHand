package com.joker.defthand.feature.ai.impl.model

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * 用户消息图片的持久化编解码。
 *
 * 消息表的图片列保存 data URL 数组，与 Eta 的存法一致；解码失败按空列表处理，
 * 避免一条损坏的记录导致整段历史无法回看。
 *
 * @author Joker.X
 */
internal object AiChatImageJson {

    /** 空图片列，与消息表默认值一致。 */
    const val EMPTY = "[]"

    /**
     * 把图片 data URL 编码为消息列文本。
     *
     * @param images 图片 data URL 列表
     * @return JSON 数组文本
     * @author Joker.X
     */
    fun encode(images: List<String>): String =
        if (images.isEmpty()) EMPTY else Json.encodeToString(IMAGE_LIST, images)

    /**
     * 把消息列文本还原为图片 data URL。
     *
     * @param json 消息列文本
     * @return 图片 data URL 列表，内容损坏时为空列表
     * @author Joker.X
     */
    fun decode(json: String): List<String> = runCatching {
        Json.decodeFromString(IMAGE_LIST, json)
    }.getOrDefault(emptyList()).filter { image -> image.isNotBlank() }

    /** 图片 data URL 列表的序列化器。 */
    private val IMAGE_LIST = ListSerializer(String.serializer())
}

/**
 * 把已保存的图片 data URL 还原为输入栏附件。
 *
 * 重发一轮带图消息时沿用输入栏附件类型，模型图片输入与初次发送保持一致。
 *
 * @param prefix 附件标识前缀，用于区分不同轮次
 * @return 图片附件列表，格式非法的项被跳过
 * @author Joker.X
 */
internal fun List<String>.toComposerImages(prefix: String): List<AiComposerAttachment.Image> =
    mapIndexedNotNull { index, dataUrl ->
        if (!dataUrl.startsWith("data:", ignoreCase = true)) return@mapIndexedNotNull null
        val header = dataUrl.substringAfter("data:").substringBefore(',')
        val mimeType = header.substringBefore(';').ifBlank { "image/*" }
        val base64 = dataUrl.substringAfter("base64,", "")
        if (base64.isBlank()) return@mapIndexedNotNull null
        AiComposerAttachment.Image(
            id = prefix + "-" + index,
            displayName = "image-" + (index + 1),
            dataUrl = dataUrl,
            mimeType = mimeType,
            // 只用于模型输入的字节数估算，不参与解码。
            bytes = (base64.length * 3 / 4).coerceAtLeast(1),
        )
    }
