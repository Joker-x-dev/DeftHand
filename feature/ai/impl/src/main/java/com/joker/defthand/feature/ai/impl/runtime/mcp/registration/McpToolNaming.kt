package com.joker.defthand.feature.ai.impl.runtime.mcp.registration

import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.api.model.mcp.McpToolDefinition
import com.joker.defthand.feature.ai.impl.runtime.mcp.runtime.McpRunSnapshot

/**
 * 远端工具在本地工具目录中的命名与说明。
 *
 * 工具名统一以 [PREFIX] 开头，理由有两点：外部工具的内容与来源不可预知，
 * `AgentSensitiveToolPolicy` 以该前缀把原始参数与结果排除在持久会话之外；名称包含服务器标识片段、
 * 规范化工具名与稳定哈希摘要，避免两台服务器声明同名工具时相互覆盖，并在刷新前后保持稳定。
 *
 * @author Joker.X
 */
internal object McpToolNaming {

    /** 外部工具名前缀，与敏感工具策略使用的判定前缀保持一致。 */
    const val PREFIX = "mcp_"

    /** 工具名最大长度。 */
    const val MAX_NAME_LENGTH = 64

    /** 服务器名片段最大长度。 */
    const val MAX_SLUG_LENGTH = 20

    /** 工具名合法字符集。 */
    private val INVALID_CHARS = Regex("[^a-z0-9_]+")

    /** 连续下划线。 */
    private val REPEATED_UNDERSCORES = Regex("_+")

    /**
     * 计算远端工具在本地目录中的稳定名称。
     *
     * @param server 服务器配置
     * @param remoteName 远端工具名
     * @return 收敛到合法字符集与长度的工具名
     * @author Joker.X
     */
    fun registeredName(server: McpServerConfig, remoteName: String): String =
        McpRunSnapshot.modelToolName(server.id, remoteName)

    /**
     * 计算服务器名片段。
     *
     * @param server 服务器配置
     * @return 服务器名片段
     * @author Joker.X
     */
    fun slug(server: McpServerConfig): String {
        val fromName = sanitize(server.name).take(MAX_SLUG_LENGTH).trimEnd('_')
        if (fromName.isNotEmpty()) return fromName
        val fromId = sanitize(server.id).take(6)
        return "s" + fromId
    }

    /**
     * 构造面向模型的工具说明。
     *
     * @param server 服务器配置
     * @param tool 远端工具声明
     * @return 带来源前缀的工具说明
     * @author Joker.X
     */
    fun description(server: McpServerConfig, tool: McpToolDefinition): String {
        val source = "[MCP·" + server.name + "] "
        val body = tool.description.ifBlank { tool.displayName }
        return source + body
    }

    /**
     * 收敛为合法工具名字符集。
     *
     * @param raw 原始文本
     * @return 只包含小写字母、数字与下划线的片段
     * @author Joker.X
     */
    private fun sanitize(raw: String): String = REPEATED_UNDERSCORES.replace(
        INVALID_CHARS.replace(raw.trim().lowercase(), "_"),
        "_",
    ).trim('_')
}
