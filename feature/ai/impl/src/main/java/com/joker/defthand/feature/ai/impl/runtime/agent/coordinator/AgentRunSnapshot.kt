package com.joker.defthand.feature.ai.impl.runtime.agent.coordinator

import com.joker.defthand.core.permission.CapabilityRequest
import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentTokenUsage
import com.joker.defthand.feature.ai.api.model.subagent.SubagentActivitySnapshot
import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * Agent 运行快照与运行阶段。
 *
 * [AgentRunPhase] 表达一次运行所处的阶段，[AgentRunSnapshot] 汇总页面渲染所需的全部业务数据：当前阶段、
 * 已产生的消息序列、进行中的工具调用、待审批请求、用量统计与错误状态。快照为不可变值，每次变化由
 * [AgentEvent] 归约产生新实例（见 [reduce]），因此页面可以按值比较并直接渲染。
 *
 * 快照承载业务数据，命名不带 `UiState` 后缀；运行阶段描述一次运行的生命周期，不表达页面加载阶段，
 * 页面阶段仍由各页面自身的 `XxxUiState` 表达。
 *
 * @author Joker.X
 */
enum class AgentRunPhase {

    /** 未启动运行。 */
    IDLE,

    /** 运行进行中。 */
    RUNNING,

    /** 运行已暂停，等待恢复。 */
    PAUSED,

    /** 运行等待工具审批决策。 */
    AWAITING_APPROVAL,

    /** 运行正常结束。 */
    COMPLETED,

    /** 运行失败。 */
    FAILED,

    /** 运行被取消。 */
    CANCELLED;

    /** 是否为终态阶段。终态不再接受后续事件。 */
    val isTerminal: Boolean
        get() = this == COMPLETED || this == FAILED || this == CANCELLED

    /** 是否为活动阶段：运行中、已暂停或等待审批，仍需展示运行状态与控制入口。 */
    val isActive: Boolean
        get() = this == RUNNING || this == PAUSED || this == AWAITING_APPROVAL
}

/**
 * 一次运行的渲染快照。
 *
 * @param phase 当前运行阶段
 * @param round 当前轮次序号，运行未开始时为 0
 * @param info 运行启动信息，未收到启动事件时为 null
 * @param messages 按产生顺序排列的消息序列
 * @param runningTools 仍在执行中的工具调用
 * @param pendingApprovals 等待外部决策的工具审批请求
 * @param usage 用量统计
 * @param retry 最近一次模型请求重试信息，无重试时为 null
 * @param compaction 最近一次上下文压缩状态，无压缩时为 null
 * @param error 失败状态，非失败阶段为 null
 * @param userImages 本轮用户消息展示用的图片 data URL，属于本次运行快照
 * @param subagents 按工具调用标识索引的最新子智能体活动快照，仅覆盖当前轮次及历史运行内的对应调用
 * @author Joker.X
 */
data class AgentRunSnapshot(
    val phase: AgentRunPhase = AgentRunPhase.IDLE,
    val round: Int = 0,
    val info: AgentRunInfo? = null,
    val messages: List<AgentRunMessage> = emptyList(),
    val runningTools: List<AgentRunningTool> = emptyList(),
    val pendingApprovals: List<AgentPendingApproval> = emptyList(),
    val usage: AgentRunUsage = AgentRunUsage(),
    val retry: AgentRunRetry? = null,
    val compaction: AgentRunCompaction? = null,
    val error: AgentRunError? = null,
    /** 是否为纯压缩运行：true 时覆盖层不应展示光圈或灵动岛。 */
    val isCompactRun: Boolean = false,
    /** 本轮用户消息展示用的图片 data URL，连续运行之间不继承。 */
    val userImages: List<String> = emptyList(),
    val subagents: Map<String, SubagentActivitySnapshot> = emptyMap(),
)

/**
 * 运行启动信息。
 *
 * @param initialImages 首轮附带的图片数量
 * @param initialImageBytes 首轮附带的图片字节数
 * @param toolCount 本轮发布的工具数量
 * @param terminalTools 是否发布文件与终端类工具
 * @author Joker.X
 */
data class AgentRunInfo(
    val initialImages: Int,
    val initialImageBytes: Int,
    val toolCount: Int,
    val terminalTools: Boolean,
)

/**
 * 运行消息。
 *
 * 按角色区分三类可渲染消息：用户请求、助手回复与工具结果。助手回复携带流式标记，
 * 页面据此决定是否展示生成中占位。
 *
 * @author Joker.X
 */
sealed interface AgentRunMessage {

    /** 消息所属轮次，用户请求固定为 0。 */
    val round: Int

    /**
     * 用户请求消息。
     *
     * @param text 用户请求正文
     * @author Joker.X
     */
    data class User(
        val text: String,
    ) : AgentRunMessage {

        /** 用户请求不属于任何模型轮次。 */
        override val round: Int
            get() = 0
    }

    /**
     * 助手回复消息。
     *
     * 同一轮次的正文增量与思考增量写入同一条消息，[streaming] 在输出结束时置为 false。
     *
     * @param round 所属轮次
     * @param text 正文内容
     * @param thinking 思考内容
     * @param streaming 是否仍在输出
     * @param usage 本轮用量，服务商未上报时为 null
     * @param thinkingBlocks 按思考块拆分的明细；旧快照或未流式下发的思考为空，读取方回落到 [thinking]
     * @author Joker.X
     */
    data class Assistant(
        override val round: Int,
        val text: String,
        val thinking: String,
        val streaming: Boolean,
        val usage: AgentTokenUsage? = null,
        val thinkingBlocks: List<AgentThinkingBlock> = emptyList(),
    ) : AgentRunMessage

    /**
     * 工具结果消息。
     *
     * @param round 所属轮次
     * @param toolCallId 工具调用标识
     * @param toolName 工具名
     * @param summary 结果摘要
     * @param success 是否执行成功，未知时为 null
     * @param sensitive 是否为敏感结果
     * @param imageCount 结果附带图片数量
     * @param imageBytes 结果附带图片字节数
     * @param command 需要展示的命令，无命令时为 null
     * @author Joker.X
     */
    data class Tool(
        override val round: Int,
        val toolCallId: String,
        val toolName: String,
        val summary: String,
        val success: Boolean?,
        val sensitive: Boolean,
        val imageCount: Int,
        val imageBytes: Int,
        val command: String?,
        /** 执行后保存的操作截图相对路径，未截图时为 null。 */
        val screenshotPath: String? = null,
        /** 工具原始结果文本，供过程弹层做结构化展示。 */
        val resultContent: String = "",
        /** 工具参数 JSON，供过程弹层分区展示。 */
        val argumentsJson: String = "",
        /** 工具执行耗时（毫秒）。 */
        val elapsedMs: Long = 0L,
    ) : AgentRunMessage
}

/**
 * 进行中的工具调用。
 *
 * @param round 所属轮次
 * @param toolCallId 工具调用标识
 * @param name 工具名
 * @param argsPreview 参数预览文本
 * @param command 需要展示的命令，无命令时为 null
 * @author Joker.X
 */
data class AgentRunningTool(
    val round: Int,
    val toolCallId: String,
    val name: String,
    val argsPreview: String,
    val command: String?,
)

/**
 * 等待决策的工具审批请求。
 *
 * @param round 发起审批的轮次
 * @param toolCallId 工具调用标识，外部决策按该标识回传
 * @param toolName 工具名
 * @param argsPreview 参数预览文本
 * @param requirement 触发审批的执行条件声明
 * @author Joker.X
 */
data class AgentPendingApproval(
    val round: Int,
    val toolCallId: String,
    val toolName: String,
    val argsPreview: String,
    val requirement: LocalToolRequirement,
    /** 仅前台授权卡片携带能力需求，不作为操作批准凭据。 */
    val authorization: CapabilityRequest? = null,
    /** 是否申请持久开启工具，独立于本次操作批准。 */
    val enableTool: Boolean = false,
)

/**
 * 模型请求重试状态。
 *
 * @param round 轮次序号
 * @param attempt 当前重试次数
 * @param maxAttempts 最大重试次数
 * @param delayMs 重试等待时长
 * @param reasonCode 触发重试的原因码
 * @author Joker.X
 */
data class AgentRunRetry(
    val round: Int,
    val attempt: Int,
    val maxAttempts: Int,
    val delayMs: Int,
    val reasonCode: String,
)

/**
 * 上下文压缩阶段。
 *
 * @author Joker.X
 */
enum class AgentCompactionPhase {

    /** 压缩开始。 */
    STARTED,

    /** 压缩完成。 */
    COMPLETED,

    /** 压缩失败。 */
    FAILED,

    /** 未知阶段。 */
    UNKNOWN;

    companion object {

        /**
         * 按事件阶段取值解析压缩阶段。
         *
         * @param phase 事件中的阶段字符串
         * @return 对应阶段，取值未知时为 [UNKNOWN]
         * @author Joker.X
         */
        fun from(phase: String): AgentCompactionPhase = when (phase) {
            AgentEvent.ContextCompaction.PHASE_STARTED -> STARTED
            AgentEvent.ContextCompaction.PHASE_COMPLETED -> COMPLETED
            AgentEvent.ContextCompaction.PHASE_FAILED -> FAILED
            else -> UNKNOWN
        }
    }
}

/**
 * 上下文压缩状态。
 *
 * @param operationId 压缩操作标识
 * @param phase 压缩阶段
 * @param tokensBefore 压缩前 Token 数，未知时为 null
 * @param tokensAfter 压缩后 Token 数，未知时为 null
 * @param reasonCode 失败或诊断原因码
 * @param archiveId 压缩归档标识
 * @param usage 压缩请求的用量，未上报时为 null
 * @author Joker.X
 */
data class AgentRunCompaction(
    val operationId: String,
    val phase: AgentCompactionPhase,
    val tokensBefore: Int?,
    val tokensAfter: Int?,
    val reasonCode: String,
    val archiveId: String,
    val usage: AgentTokenUsage?,
)

/**
 * 运行失败状态。
 *
 * @param code 失败原因码
 * @param message 失败说明
 * @param retryable 是否可重试
 * @author Joker.X
 */
data class AgentRunError(
    val code: String,
    val message: String,
    val retryable: Boolean,
)
/**
 * 单个思考块的快照。
 *
 * @param index 块在轮次内的序号，同一轮次内唯一
 * @param text 当前思考正文
 * @param streaming 是否仍在输出
 * @param startedAtEpochMs 块开始时间；服务商未上报时由运行时在事件到达时记录
 * @param elapsedMs 块耗时；服务商未上报时由运行时按事件到达时间估算
 * @param timingSource 耗时来源，区分服务商上报与运行时计时
 * @author Joker.X
 */
data class AgentThinkingBlock(
    val index: Int,
    val text: String,
    val streaming: Boolean,
    val startedAtEpochMs: Long? = null,
    val elapsedMs: Long? = null,
    val timingSource: AgentThinkingTimingSource = AgentThinkingTimingSource.Runtime,
)

/**
 * 思考耗时来源。
 *
 * @author Joker.X
 */
enum class AgentThinkingTimingSource {

    /** 服务商上报的块耗时。 */
    Provider,

    /** 运行层按块开始/结束事件的到达时间换算。 */
    Runtime,
}
