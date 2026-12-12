package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 会话标题自动生成设置。
 *
 * [providerConfigId] 为空表示跟随当前对话使用的模型；指定已保存供应商配置时优先使用该配置生成标题，
 * 便于用小模型降低开销。配置已被删除或停用时回落到当前对话模型。
 * [reasoningEffort] 为空表示自动选择最低可用思考强度（优先关闭思考），非空时使用对应强度。
 *
 * 枚举与强度取值都是持久化格式，重命名会破坏已保存设置。
 *
 * @param enabled 是否在首轮对话结束后自动生成标题
 * @param providerConfigId 指定供应商配置标识，空字符串表示跟随当前模型
 * @param reasoningEffort 标题生成的思考强度，null 表示自动选择最低强度
 * @author Joker.X
 */
@Serializable
data class AiConversationTitleSettings(
    val enabled: Boolean = true,
    val providerConfigId: String = "",
    val reasoningEffort: String? = null,
) {

    /** 解析后的思考强度，自动或非法取值时为 null。 */
    val resolvedReasoningEffort: ReasoningEffort?
        get() = ReasoningEffort.fromWireValue(reasoningEffort)

    companion object {

        /** 端侧模型的配置标识；供应商配置标识为随机标识，不会与该值冲突。 */
        const val LOCAL_CONFIG_ID = "local"
    }

    /**
     * 收敛设置取值。
     *
     * 供应商标识去空白；思考强度只保留可解析的请求取值，非法内容按自动处理。
     *
     * @return 收敛后的设置
     * @author Joker.X
     */
    fun normalized(): AiConversationTitleSettings = copy(
        providerConfigId = providerConfigId.trim(),
        reasoningEffort = resolvedReasoningEffort?.wireValue,
    )
}

/**
 * 会话标题设置的 JSON 编解码。
 *
 * 设置以单个 JSON 文本持久化；解码容忍未知字段、缺失字段与非法取值，无法解析时返回 null，
 * 由仓库回落默认设置。
 *
 * @author Joker.X
 */
internal object AiConversationTitleSettingsCodec {

    /** 设置编解码器。 */
    private val json = Json {
        // 新增字段不破坏旧版本读取。
        ignoreUnknownKeys = true
        // 非法枚举取值回落到字段默认值。
        coerceInputValues = true
        encodeDefaults = true
    }

    /**
     * 编码为 JSON 文本。
     *
     * @param settings 标题设置
     * @return JSON 文本
     * @author Joker.X
     */
    fun encode(settings: AiConversationTitleSettings): String =
        json.encodeToString(AiConversationTitleSettings.serializer(), settings.normalized())

    /**
     * 解码 JSON 文本。
     *
     * @param raw 已保存的 JSON 文本，null 或空白表示未保存
     * @return 标题设置，内容缺失或无法解析时为 null
     * @author Joker.X
     */
    fun decodeOrNull(raw: String?): AiConversationTitleSettings? {
        val text = raw?.takeIf { it.isNotBlank() } ?: return null
        return runCatching {
            json.decodeFromString(AiConversationTitleSettings.serializer(), text)
        }.getOrNull()?.normalized()
    }
}
