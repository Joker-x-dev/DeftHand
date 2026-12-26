package com.joker.defthand.feature.ai.impl.model

import androidx.compose.runtime.Immutable
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunSnapshot
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenToolCatalog
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 对话列表的消息模型。
 *
 * 由 [AgentRunSnapshot] 派生，只保留气泡渲染所需的业务数据：用户消息、助手正文、思考块、
 * 工具活动与工具汇总。列表项键在同一轮运行的流式更新中保持不变，列表可据此稳定复用。
 *
 * @author Joker.X
 */
@Immutable
internal sealed interface AiChatEntry {

    /** 列表项稳定键。 */
    val key: String

    /** 历史回填的消息不参与实时入场动画。 */
    val fromHistory: Boolean

    /**
     * 用户消息。
     *
     * @param key 列表项稳定键
     * @param text 用户输入正文
     * @author Joker.X
     */
    @Immutable
    data class User(
        override val key: String,
        val text: String,
        /** 用户消息在当前会话中的轮次序号，从 0 开始；重发、删除与分支按它定位整轮。 */
        val turnIndex: Int = 0,
        /** 随消息发送的图片 data URL，顺序与输入栏附件顺序一致。 */
        val images: List<String> = emptyList(),
        override val fromHistory: Boolean = false,
    ) : AiChatEntry

    /**
     * 助手回复气泡。
     *
     * 一个用户请求对应一个气泡：正文区展示本轮全部助手文本，状态区汇总思考与工具进度，
     * 完整思考与工具步骤由详情弹层展示。
     *
     * @param key 列表项稳定键
     * @param body 正文区数据
     * @param thinking 思考块，无思考内容时为 null
     * @param tools 工具活动，按发生顺序排列
     * @param toolSummary 工具汇总，无工具时为 null
     * @param status 状态区数据
     * @param stats 本轮运行统计，无用量数据时为 null
     * @param error 运行失败说明，非失败态为 null
     * @author Joker.X
     */
    @Immutable
    data class Assistant(
        override val key: String,
        val body: AiAssistantBody,
        val thinking: AiThinkingBlock?,
        /** 按次拆分的思考明细，与 [thinking] 的段数一致；历史旧数据可能只有汇总而没有明细。 */
        val thinkingEntries: List<AiThinkingEntry> = emptyList(),
        val tools: List<AiToolActivity>,
        val toolSummary: AiToolSummary?,
        val status: AiAssistantStatus,
        val stats: AiRunStats? = null,
        val error: String? = null,
        /** 助手回复对应的用户轮次序号，从 0 开始；触发操作时据此定位整轮。 */
        val turnIndex: Int = 0,
        override val fromHistory: Boolean = false,
    ) : AiChatEntry {

        /** 生图工具活动，直接在对话正文中渲染为图片卡片。 */
        val generatedImageTools: List<AiToolActivity>
            get() = tools.filter { tool -> tool.toolName == ImageGenToolCatalog.TOOL_NAME }

        /** 进入过程时间线的非生图工具活动。 */
        val traceTools: List<AiToolActivity>
            get() = tools.filterNot { tool -> tool.toolName == ImageGenToolCatalog.TOOL_NAME }

        /** 是否存在可展开的工具详情；思考过程直接内嵌在气泡里，不再进入弹层。 */
        val hasDetails: Boolean
            get() = tools.isNotEmpty()

        /** 工具进度行是否可见：只有生图卡片时不绘制过程状态行。 */
        val hasStatus: Boolean
            get() = traceTools.isNotEmpty()

        /** 是否存在思考或执行记录；本次运行的轮次即使暂无内容也展示思考状态行。 */
        val hasTrace: Boolean
            get() = thinkingEntries.isNotEmpty() || hasStatus || status.traceExpected

        /** 气泡是否存在可见内容。 */
        val hasVisibleContent: Boolean
            get() = body.text.isNotBlank() || hasTrace || error != null || generatedImageTools.isNotEmpty()
    }
}

/**
 * 助手正文区数据。
 *
 * @param text 正文文本
 * @param streaming 是否仍在流式输出
 * @param failed 本轮是否失败
 * @author Joker.X
 */
@Immutable
internal data class AiAssistantBody(
    val text: String,
    val streaming: Boolean,
    val failed: Boolean,
) {

    /** 正文是否有可渲染文本。 */
    val isVisible: Boolean
        get() = text.isNotBlank()
}

/**
 * 思考块数据。
 *
 * @param key 思考块稳定键
 * @param text 思考全文
 * @param streaming 是否仍在输出
 * @author Joker.X
 */
@Immutable
internal data class AiThinkingBlock(
    val key: String,
    val streaming: Boolean,
    /** 本轮思考片段的段数，大于 1 时摘要显示「思考 N 次」。 */
    val count: Int = 1,
)

/**
 * 单次思考条目。
 *
 * 由引擎按思考块拆分；标题行展示耗时，正文单独展开。历史消息的耗时来自消息表记录，
 * 运行中的耗时由运行层按事件到达时间计时。
 *
 * @param key 条目稳定标识
 * @param index 条目在本轮内的序号
 * @param text 思考正文
 * @param streaming 是否仍在输出
 * @param elapsedMs 本次思考耗时，未上报或未结束时为 null
 * @param timingSource 耗时来源，界面据此标注是否为运行时估算
 * @param order 本轮过程中的发生顺序，思考与工具混排时据此排序
 * @author Joker.X
 */
@Immutable
internal data class AiThinkingEntry(
    val key: String,
    val index: Int,
    val text: String,
    val streaming: Boolean,
    val elapsedMs: Long? = null,
    val timingSource: AiThinkingTimingSource = AiThinkingTimingSource.Runtime,
    val order: Int = 0,
)

/**
 * 思考耗时来源。
 *
 * @author Joker.X
 */
internal enum class AiThinkingTimingSource {

    /** 服务商上报的块耗时。 */
    Provider,

    /** 运行层按块开始/结束事件的到达时间换算。 */
    Runtime,
}

/**
 * 工具活动状态。
 *
 * @author Joker.X
 */
internal enum class AiToolState {

    /** 正在执行。 */
    RUNNING,

    /** 等待用户审批。 */
    WAITING_APPROVAL,

    /** 执行成功。 */
    SUCCEEDED,

    /** 执行失败。 */
    FAILED,

    /** 执行结果未上报。 */
    UNKNOWN,
}

/**
 * 单条工具活动。
 *
 * @param key 工具活动稳定键
 * @param toolName 工具名
 * @param summary 结果摘要
 * @param state 执行状态
 * @param command 可展示命令，无命令时为 null
 * @param argsPreview 参数预览，仅用于详情展示
 * @param sensitive 是否为敏感工具
 * @param imageCount 结果附带图片数量
 * @param order 本轮过程中的发生顺序，思考与工具混排时据此排序
 * @author Joker.X
 */
@Immutable
internal data class AiToolActivity(
    val key: String,
    val toolName: String,
    val summary: String,
    val state: AiToolState,
    val command: String? = null,
    val argsPreview: String = "",
    val sensitive: Boolean = false,
    val imageCount: Int = 0,
    /** 步骤截图相对路径，未截图时为 null。 */
    val imagePath: String? = null,
    /** 工具原始结果文本，供过程弹层结构化展示与原始 JSON 折叠。 */
    val rawResult: String = "",
    /** 工具执行耗时（毫秒），过程弹层按步骤展示。 */
    val elapsedMs: Long = 0L,
    /** 本轮过程中的发生顺序，思考与工具混排时据此排序。 */
    val order: Int = 0,
) {

    /** 成功状态，未结束时为 null。 */
    val success: Boolean?
        get() = when (state) {
            AiToolState.SUCCEEDED -> true
            AiToolState.FAILED -> false
            else -> null
        }

    /** 是否仍处于未结束状态。 */
    val isRunning: Boolean
        get() = state == AiToolState.RUNNING || state == AiToolState.WAITING_APPROVAL
}

/**
 * 工具汇总数据。
 *
 * @param key 汇总稳定键
 * @param total 工具调用总数
 * @param succeeded 成功数量
 * @param failed 失败数量
 * @param running 执行中数量
 * @param waitingApproval 等待审批数量
 * @param inputTokens 输入 Token 合计
 * @param outputTokens 输出 Token 合计
 * @param cachedTokens 缓存命中 Token 合计
 * @param modelMs 模型耗时合计
 * @param toolMs 工具耗时合计
 * @author Joker.X
 */
@Immutable
internal data class AiToolSummary(
    val key: String,
    val total: Int,
    val succeeded: Int,
    val failed: Int,
    val running: Int,
    val waitingApproval: Int,
    val inputTokens: Int = 0,
    val outputTokens: Int = 0,
    val reasoningTokens: Int = 0,
    val cachedTokens: Int = 0,
    val modelMs: Long = 0L,
    val toolMs: Long = 0L,
) {

    /** 已完成的工具数量。 */
    val completed: Int
        get() = succeeded + failed
}

/**
 * 助手回复阶段。
 *
 * @author Joker.X
 */
internal enum class AiAssistantPhase {

    /** 思考中。 */
    THINKING,

    /** 执行中。 */
    WORKING,

    /** 等待用户审批。 */
    AWAITING_APPROVAL,

    /** 已暂停。 */
    PAUSED,

    /** 已完成。 */
    COMPLETED,

    /** 运行失败。 */
    FAILED,

    /** 运行已取消。 */
    CANCELLED,
}

/**
 * 助手状态区数据。
 *
 * @param phase 当前回复阶段
 * @param toolCount 工具调用总数
 * @param completedToolCount 已完成的工具数量
 * @param runningToolCount 仍在执行或等待审批的工具数量
 * @param traceExpected 本轮是否必须展示思考状态行：本次运行产生的轮次即使思考正文尚未到达也要有状态行
 * @author Joker.X
 */
@Immutable
internal data class AiAssistantStatus(
    val phase: AiAssistantPhase,
    val toolCount: Int = 0,
    val completedToolCount: Int = 0,
    val runningToolCount: Int = 0,
    val traceExpected: Boolean = false,
)