package com.joker.defthand.feature.ai.impl.runtime.agent.context

import com.joker.defthand.feature.ai.api.model.agent.AgentContextSnapshot
import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import java.util.UUID
import java.util.concurrent.CancellationException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 会话消息及其 Provider 请求投影。
 *
 * [requestMessage] 保存 Provider 归一化消息的原始结构，运行期不透明字段（思考签名块、Responses 输出条目、
 * Gemini 原生步骤）因此可以在连续请求之间原样回传；持久快照只保存 [message]。
 *
 * @param message 会话消息
 * @param requestMessage Provider 请求消息
 * @author Joker.X
 */
private data class AgentContextEntry(
    val message: ConversationMessage,
    val requestMessage: JsonObject,
)

/**
 * 上下文会话。
 *
 * 维护当前运行的消息序列、用户轮次统计、Token 占用与已提交快照，是 Agent 循环读取请求消息和触发压缩的入口。
 * 系统消息与对话历史分开保存：系统消息固定为请求前缀，不参与压缩；对话历史按冻结的 [ConversationMessage]
 * 表达，可在压缩成功后整体替换。
 *
 * 会话以 [Singleton] 注入，同一时刻代表一个运行操作；[begin] 重新建立会话状态。并行运行（如子代理）通过
 * [newSession] 创建独立实例，不共享可变状态。
 *
 * 压缩触发依赖 [ModelConfig.knownContextWindow]：窗口未知时关闭自动压缩，不阻断对话；显式调用 [compact] 时
 * 可强制压缩，仍受完整工具交换边界与摘要成功约束。
 *
 * @param compactor 上下文压缩器
 * @param snapshotCodec 上下文快照编解码
 * @param tokenEstimator Token 估算器
 * @author Joker.X
 */
@Singleton
internal class AgentContextSession @Inject constructor(
    private val compactor: AgentContextCompactor,
    private val snapshotCodec: AgentContextSnapshotCodec,
    private val tokenEstimator: AgentContextTokenEstimator,
) {

    /** 当前运行操作标识。 */
    private var operationId: String = ""

    /** 固定系统消息前缀。 */
    private var systemEntries: List<AgentContextEntry> = emptyList()

    /** 当前对话历史。 */
    private var entries: List<AgentContextEntry> = emptyList()

    /** 已消费用户轮数。 */
    private var consumedUserTurns: Int = 0

    /** 已消费补充指令数量。 */
    private var consumedSupplementCount: Int = 0

    /** 已消费 transcript 消息数量，未知时为 null。 */
    private var transcriptSize: Int? = null

    /** 服务商上报的上下文 Token 数，未上报时为 null。 */
    private var observedContextTokens: Int? = null

    /** 最近一次提交的上下文快照。 */
    private var committedSnapshot: AgentContextSnapshot? = null

    /**
     * 建立一次运行的上下文状态。
     *
     * 提供快照时按快照恢复对话历史与统计；不提供时清空历史。系统消息固定为请求前缀。
     *
     * @param operationId 运行操作标识
     * @param systemMessages 系统消息前缀
     * @param snapshot 恢复用的上下文快照，不恢复时为 null
     * @throws IllegalArgumentException 运行操作标识为空、快照版本不受支持或快照缺少标识时
     * @author Joker.X
     */
    fun begin(
        operationId: String,
        systemMessages: List<ConversationMessage> = emptyList(),
        snapshot: AgentContextSnapshot? = null,
    ) {
        require(operationId.isNotBlank()) { "运行操作标识不能为空" }
        snapshot?.let(snapshotCodec::validate)
        this.operationId = operationId
        systemEntries = systemMessages.toEntries()
        entries = snapshot?.messages?.toEntries() ?: emptyList()
        consumedUserTurns = snapshot?.consumedUserTurns ?: currentUserTurns()
        consumedSupplementCount = snapshot?.consumedSupplementCount ?: 0
        transcriptSize = snapshot?.consumedTranscriptMessages
        observedContextTokens = null
        committedSnapshot = snapshot
    }

    /**
     * 读取当前对话历史。
     *
     * @return 对话消息列表，不含系统消息
     * @author Joker.X
     */
    fun messages(): List<ConversationMessage> = entries.map { entry -> entry.message }

    /**
     * 读取完整消息序列。
     *
     * @return 系统消息与对话历史按请求顺序排列的列表
     * @author Joker.X
     */
    fun allMessages(): List<ConversationMessage> =
        systemEntries.map { entry -> entry.message } + messages()

    /**
     * 读取 Provider 请求消息。
     *
     * 优先返回消息进入会话时保留的 Provider 原始结构，使协议不透明字段可以原样回传。
     *
     * @return Provider 请求消息数组
     * @author Joker.X
     */
    fun providerMessages(): JsonArray = buildJsonArray {
        (systemEntries + entries).forEach { entry -> add(entry.requestMessage) }
    }

    /**
     * 追加一条会话消息。
     *
     * 用户消息计入已消费用户轮数。
     *
     * @param message 会话消息
     * @throws IllegalStateException 会话尚未开始时
     * @author Joker.X
     */
    fun append(message: ConversationMessage) {
        check(operationId.isNotBlank()) { "上下文会话尚未开始" }
        entries = entries + AgentContextEntry(message, AgentConversationCodec.toProviderMessage(message))
        if (message.role == AgentMessageRoles.USER) consumedUserTurns++
    }

    /**
     * 追加一条补充指令。
     *
     * 补充指令同时计入已消费用户轮数与已消费补充指令数量。
     *
     * @param message 用户角色的补充指令消息
     * @throws IllegalArgumentException 消息角色不是用户时
     * @author Joker.X
     */
    fun appendSupplement(message: ConversationMessage) {
        require(message.role == AgentMessageRoles.USER) { "补充指令必须使用用户角色" }
        append(message)
        consumedSupplementCount++
    }

    /**
     * 追加一条 Provider 归一化消息。
     *
     * 助手消息常携带协议不透明字段，按原始结构保留后再投影，避免多轮工具调用丢失思考签名。
     *
     * @param requestMessage Provider 归一化消息
     * @throws IllegalStateException 会话尚未开始时
     * @author Joker.X
     */
    fun appendNormalizedMessage(requestMessage: JsonObject) {
        check(operationId.isNotBlank()) { "上下文会话尚未开始" }
        val message = AgentConversationCodec.fromProviderMessage(requestMessage)
        entries = entries + AgentContextEntry(message, requestMessage)
        if (message.role == AgentMessageRoles.USER) consumedUserTurns++
    }

    /**
     * 记录服务商上报的上下文 Token 数。
     *
     * @param tokens 服务商上报的 Token 数，未知时传 null
     * @author Joker.X
     */
    fun observeContextTokens(tokens: Int?) {
        observedContextTokens = tokens?.takeIf { it >= 0 }
    }

    /**
     * 记录已消费的 transcript 消息数量。
     *
     * @param count transcript 消息数量
     * @author Joker.X
     */
    fun observeTranscriptSize(count: Int) {
        transcriptSize = count.takeIf { it >= 0 }
    }

    /**
     * 计算当前上下文 Token 占用。
     *
     * 优先使用服务商上报值；未上报时按系统消息与对话历史估算。
     *
     * @return Token 占用
     * @author Joker.X
     */
    fun contextTokens(): Int = observedContextTokens
        ?: tokenEstimator.estimate(systemEntries.map { entry -> entry.message } + messages())

    /**
     * 判断是否具备自动压缩条件。
     *
     * 自动压缩关闭或上下文窗口未知时返回 false，对话继续执行，仅关闭依赖窗口的自动触发。
     *
     * @param config 模型配置
     * @return 具备自动压缩条件时为 true
     * @author Joker.X
     */
    fun autoCompactionEnabled(config: ModelConfig): Boolean =
        config.autoCompactionEnabled && config.knownContextWindow != null

    /**
     * 计算上下文窗口占用比例。
     *
     * 窗口未知时不提供比例，调用方据此关闭依赖窗口的自动策略。
     *
     * @param config 模型配置
     * @return 占用比例，窗口未知时为 null
     * @author Joker.X
     */
    fun contextUsageRatio(config: ModelConfig): Double? {
        val window = config.knownContextWindow ?: return null
        return contextTokens().toDouble() / window
    }

    /**
     * 判断是否达到自动压缩阈值。
     *
     * 窗口占用达到窗口的 [AUTO_COMPACTION_TRIGGER_RATIO] 时触发；窗口未知、自动压缩关闭或占用为 0 时
     * 不触发。
     *
     * @param config 模型配置
     * @return 需要自动压缩时为 true
     * @author Joker.X
     */
    fun needsCompaction(config: ModelConfig): Boolean {
        if (!autoCompactionEnabled(config)) return false
        val ratio = contextUsageRatio(config) ?: return false
        return contextTokens() > 0 && ratio >= AUTO_COMPACTION_TRIGGER_RATIO
    }

    /**
     * 执行一次上下文压缩。
     *
     * 未强制且未达到阈值时直接返回未压缩；强制压缩不受窗口与阈值限制，但摘要失败或没有安全折叠边界时
     * 仍保留原文，不向调用方抛出业务异常。压缩成功后才一次性替换历史并提交快照。
     *
     * @param config 模型配置
     * @param sessionId Provider 会话标识
     * @param runControl 运行控制入口
     * @param force 是否跳过阈值判断
     * @param onEvent 压缩事件回调
     * @param subagentsDigest 可续接子智能体索引，非空时附在摘要正文之后
     * @return 压缩结果
     * @throws CancellationException 运行已取消时
     * @author Joker.X
     */
    fun compact(
        config: ModelConfig,
        sessionId: String,
        runControl: AgentRunControl,
        force: Boolean = false,
        onEvent: (AgentEvent) -> Unit = {},
        subagentsDigest: String = "",
    ): AgentContextCompactionResult {
        if (!force && !needsCompaction(config)) {
            return AgentContextCompactionResult.Unchanged(REASON_BELOW_THRESHOLD)
        }
        val tokensBefore = contextTokens()
        val compactionOperationId = UUID.randomUUID().toString()
        onEvent(
            AgentEvent.ContextCompaction(
                operationId = compactionOperationId,
                phase = AgentEvent.ContextCompaction.PHASE_STARTED,
                tokensBefore = tokensBefore,
            ),
        )
        val result = try {
            compactor.compact(
                config = config,
                operationId = operationId,
                conversation = messages(),
                sessionId = sessionId,
                runControl = runControl,
                allowAggressive = force,
                subagentsDigest = subagentsDigest,
            )
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            AgentContextCompactionResult.Failed(REASON_COMPACTION_FAILED)
        }
        when (result) {
            is AgentContextCompactionResult.Compacted -> {
                commit(result.plan)
                observedContextTokens = null
                checkpoint()
                onEvent(
                    AgentEvent.ContextCompaction(
                        operationId = compactionOperationId,
                        phase = AgentEvent.ContextCompaction.PHASE_COMPLETED,
                        tokensBefore = tokensBefore,
                        tokensAfter = contextTokens(),
                        usage = result.plan.outcome.usage,
                        archiveId = result.plan.outcome.archiveId,
                    ),
                )
            }
            is AgentContextCompactionResult.Failed -> onEvent(
                AgentEvent.ContextCompaction(
                    operationId = compactionOperationId,
                    phase = AgentEvent.ContextCompaction.PHASE_FAILED,
                    tokensBefore = tokensBefore,
                    reasonCode = result.reasonCode,
                ),
            )
            is AgentContextCompactionResult.Unchanged -> if (force) {
                onEvent(
                    AgentEvent.ContextCompaction(
                        operationId = compactionOperationId,
                        phase = AgentEvent.ContextCompaction.PHASE_FAILED,
                        tokensBefore = tokensBefore,
                        reasonCode = result.reasonCode,
                    ),
                )
            }
        }
        return result
    }

    /**
     * 读取最近一次提交的上下文快照。
     *
     * @return 上下文快照，尚未提交时为 null
     * @author Joker.X
     */
    fun snapshot(): AgentContextSnapshot? = committedSnapshot

    /**
     * 提交当前上下文快照。
     *
     * 快照只保存对话历史与计数，不保存系统消息与 Provider 不透明字段。
     *
     * @return 已提交的上下文快照
     * @throws IllegalArgumentException 快照版本不受支持或缺少运行操作标识时
     * @author Joker.X
     */
    fun checkpoint(): AgentContextSnapshot {
        require(operationId.isNotBlank()) { "上下文会话尚未开始" }
        val conversation = messages()
        val snapshot = AgentContextSnapshot(
            operationId = operationId,
            messages = conversation,
            coveredUserTurns = conversation.sumOf { message -> message.compactedUserTurns },
            consumedUserTurns = consumedUserTurns,
            consumedSupplementCount = consumedSupplementCount,
            consumedTranscriptMessages = transcriptSize,
        )
        snapshotCodec.encode(snapshot)
        committedSnapshot = snapshot
        return snapshot
    }

    /**
     * 创建独立会话实例。
     *
     * 并行运行使用独立实例隔离消息与计数，避免共享单例的可变状态。
     *
     * @return 独立上下文会话
     * @author Joker.X
     */
    fun newSession(): AgentContextSession =
        AgentContextSession(compactor, snapshotCodec, tokenEstimator)

    /**
     * 提交压缩计划。
     *
     * @param plan 压缩提交计划
     * @author Joker.X
     */
    private fun commit(plan: AgentContextCompactionPlan) {
        val summaryEntry = AgentContextEntry(
            message = plan.summaryMessage,
            requestMessage = AgentConversationCodec.toProviderMessage(plan.summaryMessage),
        )
        val protectedEntry = plan.protectedUserIndex?.let { index -> entries.getOrNull(index) }
        val tailEntries = entries.drop(plan.foldedMessageCount.coerceIn(0, entries.size))
        entries = buildList {
            add(summaryEntry)
            protectedEntry?.let { entry -> add(entry) }
            addAll(tailEntries)
        }
    }

    /**
     * 统计当前对话中的用户轮数。
     *
     * @return 用户消息数量
     * @author Joker.X
     */
    private fun currentUserTurns(): Int =
        entries.count { entry -> entry.message.role == AgentMessageRoles.USER }

    /**
     * 把会话消息转换为请求条目。
     *
     * @param messages 会话消息列表
     * @return 请求条目列表
     * @author Joker.X
     */
    private fun List<ConversationMessage>.toEntries(): List<AgentContextEntry> = map { message ->
        AgentContextEntry(message, AgentConversationCodec.toProviderMessage(message))
    }

    companion object {

        /** 自动压缩触发比例。 */
        const val AUTO_COMPACTION_TRIGGER_RATIO = 0.85

        /** 未达到自动压缩阈值原因码。 */
        const val REASON_BELOW_THRESHOLD = "CONTEXT_BELOW_THRESHOLD"

        /** 压缩执行异常原因码。 */
        const val REASON_COMPACTION_FAILED = "CONTEXT_COMPACTION_FAILED"
    }
}
