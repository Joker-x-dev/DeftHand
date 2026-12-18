package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.feature.ai.api.model.subagent.SubagentSettings
import kotlinx.serialization.json.Json

/**
 * 子智能体设置的 JSON 编解码。
 *
 * 解码容忍未知字段与缺失字段：跨版本新增字段不破坏旧读取，缺失项回落默认值，
 * 空白模型标识、非法思考强度与越界并发、步数在 [SubagentSettings.normalized] 中收敛。
 */
internal object SubagentSettingsCodec {

    /** 设置编解码器。 */
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    /**
     * 编码为 JSON 文本。
     *
     * @param settings 子智能体设置
     * @return JSON 文本
     */
    fun encode(settings: SubagentSettings): String =
        json.encodeToString(SubagentSettings.serializer(), settings.normalized())

    /**
     * 解码 JSON 文本。
     *
     * @param raw 已保存的 JSON 文本，null 或空白表示未保存
     * @return 设置，内容缺失或无法解析时为 null
     */
    fun decodeOrNull(raw: String?): SubagentSettings? {
        val text = raw?.takeIf { it.isNotBlank() } ?: return null
        return runCatching {
            json.decodeFromString(SubagentSettings.serializer(), text)
        }.getOrNull()?.normalized()
    }
}
