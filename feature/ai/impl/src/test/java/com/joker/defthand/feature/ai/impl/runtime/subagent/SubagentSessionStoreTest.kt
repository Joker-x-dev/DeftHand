package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.api.model.subagent.SubagentActivitySnapshot
import com.joker.defthand.feature.ai.api.model.subagent.SubagentStepSnapshot
import com.joker.defthand.feature.ai.api.model.subagent.SubagentUsageSnapshot
import kotlinx.coroutines.runBlocking
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 子智能体会话存储测试。
 *
 * 覆盖自动命名、显式名称校验与查重、续接恢复、并发重入拒绝、单实例停止、持久化回落内存、
 * 历史裁剪与压缩索引。
 */
class SubagentSessionStoreTest {

    private val repository = FakeSubagentSessionRepository()
    private val store = SubagentSessionStore(repository).also { store -> store.clock = { 1_000L } }

    private suspend fun create(
        name: String? = null,
        scope: String = "scope-1",
        controller: SubagentRunControl = SubagentRunControl(),
        history: List<ConversationMessage> = emptyList(),
        readonly: Boolean = false,
        forked: Boolean = false,
    ): SubagentSessionStore.CreateOutcome = store.createNew(
        sessionScopeKey = scope,
        conversationId = "conv-1",
        parentRunId = "run-1",
        parentToolCallId = "call-1",
        requestedName = name,
        description = "检查配置",
        prompt = "读取配置文件",
        readonly = readonly,
        forked = forked,
        initialHistory = history,
        controller = controller,
    )

    private suspend fun settleRecord(
        record: SubagentSessionStore.SessionRecord,
        scope: String = "scope-1",
        controller: SubagentRunControl = SubagentRunControl(),
        status: String = SubagentActivitySnapshot.STATUS_COMPLETED,
    ) {
        store.settle(
            record = record,
            parentToolCallId = "call-1",
            description = "检查配置",
            prompt = "读取配置文件",
            modelId = "primary-model",
            modelDisplayName = "Primary",
            status = status,
            stopReason = SubagentActivitySnapshot.STOP_COMPLETED,
            updatedHistory = record.history + ConversationMessage(AgentMessageRoles.USER, "读取配置文件"),
            fullSteps = listOf(
                SubagentStepSnapshot(
                    id = "tool-1-c1",
                    kind = SubagentStepSnapshot.KIND_TOOL,
                    title = "read_file",
                    detail = "ok",
                    status = SubagentStepSnapshot.STATUS_SUCCESS,
                    toolName = "read_file",
                ),
            ),
            outputText = "完成",
            errorText = null,
            usage = SubagentUsageSnapshot(inputTokens = 10, outputTokens = 4),
            totalToolSteps = 1,
            hasSensitiveReads = false,
        )
        store.releaseActive(scope, record.subagentId)
    }

    @Test
    fun `自动命名递增且显式名称在会话内唯一`() = runBlocking {
        val first = assertIs<SubagentSessionStore.CreateOutcome.Created>(create())
        assertEquals("agent-1", first.record.subagentId)
        val second = assertIs<SubagentSessionStore.CreateOutcome.Created>(create())
        assertEquals("agent-2", second.record.subagentId)
        val named = assertIs<SubagentSessionStore.CreateOutcome.Created>(create("crash-log"))
        assertEquals("crash-log", named.record.subagentId)
        val duplicate = assertIs<SubagentSessionStore.CreateOutcome.DuplicateName>(create("crash-log"))
        assertTrue(duplicate.currentlyRunning)
        val autoNext = assertIs<SubagentSessionStore.CreateOutcome.Created>(create())
        assertEquals("agent-3", autoNext.record.subagentId)
        val otherScope = assertIs<SubagentSessionStore.CreateOutcome.Created>(create("crash-log", scope = "scope-2"))
        assertEquals("crash-log", otherScope.record.subagentId)
    }

    @Test
    fun `显式名称校验拒绝非法格式与保留名`() = runBlocking {
        listOf("lead", "CrashLog", "crash_log", "-bad", "a".repeat(33), "子代理", "1abc").forEach { name ->
            val invalid = assertIs<SubagentSessionStore.CreateOutcome.InvalidName>(create(name), name)
            assertEquals(name, invalid.requestedName)
        }
        listOf("a", "crash-log", "agent-9").forEach { name ->
            assertIs<SubagentSessionStore.CreateOutcome.Created>(create(name), name)
        }
    }

    @Test
    fun `结算写入完整会话且续接从持久化恢复历史`() = runBlocking {
        val created = assertIs<SubagentSessionStore.CreateOutcome.Created>(create("crash-log"))
        assertEquals(1, repository.rows.size)
        assertEquals("call-1", repository.rows.values.single().parentToolCallId)
        settleRecord(created.record, controller = created.handle.controller)
        assertNotNull(store.inMemoryRecord("scope-1", "crash-log"))

        // 模拟进程重启：新的存储实例只依赖持久化仓库。
        val restarted = SubagentSessionStore(repository)
        val resumed = assertIs<SubagentSessionStore.AcquireResumeOutcome.Ready>(
            restarted.acquireForResume("scope-1", "crash-log", "run-2", "call-2", SubagentRunControl()),
        )
        assertEquals("run-2", resumed.handle.parentRunId)
        assertEquals("call-2", resumed.handle.parentToolCallId)
        assertEquals(1, resumed.record.history.size)
        assertEquals(AgentMessageRoles.USER, resumed.record.history.single().role)

        // 再次结算应持久化两轮上下文，供下一次续接使用。
        restarted.settle(
            record = resumed.record,
            parentToolCallId = "call-2",
            description = "继续检查",
            prompt = "继续",
            modelId = "primary-model",
            modelDisplayName = "Primary",
            status = SubagentActivitySnapshot.STATUS_COMPLETED,
            stopReason = SubagentActivitySnapshot.STOP_COMPLETED,
            updatedHistory = resumed.record.history + ConversationMessage(AgentMessageRoles.ASSISTANT, "补充结果"),
            fullSteps = emptyList(),
            outputText = "补充结果",
            errorText = null,
            usage = null,
            totalToolSteps = 2,
            hasSensitiveReads = false,
        )
        val loaded = assertNotNull(restarted.loadFullSnapshot("scope-1", "crash-log"))
        assertEquals("补充结果", loaded.output)
        assertEquals(2, loaded.totalToolSteps)
        assertEquals(SubagentActivitySnapshot.STATUS_COMPLETED, loaded.status)
        assertEquals(SubagentActivitySnapshot.DEFAULT_MODE_LABEL, loaded.subagentType)
        // 续接后会话记录只保留最近一次父调用标识，历史卡片仍可回看同一实例的完整详情。
        assertNotNull(restarted.loadFullSnapshot("scope-1", "crash-log"))
        assertNull(restarted.loadFullSnapshot("scope-1", "missing"))
    }

    @Test
    fun `续接拒绝不存在与运行中实例且保留原模式`() = runBlocking {
        val missing = store.acquireForResume("scope-1", "missing", "run-1", "call-1", SubagentRunControl())
        assertEquals(SubagentSessionStore.AcquireResumeOutcome.NotFound, missing)
        val created = assertIs<SubagentSessionStore.CreateOutcome.Created>(create("reader", readonly = true))
        val running = store.acquireForResume("scope-1", "reader", "run-1", "call-2", SubagentRunControl())
        assertEquals(SubagentSessionStore.AcquireResumeOutcome.AlreadyRunning, running)
        settleRecord(created.record, controller = created.handle.controller)
        val ready = assertIs<SubagentSessionStore.AcquireResumeOutcome.Ready>(
            store.acquireForResume("scope-1", "reader", "run-1", "call-3", SubagentRunControl()),
        )
        assertTrue(ready.record.readonly)
        // 另一会话作用域看不到该实例。
        assertEquals(
            SubagentSessionStore.AcquireResumeOutcome.NotFound,
            store.acquireForResume("scope-2", "reader", "run-1", "call-3", SubagentRunControl()),
        )
    }

    @Test
    fun `用户可单独停止目标子智能体且不扩散到其他实例与父运行`() = runBlocking {
        val first = assertIs<SubagentSessionStore.CreateOutcome.Created>(create("first"))
        val second = assertIs<SubagentSessionStore.CreateOutcome.Created>(create("second"))
        assertTrue(store.cancelSubagentByUser("run-1", "call-1", "first"))
        assertTrue(first.handle.controller.isCancelled)
        assertTrue(first.handle.userCancelled.get())
        assertFalse(second.handle.controller.isCancelled)
        assertFalse(second.handle.userCancelled.get())
        assertFalse(store.cancelSubagentByUser("run-1", "call-1", "missing"))
        // 停止后的实例可被续接，新句柄使用新的控制入口。
        settleRecord(first.record, controller = first.handle.controller, status = SubagentActivitySnapshot.STATUS_CANCELLED)
        val resumed = assertIs<SubagentSessionStore.AcquireResumeOutcome.Ready>(
            store.acquireForResume("scope-1", "first", "run-1", "call-9", SubagentRunControl()),
        )
        assertFalse(resumed.handle.controller.isCancelled)
    }

    @Test
    fun `持久化失败时回落内存续接且清理作用域`() = runBlocking {
        val created = assertIs<SubagentSessionStore.CreateOutcome.Created>(create("memory-only"))
        repository.failAll = true
        settleRecord(created.record, controller = created.handle.controller)
        val memoryRecord = assertNotNull(store.inMemoryRecord("scope-1", "memory-only"))
        assertEquals(1, memoryRecord.history.size)
        val resumed = assertIs<SubagentSessionStore.AcquireResumeOutcome.Ready>(
            store.acquireForResume("scope-1", "memory-only", "run-2", "call-2", SubagentRunControl()),
        )
        assertTrue(store.cancelSubagentByUser("", "call-2", "memory-only"))
        assertTrue(resumed.handle.controller.isCancelled)
        store.clearConversation("scope-1")
        assertNull(store.inMemoryRecord("scope-1", "memory-only"))
    }

    @Test
    fun `超长历史按用户轮次边界裁剪并附说明`() = runBlocking {
        val history = buildList {
            add(ConversationMessage(AgentMessageRoles.USER, "最早提问"))
            add(ConversationMessage(AgentMessageRoles.ASSISTANT, "最早回答"))
            repeat(60) { turn ->
                add(ConversationMessage(AgentMessageRoles.USER, "问题 $turn"))
                add(ConversationMessage(AgentMessageRoles.ASSISTANT, "回答 $turn"))
            }
        }
        val bounded = store.boundHistoryWithNotice(history)
        assertTrue(bounded.size <= 97)
        assertTrue(bounded.first().content.contains("历史裁剪提示"))
        assertEquals(AgentMessageRoles.USER, bounded[1].role)
        assertTrue(bounded.last().content == "回答 59")
    }

    @Test
    fun `压缩索引只列出本作用域实例摘要`() = runBlocking {
        val created = assertIs<SubagentSessionStore.CreateOutcome.Created>(create("digest-target"))
        settleRecord(created.record, controller = created.handle.controller)
        val digest = store.formatCompactionDigest("scope-1")
        assertTrue(digest.contains("digest-target"))
        assertTrue(digest.contains("tools=1"))
        assertTrue(store.formatCompactionDigest("scope-other").isEmpty())
    }

    @Test
    fun `清理会话作用域停止本作用域实例并保留其他会话记录`() = runBlocking {
        val active = assertIs<SubagentSessionStore.CreateOutcome.Created>(create("active", scope = "scope-1"))
        val settled = assertIs<SubagentSessionStore.CreateOutcome.Created>(create("settled", scope = "scope-1"))
        settleRecord(settled.record, controller = settled.handle.controller)
        val other = assertIs<SubagentSessionStore.CreateOutcome.Created>(create("other", scope = "scope-2"))

        store.clearConversation("scope-1")

        assertTrue(active.handle.controller.isCancelled)
        assertFalse(other.handle.controller.isCancelled)
        assertNull(store.inMemoryRecord("scope-1", "settled"))
        assertTrue(repository.rows.keys.none { key -> key.startsWith("scope-1::") })
        assertTrue(repository.rows.containsKey("scope-2::other"))
        assertTrue(store.formatCompactionDigest("scope-1").isEmpty())
    }
}
