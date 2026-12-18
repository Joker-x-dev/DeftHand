package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.feature.ai.api.database.entity.SubagentSessionEntity
import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.api.model.subagent.SubagentActivitySnapshot
import com.joker.defthand.feature.ai.api.model.subagent.SubagentStepSnapshot
import com.joker.defthand.feature.ai.api.model.subagent.SubagentUsageSnapshot
import com.joker.defthand.feature.ai.api.repository.SubagentSessionRepository
import com.joker.defthand.feature.ai.impl.runtime.agent.context.AgentConversationCodec
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 子智能体续接上下文与活跃运行登记中心。
 *
 * 活跃实例仅登记在内存中，支持按实例单独停止且不扩散到父运行或同轮并发的其他子智能体；
 * 结算后把完整转写、未折叠步骤与用量写入会话存储并保留有界内存副本，续接优先从存储冷恢复。
 *
 * @param repository 子智能体会话仓库
 */
@Singleton
internal class SubagentSessionStore @Inject constructor(
    private val repository: SubagentSessionRepository,
) {

    /** 会话记录。 */
    data class SessionRecord(
        val subagentId: String,
        val sessionScopeKey: String,
        val conversationId: String?,
        val readonly: Boolean,
        val forked: Boolean,
        val modelId: String = "",
        val modelDisplayName: String = "",
        val history: List<ConversationMessage> = emptyList(),
        val hasSensitiveReads: Boolean = false,
        val createdAt: Long = 0L,
    )

    /**
     * 活跃运行句柄。
     *
     * @param parentRunId 父运行标识
     * @param parentToolCallId 父工具调用标识
     * @param sessionScopeKey 会话作用域键
     * @param subagentId 子智能体标识
     * @param controller 子运行控制
     * @param userCancelled 是否由用户单独停止
     */
    class ActiveHandle(
        val parentRunId: String,
        val parentToolCallId: String,
        val sessionScopeKey: String,
        val subagentId: String,
        val controller: SubagentRunControl,
        val userCancelled: AtomicBoolean = AtomicBoolean(false),
    )

    /** 新建子智能体的结果。 */
    sealed interface CreateOutcome {
        /** 创建成功。 */
        data class Created(val record: SessionRecord, val handle: ActiveHandle) : CreateOutcome
        /** 显式名称非法。 */
        data class InvalidName(val requestedName: String) : CreateOutcome
        /** 显式名称已存在。 */
        data class DuplicateName(val requestedName: String, val currentlyRunning: Boolean) : CreateOutcome
    }

    /** 续接获取结果。 */
    sealed interface AcquireResumeOutcome {
        /** 已恢复上下文并占用活跃句柄。 */
        data class Ready(val record: SessionRecord, val handle: ActiveHandle) : AcquireResumeOutcome
        /** 目标不存在。 */
        data object NotFound : AcquireResumeOutcome
        /** 目标正在运行，禁止并发重入。 */
        data object AlreadyRunning : AcquireResumeOutcome
    }

    /** 单个作用域的子智能体统计状态。 */
    private class ScopeState {
        val sequence = AtomicInteger(0)
        var hydrated = false
        val knownIds = linkedSetOf<String>()
        val records = object : LinkedHashMap<String, SessionRecord>(8, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SessionRecord>?): Boolean =
                size > MAX_MEMORY_AGENTS_PER_SCOPE
        }
    }

    /** 状态互斥锁。 */
    private val mutex = Mutex()

    /** 活跃运行句柄，键为作用域与实例标识。 */
    private val activeHandles = ConcurrentHashMap<String, ActiveHandle>()

    /** 各作用域的记录与序号状态。 */
    private val scopes = object : LinkedHashMap<String, ScopeState>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ScopeState>?): Boolean =
            size > MAX_MEMORY_SCOPES
    }

    /** 时间源，便于测试注入固定时间。 */
    internal var clock: () -> Long = System::currentTimeMillis

    /**
     * 判断显式名称是否合法。
     *
     * 名称限定为以小写字母开头的 1 至 32 位小写字母、数字或连字符，并禁用主智能体保留名。
     *
     * @param name 名称
     * @return 合法时为 true
     */
    fun isValidSubagentName(name: String): Boolean =
        name != RESERVED_ROOT_NAME && SUBAGENT_NAME_REGEX.matches(name)

    /**
     * 新建子智能体会话。
     *
     * @param sessionScopeKey 会话作用域键
     * @param conversationId 对话标识
     * @param parentRunId 父运行标识
     * @param parentToolCallId 父工具调用标识
     * @param requestedName 显式名称，空表示自动分配 agent-N
     * @param description 任务标题
     * @param prompt 任务指令
     * @param readonly 是否只读
     * @param forked 是否继承父历史
     * @param initialHistory 初始历史，仅继承上下文模式非空
     * @param controller 子运行控制
     * @return 创建结果
     */
    suspend fun createNew(
        sessionScopeKey: String,
        conversationId: String?,
        parentRunId: String,
        parentToolCallId: String,
        requestedName: String? = null,
        description: String,
        prompt: String,
        readonly: Boolean,
        forked: Boolean,
        initialHistory: List<ConversationMessage>,
        controller: SubagentRunControl,
    ): CreateOutcome {
        val trimmedName = requestedName?.trim().orEmpty()
        if (trimmedName.isNotEmpty() && !isValidSubagentName(trimmedName)) {
            return CreateOutcome.InvalidName(trimmedName)
        }
        val persistedIds = runCatching { repository.listSubagentIds(sessionScopeKey) }.getOrDefault(emptyList())
        val now = clock()
        val pair = mutex.withLock {
            val scope = scopeState(sessionScopeKey)
            if (!scope.hydrated) {
                scope.knownIds.addAll(persistedIds)
                scope.sequence.set(
                    persistedIds.maxOfOrNull { id ->
                        SUBAGENT_SEQ_REGEX.find(id)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                    } ?: 0,
                )
                scope.hydrated = true
            }
            val subagentId = if (trimmedName.isNotEmpty()) {
                val runningNow = activeHandles.containsKey(composeKey(sessionScopeKey, trimmedName))
                if (runningNow || trimmedName in scope.knownIds || scope.records.containsKey(trimmedName)) {
                    return@withLock null to CreateOutcome.DuplicateName(trimmedName, runningNow)
                }
                val explicitOrdinal = SUBAGENT_SEQ_REGEX.find(trimmedName)?.groupValues?.getOrNull(1)?.toIntOrNull()
                if (explicitOrdinal != null && explicitOrdinal > scope.sequence.get()) {
                    scope.sequence.set(explicitOrdinal)
                }
                trimmedName
            } else {
                var candidate: String
                do {
                    candidate = "agent-" + scope.sequence.incrementAndGet()
                } while (
                    candidate in scope.knownIds || scope.records.containsKey(candidate) ||
                        activeHandles.containsKey(composeKey(sessionScopeKey, candidate))
                )
                candidate
            }
            scope.knownIds += subagentId
            val record = SessionRecord(
                subagentId = subagentId,
                sessionScopeKey = sessionScopeKey,
                conversationId = conversationId,
                readonly = readonly,
                forked = forked,
                history = boundHistoryWithNotice(initialHistory),
                createdAt = now,
            )
            val handle = ActiveHandle(
                parentRunId = parentRunId,
                parentToolCallId = parentToolCallId,
                sessionScopeKey = sessionScopeKey,
                subagentId = subagentId,
                controller = controller,
            )
            activeHandles[composeKey(sessionScopeKey, subagentId)] = handle
            scope.records[subagentId] = record
            record to null
        }
        val duplicate = pair.second
        if (duplicate != null) return duplicate
        val record = pair.first!!
        val handle = activeHandles[composeKey(sessionScopeKey, record.subagentId)]
            ?: ActiveHandle(parentRunId, parentToolCallId, sessionScopeKey, record.subagentId, controller)
        persist(
            SubagentSessionEntity(
                sessionScopeKey = sessionScopeKey,
                subagentId = record.subagentId,
                conversationId = conversationId,
                parentToolCallId = parentToolCallId,
                description = description,
                prompt = prompt,
                readonlyMode = readonly,
                forkedContext = forked,
                status = SubagentActivitySnapshot.STATUS_RUNNING,
                transcriptJson = AgentConversationCodec.encode(record.history),
                createdAt = now,
                updatedAt = now,
            ),
        )
        return CreateOutcome.Created(record, handle)
    }

    /**
     * 获取已有子智能体用于续接。
     *
     * @param sessionScopeKey 会话作用域键
     * @param subagentId 子智能体标识
     * @param parentRunId 父运行标识
     * @param parentToolCallId 父工具调用标识
     * @param controller 子运行控制
     * @return 获取结果
     */
    suspend fun acquireForResume(
        sessionScopeKey: String,
        subagentId: String,
        parentRunId: String,
        parentToolCallId: String,
        controller: SubagentRunControl,
    ): AcquireResumeOutcome {
        val key = composeKey(sessionScopeKey, subagentId)
        mutex.withLock {
            if (activeHandles.containsKey(key)) return AcquireResumeOutcome.AlreadyRunning
        }
        val entity = runCatching { repository.findSession(sessionScopeKey, subagentId) }
            .onFailure { error -> AppLogger.d("子智能体会话读取失败", error.javaClass.simpleName) }
            .getOrNull()
        return mutex.withLock {
            if (activeHandles.containsKey(key)) return@withLock AcquireResumeOutcome.AlreadyRunning
            val scope = scopeState(sessionScopeKey)
            val record = if (entity != null) {
                SessionRecord(
                    subagentId = entity.subagentId,
                    sessionScopeKey = entity.sessionScopeKey,
                    conversationId = entity.conversationId,
                    readonly = entity.readonlyMode,
                    forked = entity.forkedContext,
                    modelId = entity.modelId,
                    modelDisplayName = entity.modelDisplayName,
                    history = boundHistoryWithNotice(AgentConversationCodec.decode(entity.transcriptJson)),
                    hasSensitiveReads = entity.hasSensitiveReads,
                    createdAt = entity.createdAt,
                )
            } else {
                scope.records[subagentId]
            } ?: return@withLock AcquireResumeOutcome.NotFound
            val handle = ActiveHandle(
                parentRunId = parentRunId,
                parentToolCallId = parentToolCallId,
                sessionScopeKey = sessionScopeKey,
                subagentId = subagentId,
                controller = controller,
            )
            activeHandles[key] = handle
            scope.knownIds += subagentId
            scope.records[subagentId] = record
            AcquireResumeOutcome.Ready(record, handle)
        }
    }

    /**
     * 结算子智能体并持久化完整上下文。
     *
     * @param record 运行开始时的会话记录
     * @param parentToolCallId 最近一次父工具调用标识
     * @param description 任务标题
     * @param prompt 任务指令
     * @param modelId 模型标识
     * @param modelDisplayName 模型展示名
     * @param status 终态状态
     * @param stopReason 结束原因
     * @param updatedHistory 更新后的完整历史
     * @param fullSteps 未折叠步骤
     * @param outputText 最终输出或部分输出
     * @param errorText 错误说明
     * @param usage 累计用量
     * @param totalToolSteps 累计工具调用次数
     * @param hasSensitiveReads 是否包含敏感读取结果
     */
    suspend fun settle(
        record: SessionRecord,
        parentToolCallId: String,
        description: String,
        prompt: String,
        modelId: String,
        modelDisplayName: String,
        status: String,
        stopReason: String,
        updatedHistory: List<ConversationMessage>,
        fullSteps: List<SubagentStepSnapshot>,
        outputText: String,
        errorText: String?,
        usage: SubagentUsageSnapshot?,
        totalToolSteps: Int,
        hasSensitiveReads: Boolean,
    ) {
        val boundedHistory = boundHistoryWithNotice(updatedHistory)
        val mergedSensitive = record.hasSensitiveReads || hasSensitiveReads
        val now = clock()
        mutex.withLock {
            activeHandles.remove(composeKey(record.sessionScopeKey, record.subagentId))
            val scope = scopeState(record.sessionScopeKey)
            scope.records[record.subagentId] = record.copy(
                readonly = record.readonly,
                modelId = modelId,
                modelDisplayName = modelDisplayName,
                history = boundedHistory,
                hasSensitiveReads = mergedSensitive,
            )
        }
        val snapshotShell = SubagentActivitySnapshot(
            subagentId = record.subagentId,
            steps = fullSteps,
            usage = usage,
        )
        persist(
            SubagentSessionEntity(
                sessionScopeKey = record.sessionScopeKey,
                subagentId = record.subagentId,
                conversationId = record.conversationId,
                parentToolCallId = parentToolCallId,
                description = description,
                prompt = prompt,
                readonlyMode = record.readonly,
                forkedContext = record.forked,
                modelId = modelId,
                modelDisplayName = modelDisplayName,
                status = status,
                stopReason = stopReason,
                transcriptJson = AgentConversationCodec.encode(boundedHistory),
                stepsJson = snapshotShell.encodeSteps(),
                outputText = outputText,
                errorText = errorText,
                usageJson = snapshotShell.encodeUsage(),
                totalToolSteps = totalToolSteps,
                hasSensitiveReads = mergedSensitive,
                createdAt = record.createdAt,
                updatedAt = now,
            ),
        )
    }

    /**
     * 释放活跃句柄。
     *
     * @param sessionScopeKey 会话作用域键
     * @param subagentId 子智能体标识
     */
    suspend fun releaseActive(sessionScopeKey: String, subagentId: String) {
        mutex.withLock { activeHandles.remove(composeKey(sessionScopeKey, subagentId)) }
    }

    /**
     * 撤回刚创建但尚未运行即失败的占位记录。
     *
     * 移除活跃句柄、内存记录与已知名称，并删除持久化占位行，使同名任务可重新派发。
     *
     * @param sessionScopeKey 会话作用域键
     * @param subagentId 子智能体标识
     */
    suspend fun discardCreated(sessionScopeKey: String, subagentId: String) {
        mutex.withLock {
            activeHandles.remove(composeKey(sessionScopeKey, subagentId))
            scopes[sessionScopeKey]?.let { scope ->
                scope.records.remove(subagentId)
                scope.knownIds.remove(subagentId)
            }
        }
        runCatching { repository.delete(sessionScopeKey, subagentId) }
            .onFailure { error -> AppLogger.d("子智能体占位记录清理失败", error.javaClass.simpleName) }
    }

    /**
     * 用户从详情面板单独停止一个运行中的子智能体。
     *
     * 只取消目标实例并标记为用户停止，不扩散到父运行或同轮并发的其他子智能体。
     *
     * @param parentRunId 父运行标识，空表示不限
     * @param toolCallId 父工具调用标识，空表示按实例匹配
     * @param subagentId 子智能体标识
     * @return 命中并触发取消时为 true
     */
    fun cancelSubagentByUser(parentRunId: String, toolCallId: String, subagentId: String): Boolean {
        // 非空的父运行、父调用与实例标识必须全部匹配，避免误停同轮其他子智能体。
        val target = activeHandles.values.firstOrNull { handle ->
            (parentRunId.isBlank() || handle.parentRunId == parentRunId) &&
                (toolCallId.isBlank() || handle.parentToolCallId == toolCallId) &&
                (subagentId.isBlank() || handle.subagentId == subagentId)
        } ?: return false
        target.userCancelled.set(true)
        target.controller.cancel()
        return true
    }

    /**
     * 清空指定会话作用域的子智能体记录并停止其活跃运行。
     *
     * @param sessionScopeKey 会话作用域键
     */
    suspend fun clearConversation(sessionScopeKey: String) {
        if (sessionScopeKey.isBlank()) return
        val handlesToStop = mutex.withLock {
            scopes.remove(sessionScopeKey)
            val matched = activeHandles.values.filter { it.sessionScopeKey == sessionScopeKey }
            matched.forEach { activeHandles.remove(composeKey(it.sessionScopeKey, it.subagentId)) }
            matched
        }
        handlesToStop.forEach { handle -> runCatching { handle.controller.cancel() } }
        runCatching { repository.deleteByScope(sessionScopeKey) }
            .onFailure { error -> AppLogger.d("子智能体会话清理失败", error.javaClass.simpleName) }
    }

    /**
     * 构造主会话上下文压缩用的可续接子智能体索引。
     *
     * @param sessionScopeKey 会话作用域键
     * @return 索引文本，无可续接实例时为空
     */
    suspend fun formatCompactionDigest(sessionScopeKey: String): String {
        if (sessionScopeKey.isBlank()) return ""
        val rows = runCatching { repository.listDigests(sessionScopeKey, COMPACTION_DIGEST_LIMIT) }
            .getOrDefault(emptyList())
        if (rows.isEmpty()) return ""
        return buildString {
            appendLine("<subagents>")
            rows.forEach { row ->
                val mode = SubagentActivitySnapshot.modeLabel(row.readonlyMode, row.forkedContext)
                val statusText = row.status.ifBlank { SubagentActivitySnapshot.STATUS_COMPLETED }
                val title = row.description.replace(Regex("\\s+"), " ").trim().take(100)
                append("- ").append(row.subagentId)
                    .append(" (").append(mode).append(", ").append(statusText)
                    .append(", tools=").append(row.totalToolSteps).append(")")
                if (title.isNotEmpty()) append(": ").append(title)
                appendLine()
            }
            append("</subagents>")
        }
    }

    /**
     * 读取指定子智能体的完整步骤与汇报，用于详情面板回看。
     *
     * @param sessionScopeKey 会话作用域键
     * @param subagentId 子智能体标识
     * @param parentToolCallId 期望匹配的父工具调用标识，空表示不限
     * @return 完整快照，记录不存在或属于其他调用时为 null
     */
    suspend fun loadFullSnapshot(
        sessionScopeKey: String,
        subagentId: String,
        parentToolCallId: String = "",
    ): SubagentActivitySnapshot? {
        if (sessionScopeKey.isBlank() || subagentId.isBlank()) return null
        val row = runCatching { repository.findSession(sessionScopeKey, subagentId) }.getOrNull() ?: return null
        if (parentToolCallId.isNotBlank() && row.parentToolCallId.isNotBlank() && row.parentToolCallId != parentToolCallId) {
            return null
        }
        val steps = SubagentActivitySnapshot.decodeSteps(row.stepsJson)
        return SubagentActivitySnapshot(
            subagentId = row.subagentId,
            subagentType = SubagentActivitySnapshot.modeLabel(row.readonlyMode, row.forkedContext),
            description = row.description,
            prompt = row.prompt,
            model = row.modelDisplayName.ifBlank { row.modelId },
            readonly = row.readonlyMode,
            forked = row.forkedContext,
            status = row.status,
            stopReason = row.stopReason,
            steps = steps,
            output = row.outputText,
            error = row.errorText,
            usage = SubagentActivitySnapshot.decodeUsage(row.usageJson),
            totalToolSteps = maxOf(row.totalToolSteps, steps.count { it.kind == "tool" }),
            omittedSteps = 0,
            parentToolCallId = row.parentToolCallId,
            sessionScopeKey = row.sessionScopeKey,
        )
    }

    /**
     * 读取内存中的会话记录，供测试断言。
     *
     * @param sessionScopeKey 会话作用域键
     * @param subagentId 子智能体标识
     * @return 会话记录，不存在时为 null
     */
    suspend fun inMemoryRecord(sessionScopeKey: String, subagentId: String): SessionRecord? =
        mutex.withLock { scopes[sessionScopeKey]?.records?.get(subagentId) }

    /**
     * 剪裁超长历史并保留最近窗口。
     *
     * 从完整 user 边界切齐，插入明确的裁剪说明，避免把删头历史冒充完整上下文。
     *
     * @param history 完整历史
     * @return 剪裁后的历史
     */
    fun boundHistoryWithNotice(history: List<ConversationMessage>): List<ConversationMessage> {
        if (history.size <= MAX_HISTORY_MESSAGES_PER_AGENT) return history
        val dropTarget = history.size - MAX_HISTORY_MESSAGES_PER_AGENT
        val startIndex = (dropTarget until history.size)
            .firstOrNull { history[it].role == AgentMessageRoles.USER }
            ?: dropTarget
        if (startIndex <= 0) return history
        val notice = ConversationMessage(
            role = AgentMessageRoles.USER,
            content = "[子智能体历史裁剪提示：更早的 " + startIndex + " 条消息已超出保留窗口并省略，以下为最近保留的完整对话轮次。]",
        )
        return buildList(history.size - startIndex + 1) {
            add(notice)
            addAll(history.subList(startIndex, history.size))
        }
    }

    /**
     * 读取或创建作用域状态，调用方必须持有互斥锁。
     *
     * @param sessionScopeKey 会话作用域键
     * @return 作用域状态
     */
    private fun scopeState(sessionScopeKey: String): ScopeState =
        scopes.getOrPut(sessionScopeKey) { ScopeState() }

    /**
     * 持久化会话，失败只记录日志，不影响内存中的续接能力。
     *
     * @param entity 会话实体
     */
    private suspend fun persist(entity: SubagentSessionEntity) {
        runCatching { repository.upsert(entity) }
            .onFailure { error -> AppLogger.d("子智能体会话持久化失败", error.javaClass.simpleName) }
    }

    /**
     * 组合活跃句柄的复合键。
     *
     * @param sessionScopeKey 会话作用域键
     * @param subagentId 子智能体标识
     * @return 复合键
     */
    private fun composeKey(sessionScopeKey: String, subagentId: String): String =
        sessionScopeKey + "::" + subagentId

    private companion object {

        /** 保留给主智能体的名称。 */
        const val RESERVED_ROOT_NAME = "lead"

        /** 作用域状态上限。 */
        const val MAX_MEMORY_SCOPES = 16

        /** 单作用域内存记录上限。 */
        const val MAX_MEMORY_AGENTS_PER_SCOPE = 24

        /** 单个子智能体保留的历史消息上限。 */
        const val MAX_HISTORY_MESSAGES_PER_AGENT = 96

        /** 压缩索引最多列出的子智能体数量。 */
        const val COMPACTION_DIGEST_LIMIT = 12

        /** 合法名称格式。 */
        val SUBAGENT_NAME_REGEX = Regex("^[a-z][a-z0-9-]{0,31}$")

        /** 自动编号名称格式。 */
        val SUBAGENT_SEQ_REGEX = Regex("^(?:agent-|sub_)(\\d+)$")
    }
}
