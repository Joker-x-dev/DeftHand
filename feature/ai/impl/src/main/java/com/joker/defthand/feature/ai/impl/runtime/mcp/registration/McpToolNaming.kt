package com.joker.defthand.feature.ai.impl.runtime.mcp.registration

import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpRemoteTool

/**
 * 远端工具在本地工具目录中的命名与说明。
 *
 * 工具名统一以 [PREFIX] 开头，理由有两点：外部工具的内容与来源不可预知，
 * `AgentSensitiveToolPolicy` 以该前缀把原始参数与结果排除在持久会话之外；同一服务器内的
 * 远端工具名以服务器名片段分组，避免两台服务器声明同名工具时相互覆盖。
 *
 * 名称会被收敛到模型 function name 允许的字符集与长度，远端工具名中不允许的字符替换为下划线，
 * 保证发布的 Schema 始终可被模型接口接受。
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

    /** 服务器名无法生成片段时使用的前缀。 */
    private const val FALLBACK_SLUG = "s"

    /** 名称允许的字符。 */
    private val INVALID_CHARS = Regex("[^a-z0-9_]+")

    /** 连续下划线。 */
    private val REPEATED_UNDERSCORES = Regex("_+")

    /**
     * 计算远端工具在本地目录中的名称。
     *
     * @param server 服务器配置
     * @param remoteName 远端工具名
     * @return 收敛到合法字符集与长度的工具名
     * @author Joker.X
     */
    fun registeredName(server: McpServerConfig, remoteName: String): String {
        val slug = slug(server)
        val tool = sanitize(remoteName).ifEmpty { "tool" }
        val budget = (MAX_NAME_LENGTH - PREFIX.length - slug.length - 1).coerceAtLeast(1)
        return PREFIX + slug + "_" + tool.take(budget)
    }

    /**
     * 计算服务器名片段。
     *
     * 名称全为非法字符时回落配置标识，使同一服务器在其名称被改写后仍能稳定生成同名工具。
     *
     * @param server 服务器配置
     * @return 服务器名片段
     * @author Joker.X
     */
    fun slug(server: McpServerConfig): String {
        val fromName = sanitize(server.name).take(MAX_SLUG_LENGTH).trimEnd('_')
        if (fromName.isNotEmpty()) return fromName
        val fromId = sanitize(server.id).take(6)
        return FALLBACK_SLUG + fromId
    }

    /**
     * 构造面向模型的工具说明。
     *
     * 说明前缀标注服务器名称，使模型与用户都能区分外部工具与内置工具。
     *
     * @param server 服务器配置
     * @param tool 远端工具声明
     * @return 带来源前缀的工具说明
     * @author Joker.X
     */
    fun description(server: McpServerConfig, tool: McpRemoteTool): String {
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
