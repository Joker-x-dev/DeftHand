package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.feature.ai.api.model.mcp.McpAuthorizationType
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfigEntries
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * MCP 服务器配置集合的 JSON 编解码。
 *
 * 配置集合以单个 JSON 文本持久化。解码容忍未知字段（跨版本新增字段不破坏旧读取）、缺失字段
 * （回落字段默认值）与非法枚举取值（回落默认值）；无法解析的内容返回 null，由仓库回落到空集合。
 * 旧版本配置中的明文 `bearerToken` 在解码时单独提取，由数据层迁移到安全存储并从配置 JSON 中移除。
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
     * 解码结果。
     *
     * @param entries 配置集合
     * @param legacyBearerTokens 旧配置中提取的明文 Bearer 令牌，按服务器标识索引
     * @param needsRewrite 是否需要回写迁移后的配置
     * @author Joker.X
     */
    data class Decoded(
        val entries: McpServerConfigEntries,
        val legacyBearerTokens: Map<String, String> = emptyMap(),
        val needsRewrite: Boolean = false,
    )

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
    fun decodeOrNull(raw: String?): McpServerConfigEntries? = decode(raw)?.entries

    /**
     * 解码并提取旧版本令牌。
     *
     * @param raw 已保存的 JSON 文本
     * @return 解码结果，缺失或无法解析时为 null
     * @author Joker.X
     */
    fun decode(raw: String?): Decoded? {
        val text = raw?.takeIf { it.isNotBlank() } ?: return null
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null
        val servers = root["servers"] as? JsonArray ?: return Decoded(McpServerConfigEntries())
        val tokens = linkedMapOf<String, String>()
        var needsRewrite = false
        val migrated = mutableListOf<McpServerConfig>()
        servers.forEach { element ->
            val objectValue = element as? JsonObject ?: return@forEach
            val id = (objectValue["id"] as? JsonPrimitive)?.content?.trim().orEmpty()
            val legacyToken = (objectValue["bearerToken"] as? JsonPrimitive)?.content?.trim()
            val withoutToken = if (objectValue.containsKey("bearerToken")) {
                needsRewrite = true
                buildJsonObject {
                    objectValue.forEach { (key, value) -> if (key != "bearerToken") put(key, value) }
                }
            } else {
                objectValue
            }
            val parsed = runCatching { json.decodeFromJsonElement(McpServerConfig.serializer(), withoutToken) }
                .getOrNull() ?: return@forEach
            if (id.isNotEmpty() && !legacyToken.isNullOrEmpty()) {
                tokens[id] = legacyToken
                // 旧配置带令牌但没有认证方式字段时标记为 Bearer，保留原有认证能力。
                if (!objectValue.containsKey("authorizationType")) {
                    migrated += parsed.copy(authorizationType = McpAuthorizationType.BEARER)
                } else {
                    migrated += parsed
                }
            } else {
                migrated += parsed
            }
        }
        return Decoded(
            entries = McpServerConfigEntries(migrated).normalized(),
            legacyBearerTokens = tokens,
            needsRewrite = needsRewrite,
        )
    }
}
