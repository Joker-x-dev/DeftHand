package com.joker.defthand.feature.ai.api.model.mcp

import kotlinx.serialization.Serializable

/**
 * 已配置的 MCP 服务器集合。
 *
 * 整个集合以单个 JSON 文本持久化，读取与保存都经过 [normalized]，避免缺失标识与重复标识
 * 进入运行期。空集合是合法状态：此时没有任何外部服务器，工具目录只包含内置工具。
 *
 * @param servers 已保存的服务器，按用户新增顺序排列
 * @author Joker.X
 */
@Serializable
data class McpServerConfigEntries(
    val servers: List<McpServerConfig> = emptyList(),
) {

    /**
     * 收敛集合取值。
     *
     * 丢弃缺失标识与重复标识的条目，条目内容按 [McpServerConfig.normalized] 收敛；同名服务器
     * 允许存在，名称只用于展示与工具名分组，不作为唯一键。
     *
     * @return 收敛后的集合
     * @author Joker.X
     */
    fun normalized(): McpServerConfigEntries {
        val seen = mutableSetOf<String>()
        return McpServerConfigEntries(
            servers = servers.mapNotNull { server ->
                val normalized = server.normalized()
                if (normalized.id.isEmpty() || !seen.add(normalized.id)) null else normalized
            },
        )
    }
}
