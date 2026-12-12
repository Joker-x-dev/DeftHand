package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfigEntries
import javax.inject.Inject

/**
 * 基于 MMKV 的 MCP 服务器配置数据源。
 *
 * 存储键固定为单键 JSON，读写统一经过 [McpServerConfigCodec]；写入前收敛取值，读取后同样收敛，
 * 保证非法条目与重复标识不会进入连接管理。
 *
 * @author Joker.X
 */
internal class McpServerConfigStoreDataSourceImpl @Inject constructor() : McpServerConfigStoreDataSource {

    private companion object {

        /** MCP 服务器配置存储键。 */
        const val KEY_MCP_SERVERS = "ai_mcp_servers"
    }

    override suspend fun readEntries(): McpServerConfigEntries? =
        McpServerConfigCodec.decodeOrNull(MMKVUtils.getString(KEY_MCP_SERVERS, ""))

    override suspend fun writeEntries(entries: McpServerConfigEntries): Result<Unit> = runCatching {
        // 只写入收敛后的集合，避免重复标识与悬空条目落库。
        MMKVUtils.putString(KEY_MCP_SERVERS, McpServerConfigCodec.encode(entries))
    }

    override suspend fun clearEntries(): Result<Unit> = runCatching {
        MMKVUtils.remove(KEY_MCP_SERVERS)
    }
}
