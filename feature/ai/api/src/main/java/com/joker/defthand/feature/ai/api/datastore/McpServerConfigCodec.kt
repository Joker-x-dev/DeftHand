package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfigEntries
import kotlinx.serialization.json.Json

/**
 * MCP 服务器配置集合的 JSON 编解码。
 *
 * 配置集合以单个 JSON 文本持久化。解码容忍未知字段（跨版本新增字段不破坏旧读取）、缺失字段
 * （回落字段默认值）与非法枚举取值（回落默认值）；无法解析的内容返回 null，由仓库回落到空集合。
 *
 * @author Joker.X
 */
internal object McpServerConfigCodec {

    /** 配置编解码器。 */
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
     * @param entries 配置集合
     * @return JSON 文本
     * @author Joker.X
     */
    fun encode(entries: McpServerConfigEntries): String =
        json.encodeToString(McpServerConfigEntries.serializer(), entries.normalized())

    /**
     * 解码 JSON 文本。
     *
     * @param raw 已保存的 JSON 文本，null 或空白表示未保存
     * @return 配置集合，内容缺失或无法解析时为 null
     * @author Joker.X
     */
    fun decodeOrNull(raw: String?): McpServerConfigEntries? {
        val text = raw?.takeIf { it.isNotBlank() } ?: return null
        return runCatching {
            json.decodeFromString(McpServerConfigEntries.serializer(), text)
        }.getOrNull()?.normalized()
    }
}
