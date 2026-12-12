package com.joker.defthand.core.model.request


import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 更新用户信息请求模型
 *
 * 所有字段默认为 null，序列化时仅传递非空字段，后端根据实际传递的字段进行局部更新。
 *
 * @param nickName 昵称
 * @param avatarUrl 头像 URL
 * @param gender 性别 0-未知 1-男 2-女
 * @author Joker.X
 */
@Serializable(with = UpdatePersonInfoRequestSerializer::class)
data class UpdatePersonInfoRequest(

    /**
     * 昵称
     */
    val nickName: String? = null,

    /**
     * 头像 URL
     */
    val avatarUrl: String? = null,

    /**
     * 性别 0-未知 1-男 2-女
     */
    val gender: Int? = null
)

/**
 * 更新用户信息请求自定义序列化器
 * 序列化时过滤 null 值字段，实现后端局部更新
 *
 * @author Joker.X
 */
private object UpdatePersonInfoRequestSerializer : KSerializer<UpdatePersonInfoRequest> {

    /**
     * 序列化描述符
     */
    override val descriptor: SerialDescriptor =
        buildClassSerialDescriptor("UpdatePersonInfoRequest")

    /**
     * 序列化请求对象，仅写入非空字段
     *
     * @param encoder 序列化编码器
     * @param value 待序列化的请求对象
     * @throws SerializationException 非 JSON 编码器时抛出
     * @author Joker.X
     */
    override fun serialize(encoder: Encoder, value: UpdatePersonInfoRequest) {
        val jsonEncoder = encoder as? JsonEncoder
            ?: throw SerializationException("仅支持 JSON 格式")

        val json = buildJsonObject {
            value.nickName?.let { put("nickName", JsonPrimitive(it)) }
            value.avatarUrl?.let { put("avatarUrl", JsonPrimitive(it)) }
            value.gender?.let { put("gender", JsonPrimitive(it)) }
        }

        jsonEncoder.encodeJsonElement(json)
    }

    /**
     * 反序列化请求对象
     *
     * @param decoder 序列化解码器
     * @return 更新用户信息请求对象
     * @throws SerializationException 非 JSON 解码器时抛出
     * @author Joker.X
     */
    override fun deserialize(decoder: Decoder): UpdatePersonInfoRequest {
        val jsonDecoder = decoder as? JsonDecoder
            ?: throw SerializationException("仅支持 JSON 格式")

        val json = jsonDecoder.decodeJsonElement().jsonObject
        return UpdatePersonInfoRequest(
            nickName = json["nickName"]?.jsonPrimitive?.content,
            avatarUrl = json["avatarUrl"]?.jsonPrimitive?.content,
            gender = json["gender"]?.jsonPrimitive?.content?.toIntOrNull()
        )
    }
}
