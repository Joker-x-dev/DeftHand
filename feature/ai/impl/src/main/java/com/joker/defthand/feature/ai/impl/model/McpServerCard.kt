package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpFailureCode
import com.joker.defthand.feature.ai.impl.runtime.mcp.runtime.McpConnectionStatus

/**
 * MCP 服务器列表条目。
 *
 * 配置字段来自仓库，连接字段来自连接管理，两者在 ViewModel 内合并为可直接渲染的数据，
 * 界面不再分别读取两个状态源。
 *
 * @param id 服务器标识
 * @param name 服务器显示名称
 * @param url JSON-RPC 端点
 * @param enabled 是否启用
 * @param status 连接状态
 * @param protocolVersion 协商后的协议版本
 * @param toolCount 服务端声明的工具数量
 * @param registeredCount 已登记的工具数量
 * @param conflictCount 因同名被拒绝的工具数量
 * @param failureCode 最近一次失败类别
 * @param failureDetail 最近一次失败说明
 * @author Joker.X
 */
internal data class McpServerCard(
    val id: String,
    val name: String,
    val url: String,
    val enabled: Boolean,
    val status: McpConnectionStatus = McpConnectionStatus.IDLE,
    val protocolVersion: String = "",
    val toolCount: Int = 0,
    val registeredCount: Int = 0,
    val conflictCount: Int = 0,
    val failureCode: McpFailureCode? = null,
    val failureDetail: String = "",
)

/**
 * 服务器编辑草稿。
 *
 * 承载新增与编辑共用的表单输入，[serverId] 为空表示新增。Bearer Token 与请求头只存在于草稿与
 * 配置中，界面以密文展示，不进入列表摘要与日志。
 *
 * @param serverId 服务器标识，空字符串表示新增
 * @param name 服务器名称输入
 * @param url 端点地址输入
 * @param token Bearer Token 输入
 * @param enabled 启用状态，编辑已有配置时沿用原值
 * @param headers 附加请求头
 * @author Joker.X
 */
internal data class McpServerEditorDraft(
    val serverId: String = "",
    val name: String = "",
    val url: String = "",
    val token: String = "",
    val enabled: Boolean = true,
    val headers: List<ProviderCustomHeader> = emptyList(),
) {

    /** 是否为新增草稿。 */
    val isNew: Boolean
        get() = serverId.isEmpty()

    /**
     * 转换为配置模型。
     *
     * @return 服务器配置
     * @author Joker.X
     */
    fun toConfig(): McpServerConfig = McpServerConfig(
        id = serverId,
        name = name,
        url = url,
        bearerToken = token,
        enabled = enabled,
        customHeaders = headers,
    ).normalized()

    companion object {

        /**
         * 由已保存配置构造编辑草稿。
         *
         * @param config 已保存配置
         * @return 编辑草稿
         * @author Joker.X
         */
        fun from(config: McpServerConfig): McpServerEditorDraft = McpServerEditorDraft(
            serverId = config.id,
            name = config.name,
            url = config.url,
            token = config.bearerToken,
            enabled = config.enabled,
            headers = config.customHeaders,
        )
    }
}

/**
 * 表单校验失败描述。
 *
 * 只描述失败原因与出错位置，文案由界面按资源映射，避免把展示文本写进 ViewModel。
 *
 * @param code 失败类别
 * @param headerIndex 出错请求头的下标，非请求头错误时为 -1
 * @author Joker.X
 */
internal data class McpEditorError(
    val code: McpEditorErrorCode,
    val headerIndex: Int = -1,
)

/**
 * 表单校验失败原因。
 *
 * @author Joker.X
 */
internal enum class McpEditorErrorCode {

    /** 名称为空。 */
    NAME_REQUIRED,

    /** 地址不是合法 HTTP 端点。 */
    INVALID_URL,

    /** 请求头名称为空或由系统管理。 */
    HEADER_NAME_FORBIDDEN,

    /** 请求头名称包含非法字符。 */
    HEADER_NAME_CHARSET,

    /** 请求头名称重复。 */
    HEADER_NAME_DUPLICATED,

    /** 请求头取值包含非可打印字符。 */
    HEADER_VALUE_INVALID,
}

/**
 * 连接测试状态。
 *
 * @author Joker.X
 */
internal sealed interface McpServerTestState {

    /** 未测试或测试结果已清除。 */
    data object Idle : McpServerTestState

    /** 正在测试。 */
    data object Running : McpServerTestState

    /**
     * 测试成功。
     *
     * @param protocolVersion 协商后的协议版本
     * @param serverName 服务端名称
     * @param toolCount 工具数量
     * @param truncated 工具清单是否被截断
     * @author Joker.X
     */
    data class Success(
        val protocolVersion: String,
        val serverName: String,
        val toolCount: Int,
        val truncated: Boolean = false,
    ) : McpServerTestState

    /**
     * 测试失败。
     *
     * @param code 失败类别
     * @param detail 失败说明
     * @author Joker.X
     */
    data class Failure(
        val code: McpFailureCode,
        val detail: String,
    ) : McpServerTestState
}

/**
 * 操作结果提示。
 *
 * @author Joker.X
 */
internal enum class McpServersNotice {

    /** 保存成功。 */
    SAVED,

    /** 删除成功。 */
    DELETED,

    /** 保存失败。 */
    SAVE_FAILED,

    /** 删除失败。 */
    DELETE_FAILED,

    /** 启停失败。 */
    TOGGLE_FAILED,
}
