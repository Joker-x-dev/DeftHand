package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfigEntries
import javax.inject.Inject

/**
 * 基于 MMKV 的 MCP 服务器配置数据源。
 *
 * 存储键固定为单键 JSON，读写统一经过 [McpServerConfigCodec]；写入前收敛取值，读取后同样收敛，
 * 保证非法条目与重复标识不会进入连接管理。普通配置不再包含令牌；旧配置中的明文 Bearer 令牌
 * 在读取时迁移到 [McpServerSecretStore]，并从配置 JSON 中移除。
 *
 * @param secretStore 凭据安全存储，用于迁移旧明文 Bearer 令牌
 * @author Joker.X
 */
internal class McpServerConfigStoreDataSourceImpl @Inject constructor(
    private val secretStore: McpServerSecretStore,
) : McpServerConfigStoreDataSource {

    private companion object {

        /** MCP 服务器配置存储键。 */
        const val KEY_MCP_SERVERS = "ai_mcp_servers"
    }

    /** 读取配置并在需要时完成旧令牌迁移。 */
    override suspend fun readEntries(): McpServerConfigEntries? {
        val raw = MMKVUtils.getString(KEY_MCP_SERVERS, "")
        val decoded = McpServerConfigCodec.decode(raw) ?: return null
        if (decoded.legacyBearerTokens.isEmpty() && !decoded.needsRewrite) return decoded.entries
        var entries = decoded.entries
        decoded.legacyBearerTokens.forEach { (serverId, token) ->
            val stored = secretStore.readBearerToken(serverId)
            // 已有新令牌时不覆盖，只清理旧配置中的明文副本。
            if (stored.isNullOrBlank()) {
                val saved = secretStore.writeBearerToken(serverId, token)
                if (saved.isFailure) return entries
                entries = McpServerConfigEntries(
                    entries.servers.map { server ->
                        if (server.id == serverId && server.authorizationType == com.joker.defthand.feature.ai.api.model.mcp.McpAuthorizationType.NONE) {
                            server.copy(authorizationType = com.joker.defthand.feature.ai.api.model.mcp.McpAuthorizationType.BEARER)
                        } else {
                            server
                        }
                    },
                )
            }
        }
        // 所有令牌迁移成功后才回写不含明文的配置。
        if (decoded.legacyBearerTokens.keys.all { id -> !secretStore.readBearerToken(id).isNullOrBlank() }) {
            MMKVUtils.putString(KEY_MCP_SERVERS, McpServerConfigCodec.encode(entries))
        }
        return entries
    }

    /** 保存配置集合。 */
    override suspend fun writeEntries(entries: McpServerConfigEntries): Result<Unit> = runCatching {
        // 只写入收敛后的集合，避免重复标识与悬空条目落库。
        MMKVUtils.putString(KEY_MCP_SERVERS, McpServerConfigCodec.encode(entries))
    }

    /** 清除配置集合。 */
    override suspend fun clearEntries(): Result<Unit> = runCatching {
        MMKVUtils.remove(KEY_MCP_SERVERS)
    }
}
