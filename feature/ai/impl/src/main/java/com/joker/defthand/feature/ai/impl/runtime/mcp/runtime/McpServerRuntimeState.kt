package com.joker.defthand.feature.ai.impl.runtime.mcp.runtime

import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpFailureCode
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpBearerChallenge

/**
 * MCP 服务器连接状态。
 *
 * 状态只描述本进程与服务器的连接，不进入持久化存储：进程重启后按配置中最近一次发现的协议版本
 * 与 TTL 决定是否重新刷新。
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
 * 供服务器页展示连接结果：协议版本、工具总数、被截断状态与失败原因。失败原因使用稳定的
 * [McpFailureCode]，说明文本已截断且不含凭据。
 *
 * @param serverId 服务器标识
 * @param status 连接状态
 * @param protocolVersion 协商后的协议版本
 * @param remoteServerName 服务端自报名称
 * @param toolCount 服务端声明的工具总数
 * @param registeredCount 已登记的工具数
 * @param truncated 工具清单是否因上限被截断
 * @param truncationReason 截断原因线值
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
    val truncated: Boolean = false,
    val truncationReason: String? = null,
    val failureCode: McpFailureCode? = null,
    val failureDetail: String = "",
)

/**
 * 连接测试结果。
 *
 * 测试连接不持久化工具目录，只验证地址、认证与工具发现是否成功。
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
     * @param oauthChallenge 401/403 响应携带的 Bearer 挑战，用于检测 OAuth 需求
     * @author Joker.X
     */
    data class Failure(
        val code: McpFailureCode,
        val detail: String,
        val oauthChallenge: McpBearerChallenge? = null,
    ) : McpConnectionTest
}
