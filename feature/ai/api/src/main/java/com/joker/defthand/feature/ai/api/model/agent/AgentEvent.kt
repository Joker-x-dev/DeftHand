package com.joker.defthand.feature.ai.api.model.agent

/**
 * Agent 运行事件流契约。
 *
 * 以密封类型表达单次 Agent 运行过程中 UI 需要消费的全部状态变化：思考增量与正文增量由
 * [AgentEvent.AssistantBlockDelta] 的 [AgentEvent.AssistantBlockKind] 区分，工具调用开始与结束
 * 对应 [AgentEvent.ToolStarted] 与 [AgentEvent.ToolFinished]，审批需求对应
 * [AgentEvent.ToolApprovalRequired]，上下文压缩对应 [AgentEvent.ContextCompaction]，轮次结束对应
 * [AgentEvent.RoundFinished]，错误对应 [AgentEvent.RunFailed]。
 *
 * 结构与 Eta 的 `AgentEvent` 对齐；Eta 中仅 Provider 内部消费的请求开始、响应头、搜索建议与托管
 * 工具事件不下沉到本契约，由 Provider 实现层自行处理。
 *
 * @author Joker.X
 */
sealed interface AgentEvent {

    /**
     * 助手输出块类型。
     *
     * 决定 [AssistantBlockStart]、[AssistantBlockDelta] 与 [AssistantBlockEnd] 描述的是正文、思考
     * 还是工具调用参数。
     *
     * @author Joker.X
     */
    enum class AssistantBlockKind {

        /** 正文文本块。 */
        TEXT,

        /** 思考文本块。 */
        THINKING,

        /** 工具调用参数块。 */
        TOOL_CALL,
    }

    /**
     * 运行开始。
     *
     * @param initialImages 首轮附带的图片数量
     * @param initialImageBytes 首轮附带的图片字节数
     * @param toolCount 本轮发布的工具数量
     * @param terminalTools 是否发布文件与终端类工具
     * @author Joker.X
     */
    data class RunStarted(
        val initialImages: Int,
        val initialImageBytes: Int,
        val toolCount: Int,
        val terminalTools: Boolean,
    ) : AgentEvent

    /**
     * 单个轮次开始。
     *
     * @param round 轮次序号
     * @param messageCount 本轮请求的消息数量
     * @author Joker.X
     */
    data class RoundStarted(
        val round: Int,
        val messageCount: Int,
    ) : AgentEvent

    /**
     * 模型请求重试已排队。
     *
     * @param round 轮次序号
     * @param attempt 当前重试次数
     * @param maxAttempts 最大重试次数
     * @param delayMs 重试等待时长
     * @param reasonCode 触发重试的原因码
     * @author Joker.X
     */
    data class ModelRetryScheduled(
        val round: Int,
        val attempt: Int,
        val maxAttempts: Int,
        val delayMs: Int,
        val reasonCode: String,
    ) : AgentEvent

    /**
     * 助手输出块开始。
     *
     * @param round 轮次序号
     * @param kind 输出块类型
     * @param index 输出块序号
     * @param blockId 服务商返回的块标识，无标识时为 null
     * @param name 工具调用块的工具名，非工具块时为 null
     * @param startedAtEpochMs 思考块开始时间；服务商未上报时由运行时在事件到达时记录
     * @author Joker.X
     */
    data class AssistantBlockStart(
        val round: Int,
        val kind: AssistantBlockKind,
        val index: Int,
        val blockId: String? = null,
        val name: String? = null,
        val startedAtEpochMs: Long? = null,
    ) : AgentEvent

    /**
     * 助手输出块增量。
     *
     * @param round 轮次序号
     * @param kind 输出块类型
     * @param index 输出块序号
     * @param deltaChars 本次增量字符数
     * @param delta 本次增量文本
     * @author Joker.X
     */
    data class AssistantBlockDelta(
        val round: Int,
        val kind: AssistantBlockKind,
        val index: Int,
        val deltaChars: Int,
        val delta: String,
    ) : AgentEvent

    /**
     * 助手输出块结束。
     *
     * @param round 轮次序号
     * @param kind 输出块类型
     * @param index 输出块序号
     * @param blockId 服务商返回的块标识，无标识时为 null
     * @param name 工具调用块的工具名，非工具块时为 null
     * @param contentChars 输出块最终字符数
     * @param replacementContent 需要整体替换输出内容的完整文本，无需替换时为 null
     * @param elapsedMs 思考块耗时；服务商未上报时由运行时按事件到达时间估算
     * @author Joker.X
     */
    data class AssistantBlockEnd(
        val round: Int,
        val kind: AssistantBlockKind,
        val index: Int,
        val blockId: String? = null,
        val name: String? = null,
        val contentChars: Int,
        val replacementContent: String? = null,
        val elapsedMs: Long? = null,
    ) : AgentEvent

    /**
     * 单轮助手响应接收完成。
     *
     * @param round 轮次序号
     * @param contentChars 正文最终字符数
     * @param reasoningContent 思考内容
     * @param toolNames 本轮发起的工具名列表
     * @author Joker.X
     */
    data class AssistantReceived(
        val round: Int,
        val contentChars: Int,
        val reasoningContent: String,
        val toolNames: List<String>,
    ) : AgentEvent

    /**
     * 工具调用开始。
     *
     * @param round 轮次序号
     * @param toolCallId 工具调用标识
     * @param name 工具名
     * @param argsPreview 参数预览文本
     * @param command 需要展示的命令，无命令时为 null
     * @author Joker.X
     */
    data class ToolStarted(
        val round: Int,
        val toolCallId: String,
        val name: String,
        val argsPreview: String,
        val command: String? = null,
    ) : AgentEvent

    /**
     * 工具调用结束。
     *
     * @param round 轮次序号
     * @param toolCallId 工具调用标识
     * @param name 工具名
     * @param resultSummary 结果摘要
     * @param imageCount 结果附带图片数量
     * @param imageBytes 结果附带图片字节数
     * @param success 是否执行成功，未知时为 null
     * @param sensitive 是否为敏感结果
     * @param command 需要展示的命令，无命令时为 null
     * @author Joker.X
     */
    data class ToolFinished(
        val round: Int,
        val toolCallId: String,
        val name: String,
        val resultSummary: String,
        val imageCount: Int,
        val imageBytes: Int,
        val success: Boolean? = null,
        val sensitive: Boolean = false,
        val command: String? = null,
        /** 工具执行耗时（毫秒），供运行汇总的「操作」占比使用。 */
        val elapsedMs: Long = 0L,
        /** 执行后保存的操作截图相对路径，未截图时为 null。 */
        val screenshotPath: String? = null,
        /** 工具原始结果文本，过程弹层据此展示结构化摘要与原始 JSON。 */
        val resultContent: String = "",
        /** 工具参数 JSON，过程弹层按结构化字段展示。 */
        val argumentsJson: String = "",
        /** 归一化屏幕操作步骤，供录制与规则转换使用。 */
        val executedStep: AgentExecutedStep? = null,
    ) : AgentEvent

    /**
     * 子智能体进度快照刷新。
     *
     * 父运行执行 subagent 工具期间按节流频率发布，进度只更新对应工具调用的子智能体快照，
     * 不进入父模型上下文；快照正文为受预算约束的合法 JSON。
     *
     * @param round 发起调用的父轮次
     * @param toolCallId 父工具调用标识
     * @param subagentId 子智能体标识
     * @param subagentType 展示模式标签
     * @param snapshotJson 子智能体活动快照 JSON
     */
    data class SubagentProgress(
        val round: Int,
        val toolCallId: String,
        val subagentId: String,
        val subagentType: String,
        val snapshotJson: String,
    ) : AgentEvent

    /**
     * 工具调用需要用户审批。
     *
     * @param round 轮次序号
     * @param toolCallId 工具调用标识
     * @param name 工具名
     * @param argsPreview 参数预览文本
     * @param requirement 触发审批的执行条件声明
     * @author Joker.X
     */
    data class ToolApprovalRequired(
        val round: Int,
        val toolCallId: String,
        val name: String,
        val argsPreview: String,
        val requirement: LocalToolRequirement,
    ) : AgentEvent

    /**
     * 收到 Token 用量。
     *
     * @param round 轮次序号
     * @param usage 用量数据
     * @author Joker.X
     */
    data class UsageReceived(
        val round: Int,
        val usage: AgentTokenUsage,
    ) : AgentEvent

    /**
     * 上下文压缩状态变化。
     *
     * @param operationId 压缩操作标识
     * @param phase 压缩阶段，取值见伴随常量
     * @param tokensBefore 压缩前 Token 数，未知时为 null
     * @param tokensAfter 压缩后 Token 数，未知时为 null
     * @param reasonCode 失败或诊断原因码
     * @param usage 压缩请求的用量
     * @param archiveId 压缩归档标识，用于按需恢复压缩前的上下文
     * @author Joker.X
     */
    data class ContextCompaction(
        val operationId: String,
        val phase: String,
        val tokensBefore: Int? = null,
        val tokensAfter: Int? = null,
        val reasonCode: String = "",
        val usage: AgentTokenUsage? = null,
        val archiveId: String = "",
    ) : AgentEvent {

        companion object {

            /** 压缩开始。 */
            const val PHASE_STARTED = "started"

            /** 压缩完成。 */
            const val PHASE_COMPLETED = "completed"

            /** 压缩失败。 */
            const val PHASE_FAILED = "failed"
        }
    }

    /**
     * 单个轮次结束。
     *
     * 轮次包含模型响应与该轮工具执行的完整过程，UI 据此结束本轮工作步骤的进行中状态。
     *
     * @param round 轮次序号
     * @param stopReason 模型响应的结束原因，未知时为 null
     * @author Joker.X
     */
    data class RoundFinished(
        val round: Int,
        val stopReason: String? = null,
    ) : AgentEvent

    /**
     * 运行结束。
     *
     * @param round 结束时的轮次序号
     * @param contentChars 最终正文字符数
     * @author Joker.X
     */
    data class RunFinished(
        val round: Int,
        val contentChars: Int,
    ) : AgentEvent

    /**
     * 运行失败。
     *
     * @param round 失败时的轮次序号
     * @param code 失败原因码
     * @param message 失败说明
     * @param retryable 是否可重试
     * @author Joker.X
     */
    data class RunFailed(
        val round: Int,
        val code: String,
        val message: String,
        val retryable: Boolean,
    ) : AgentEvent

    /**
     * 运行被取消。
     *
     * @param round 取消时的轮次序号
     * @author Joker.X
     */
    data class Cancelled(
        val round: Int,
    ) : AgentEvent
}
