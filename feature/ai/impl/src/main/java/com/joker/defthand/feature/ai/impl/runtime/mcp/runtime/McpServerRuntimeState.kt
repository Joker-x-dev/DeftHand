package com.joker.defthand.feature.ai.impl.runtime.mcp.runtime

import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpDiscoveryTruncation
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpFailureCode

/**
 * MCP 服务器连接状态。
 *
 * 状态只描述本进程与服务器的连接，不进入持久化存储：进程重启后重新发现，
 * 避免把上次运行期的工具清单当作当前服务端声明。
 *
 * @author Joker.X
 */
internal enum class McpConnectionStatus {

    /** 尚未发起连接。 */
    IDLE,

    /** 正在握手或拉取工具清单。 */
    CONNECTING,

    /** 已连接，远端工具已登记。 */
    CONNECTED,

    /** 最近一次连接或发现失败。 */
    FAILED,
}

/**
 * MCP 服务器运行期状态。
 *
 * 供服务器页展示连接结果：协议版本、工具总数、成功登记数量、同名冲突数量与失败原因。
 * 失败原因使用稳定的 [McpFailureCode]，说明文本已截断且不含凭据。
 *
 * @param serverId 服务器标识
 * @param status 连接状态
 * @param protocolVersion 协商后的协议版本
 * @param remoteServerName 服务端自报名称
 * @param toolCount 服务端声明的工具总数
 * @param registeredCount 成功登记到动态注册表的工具数
 * @param conflictCount 因同名被拒绝的工具数
 * @param truncated 工具清单是否因上限被截断
 * @param failureCode 失败类别，成功时为 null
 * @param failureDetail 失败说明
 * @author Joker.X
 */
internal data class McpServerRuntimeState(
    val serverId: String,
    val status: McpConnectionStatus = McpConnectionStatus.IDLE,
    val protocolVersion: String = "",
    val remoteServerName: String = "",
    val toolCount: Int = 0,
    val registeredCount: Int = 0,
    val conflictCount: Int = 0,
    val truncated: Boolean = false,
    val truncationReason: String? = null,
    val failureCode: McpFailureCode? = null,
    val failureDetail: String = "",
)

/**
 * 连接测试结果。
 *
 * 测试连接不登记工具，只验证地址、认证与工具清单可读，用于保存前确认配置可用。
 *
 * @author Joker.X
 */
internal sealed interface McpConnectionTest {

    /**
     * 连接成功。
     *
     * @param protocolVersion 协商后的协议版本
     * @param serverName 服务端名称
     * @param toolCount 服务端声明的工具数量
     * @param truncated 工具清单是否被截断
     * @author Joker.X
     */
    data class Success(
        val protocolVersion: String,
        val serverName: String,
        val toolCount: Int,
        val truncated: Boolean = false,
    ) : McpConnectionTest

    /**
     * 连接失败。
     *
     * @param code 失败类别
     * @param detail 失败说明
     * @author Joker.X
     */
    data class Failure(
        val code: McpFailureCode,
        val detail: String,
    ) : McpConnectionTest
}
