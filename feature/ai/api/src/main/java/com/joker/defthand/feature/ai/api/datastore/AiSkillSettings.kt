package com.joker.defthand.feature.ai.api.datastore

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 技能持久化设置。
 *
 * 只保存用户对单个技能的启用选择：技能本体由内置 assets 与安装目录提供，不进入键值存储，
 * 因此设置里只记「被关闭的技能标识」。未出现在集合中的技能视为启用，
 * 这样新增内置技能与重新安装的技能默认可用，不需要迁移旧数据。
 *
 * @param disabledSkillIds 被用户关闭的技能标识
 * @author Joker.X
 */
@Serializable
data class AiSkillSettings(
    val disabledSkillIds: List<String> = emptyList(),
) {

    /**
     * 收敛技能标识集合。
     *
     * 空白标识没有语义，重复项只保留一条；排序保证同一集合写出稳定的 JSON 文本。
     *
     * @return 收敛后的设置
     * @author Joker.X
     */
    fun normalized(): AiSkillSettings = copy(
        disabledSkillIds = disabledSkillIds
            .map { id -> id.trim() }
            .filter { id -> id.isNotEmpty() }
            .distinct()
            .sorted(),
    )
}

/**
 * 技能设置的 JSON 编解码。
 *
 * 设置以单个 JSON 文本持久化。解码容忍未知字段（跨版本新增字段不破坏旧读取）、缺失字段
 * （回落字段默认值）；无法解析的内容返回 null，由仓库回落默认设置。
 *
 * @author Joker.X
 */
internal object AiSkillSettingsCodec {

    /** 设置编解码器。 */
    private val json = Json {
        // 新增字段不破坏旧版本读取。
        ignoreUnknownKeys = true
        // 非法取值回落到字段默认值。
        coerceInputValues = true
        encodeDefaults = true
    }

    /**
     * 编码为 JSON 文本。
     *
     * @param settings 技能设置
     * @return JSON 文本
     * @author Joker.X
     */
    fun encode(settings: AiSkillSettings): String =
        json.encodeToString(AiSkillSettings.serializer(), settings.normalized())

    /**
     * 解码 JSON 文本。
     *
     * @param raw 已保存的 JSON 文本，null 或空白表示未保存
     * @return 技能设置，内容缺失或无法解析时为 null
     * @author Joker.X
     */
    fun decodeOrNull(raw: String?): AiSkillSettings? {
        val text = raw?.takeIf { content -> content.isNotBlank() } ?: return null
        return runCatching {
            json.decodeFromString(AiSkillSettings.serializer(), text)
        }.getOrNull()?.normalized()
    }
}
