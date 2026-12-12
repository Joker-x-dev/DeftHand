package com.joker.defthand.feature.ai.impl.runtime.agent.coordinator

import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalDecision
import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalRequest
import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentEvent.AssistantBlockKind
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.AgentTokenUsage
import com.joker.defthand.feature.ai.api.model.agent.ModelResponse
import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import com.joker.defthand.feature.ai.api.model.agent.ToolExecutor
import com.joker.defthand.feature.ai.api.model.agent.ToolResult
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.AgentSteeringSource
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.AgentToolApprovalPolicy
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.assistantText
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.assistantToolCalls
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.loopRequest
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.loopTool
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.ScriptedAgentProviderClient
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.newAgentLoop
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.AgentLoop

/**
 * Agent 运行协调器测试。
 *
 * 事件来源分为两类：假事件流验证会话生命周期与命令入口，真实 [com.joker.defthand.feature.ai.impl.runtime.agent.loop.AgentLoop]
 * 验证装配后的完整审批回路。
 *
 * @author Joker.X
 */
class AgentRunCoordinatorTest {

    @Test
    fun startReducesEventsIntoSingleRunSnapshot() = runBlocking {
        val coordinator = AgentRunCoordinator(
            AgentRunStream { request ->
                flow {
                    emit(runStartedEvent(toolCount = 2))
                    emit(AgentEvent.RoundStarted(1, 2))
                    emit(AgentEvent.AssistantBlockDelta(1, AssistantBlockKind.TEXT, 0, 2, "完成"))
                    emit(AgentEvent.ToolStarted(1, "call-1", "echo", "{}"))
                    emit(AgentEvent.ToolFinished(1, "call-1", "echo", "结果", 0, 0, true))
                    emit(AgentEvent.RunFinished(1, 2))
                    request.onCompleted(ModelResponse.Text("完成"))
                }
            },
        )

        assertTrue(coordinator.start { control, steering -> coordinatorRequest(control, steering) })
        val snapshot = coordinator.awaitSnapshot { it.phase == AgentRunPhase.COMPLETED }

        assertEquals(AgentRunInfo(0, 0, 2, false), snapshot.info)
        assertEquals(3, snapshot.messages.size)
        assertEquals(AgentRunMessage.User("打开设置"), snapshot.messages[0])
        assertEquals("完成", assertIs<AgentRunMessage.Assistant>(snapshot.messages[1]).text)
        assertEquals("call-1", assertIs<AgentRunMessage.Tool>(snapshot.messages[2]).toolCallId)
        assertTrue(snapshot.runningTools.isEmpty())
        assertTrue(snapshot.pendingApprovals.isEmpty())
    }

    @Test
    fun runningToolIsVisibleBeforeToolFinishes() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val coordinator = AgentRunCoordinator(
            AgentRunStream {
                flow {
                    emit(runStartedEvent())
                    emit(AgentEvent.ToolStarted(1, "call-1", "echo", "{}"))
                    gate.await()
                    emit(AgentEvent.ToolFinished(1, "call-1", "echo", "结果", 0, 0, true))
                    emit(AgentEvent.RunFinished(1, 2))
                }
            },
        )

        assertTrue(coordinator.start { control, steering -> coordinatorRequest(control, steering) })
        val running = coordinator.awaitSnapshot { it.runningTools.isNotEmpty() }
        assertEquals("echo", running.runningTools.single().name)
        assertEquals(AgentRunPhase.RUNNING, running.phase)

        gate.complete(Unit)
        val finished = coordinator.awaitSnapshot { it.phase == AgentRunPhase.COMPLETED }
        assertTrue(finished.runningTools.isEmpty())
        assertEquals(1, finished.messages.filterIsInstance<AgentRunMessage.Tool>().size)
    }

    @Test
    fun approvalDecisionIsDeliveredToRunControl() = runBlocking {
        var control: AgentRunControl? = null
        val coordinator = AgentRunCoordinator(
            AgentRunStream {
                flow {
                    emit(runStartedEvent())
                    emit(AgentEvent.ToolApprovalRequired(1, "call-1", "echo", "{}", approvalRequirement()))
                    awaitCancellation()
                }
            },
        )

        assertTrue(
            coordinator.start { runControl, steering ->
                control = runControl
                coordinatorRequest(runControl, steering)
            },
        )
        val pending = coordinator.awaitSnapshot { it.pendingApprovals.isNotEmpty() }
        assertEquals("call-1", pending.pendingApprovals.single().toolCallId)

        val waiting = async { control!!.awaitApproval(approvalRequest()) }
        // 等待运行控制登记审批请求后再回传决策
        while (!control!!.isAwaitingApproval) yield()

        assertTrue(coordinator.approve("call-1"))
        assertEquals(
            AgentApprovalDecision.Approve,
            withTimeout(SNAPSHOT_TIMEOUT_MS) { waiting.await() },
        )
        val resolved = coordinator.awaitSnapshot { it.pendingApprovals.isEmpty() }
        assertEquals(AgentRunPhase.RUNNING, resolved.phase)
        coordinator.finish()
    }

    @Test
    fun cancelEntersTerminalPhaseAndReleasesPendingApproval() = runBlocking {
        var control: AgentRunControl? = null
        val coordinator = AgentRunCoordinator(
            AgentRunStream {
                flow {
                    emit(runStartedEvent())
                    emit(AgentEvent.ToolApprovalRequired(1, "call-1", "echo", "{}", approvalRequirement()))
                    awaitCancellation()
                }
            },
        )

        assertTrue(
            coordinator.start { runControl, steering ->
                control = runControl
                coordinatorRequest(runControl, steering)
            },
        )
        coordinator.awaitSnapshot { it.phase == AgentRunPhase.AWAITING_APPROVAL }
        val waiting = async { control!!.awaitApproval(approvalRequest()) }
        while (!control!!.isAwaitingApproval) yield()

        coordinator.cancel()

        val cancelled = coordinator.awaitSnapshot { it.phase == AgentRunPhase.CANCELLED }
        assertTrue(cancelled.pendingApprovals.isEmpty())
        assertTrue(cancelled.runningTools.isEmpty())
        val decision = withTimeout(SNAPSHOT_TIMEOUT_MS) { waiting.await() }
        assertEquals(
            CoordinatedRunControl.REASON_CANCELLED,
            assertIs<AgentApprovalDecision.Reject>(decision).reason,
        )
    }

    @Test
    fun consecutiveRunsDoNotShareState() = runBlocking {
        val runCount = AtomicInteger()
        val coordinator = AgentRunCoordinator(
            AgentRunStream {
                when (runCount.incrementAndGet()) {
                    1 -> flow {
                        emit(runStartedEvent(toolCount = 3))
                        emit(AgentEvent.UsageReceived(1, AgentTokenUsage(inputTokens = 120, outputTokens = 30)))
                        emit(AgentEvent.ToolStarted(1, "call-1", "echo", "{}"))
                        emit(AgentEvent.ToolFinished(1, "call-1", "echo", "结果", 0, 0, true))
                        emit(AgentEvent.RunFinished(1, 2))
                    }

                    else -> flow {
                        emit(runStartedEvent(toolCount = 1))
                        emit(AgentEvent.RunFinished(1, 1))
                    }
                }
            },
        )

        assertTrue(
            coordinator.start { control, steering ->
                coordinatorRequest(control, steering, prompt = "第一轮请求")
            },
        )
        val first = coordinator.awaitSnapshot { it.phase == AgentRunPhase.COMPLETED }
        assertEquals(120L, first.usage.inputTokens)
        assertEquals(2, first.messages.size)
        assertEquals(3, assertIs<AgentRunInfo>(first.info).toolCount)

        assertTrue(
            coordinator.start { control, steering ->
                coordinatorRequest(control, steering, prompt = "第二轮请求")
            },
        )
        val second = coordinator.awaitSnapshot { it.phase == AgentRunPhase.COMPLETED }

        assertEquals(listOf(AgentRunMessage.User("第二轮请求")), second.messages)
        assertEquals(0L, second.usage.inputTokens)
        assertEquals(0, second.usage.requestCount)
        assertEquals(1, assertIs<AgentRunInfo>(second.info).toolCount)
        assertTrue(second.pendingApprovals.isEmpty())
        assertTrue(second.runningTools.isEmpty())
    }

    @Test
    fun steeringIsForwardedToRunControl() = runBlocking {
        var steering: AgentSteeringSource? = null
        val coordinator = AgentRunCoordinator(
            AgentRunStream {
                flow {
                    emit(runStartedEvent())
                    awaitCancellation()
                }
            },
        )

        assertTrue(
            coordinator.start { control, source ->
                steering = source
                coordinatorRequest(control, source)
            },
        )
        coordinator.awaitSnapshot { it.phase == AgentRunPhase.RUNNING }

        assertTrue(coordinator.steer("  顺便报告电量  "))
        assertEquals("顺便报告电量", steering!!.pollSteering())
        assertFalse(coordinator.steer("   "))
        coordinator.finish()
    }

    @Test
    fun pauseAndResumeAreReflectedInSnapshot() = runBlocking {
        val coordinator = AgentRunCoordinator(
            AgentRunStream {
                flow {
                    emit(runStartedEvent())
                    awaitCancellation()
                }
            },
        )

        assertTrue(coordinator.start { control, steering -> coordinatorRequest(control, steering) })
        coordinator.awaitSnapshot { it.phase == AgentRunPhase.RUNNING }

        coordinator.pause()
        assertEquals(AgentRunPhase.PAUSED, coordinator.snapshot.value.phase)

        coordinator.resume()
        assertEquals(AgentRunPhase.RUNNING, coordinator.snapshot.value.phase)
        coordinator.finish()
    }

    @Test
    fun startRejectedWhileRunInProgress() = runBlocking {
        val coordinator = AgentRunCoordinator(
            AgentRunStream {
                flow {
                    emit(runStartedEvent())
                    awaitCancellation()
                }
            },
        )

        assertTrue(coordinator.start { control, steering -> coordinatorRequest(control, steering) })
        assertFalse(coordinator.start { control, steering -> coordinatorRequest(control, steering) })
        coordinator.finish()
    }

    @Test
    fun finishClearsSnapshotAndAllowsNextRun() = runBlocking {
        val coordinator = AgentRunCoordinator(
            AgentRunStream {
                flow {
                    emit(runStartedEvent())
                    awaitCancellation()
                }
            },
        )

        assertTrue(coordinator.start { control, steering -> coordinatorRequest(control, steering) })
        coordinator.awaitSnapshot { it.phase == AgentRunPhase.RUNNING }

        coordinator.finish()

        assertEquals(AgentRunSnapshot(), coordinator.snapshot.value)
        assertTrue(coordinator.start { control, steering -> coordinatorRequest(control, steering) })
        coordinator.awaitSnapshot { it.phase == AgentRunPhase.RUNNING }
        coordinator.finish()
    }

    @Test
    fun streamFailureEntersFailedPhase() = runBlocking {
        val coordinator = AgentRunCoordinator(
            AgentRunStream {
                flow<AgentEvent> { throw IllegalStateException("事件流中断") }
            },
        )

        assertTrue(coordinator.start { control, steering -> coordinatorRequest(control, steering) })
        val failed = coordinator.awaitSnapshot { it.phase == AgentRunPhase.FAILED }

        val error = assertIs<AgentRunError>(failed.error)
        assertEquals("AGENT_COORDINATOR_STREAM_FAILED", error.code)
        assertEquals("事件流中断", error.message)
        assertFalse(error.retryable)
    }

    @Test
    fun realAgentLoopCompletesThroughCoordinator() = runBlocking {
        val loop = newAgentLoop(
            ScriptedAgentProviderClient { _, _ -> assistantText("已打开设置") },
        )
        // 使用生产装配的事件流入口，同时验证模块接线与真实主循环
        val coordinator = AgentRunCoordinator(AgentRunCoordinatorModule.provideAgentRunStream(loop))

        assertTrue(
            coordinator.start { control, steering ->
                loopRequest(control = control, steering = steering, prompt = "打开设置")
            },
        )
        // 最终正文在事件流结束后写入，等待终态与正文同时就绪
        val snapshot = coordinator.awaitSnapshot { current ->
            current.phase == AgentRunPhase.COMPLETED &&
                current.messages.any { message ->
                    message is AgentRunMessage.Assistant && message.text.isNotBlank()
                }
        }

        assertEquals(AgentRunMessage.User("打开设置"), snapshot.messages.first())
        assertEquals("已打开设置", snapshot.messages.filterIsInstance<AgentRunMessage.Assistant>().single().text)
        assertTrue(snapshot.pendingApprovals.isEmpty())
    }

    @Test
    fun realAgentLoopExecutesToolAfterApproval() = runBlocking {
        val calls = AtomicInteger()
        val client = ScriptedAgentProviderClient { _, _ ->
            when (calls.incrementAndGet()) {
                1 -> assistantToolCalls(ToolCall("call-1", "echo", "{}"))
                else -> assistantText("工具已执行")
            }
        }
        val executions = AtomicInteger()
        val executor = ToolExecutor {
            executions.incrementAndGet()
            ToolResult(content = buildJsonObject { put("ok", true) }.toString())
        }
        val loop = newAgentLoop(client, loopTool("echo"))
        var control: AgentRunControl? = null
        val coordinator = AgentRunCoordinator(AgentRunStream { request -> loop.run(request) })

        assertTrue(
            coordinator.start { runControl, steering ->
                control = runControl
                loopRequest(
                    control = runControl,
                    steering = steering,
                    executor = executor,
                    approvalPolicy = AgentToolApprovalPolicy { approvalRequirement() },
                )
            },
        )
        val pending = coordinator.awaitSnapshot { it.pendingApprovals.isNotEmpty() }
        val toolCallId = pending.pendingApprovals.single().toolCallId
        // 等待主循环真正挂起在审批请求上，避免决策早于挂起
        withTimeout(SNAPSHOT_TIMEOUT_MS) {
            while (!control!!.isAwaitingApproval) delay(5L)
        }

        assertTrue(coordinator.approve(toolCallId))

        val finished = coordinator.awaitSnapshot { current ->
            current.phase == AgentRunPhase.COMPLETED &&
                current.messages.any { message ->
                    message is AgentRunMessage.Assistant && message.text.isNotBlank()
                }
        }
        assertEquals(1, executions.get())
        assertEquals("工具已执行", finished.messages.filterIsInstance<AgentRunMessage.Assistant>().single().text)
        assertEquals(
            true,
            assertIs<AgentRunMessage.Tool>(finished.messages.filterIsInstance<AgentRunMessage.Tool>().single()).success,
        )
        assertTrue(finished.pendingApprovals.isEmpty())
    }

    /**
     * 构造审批请求。
     *
     * @return 审批请求
     * @author Joker.X
     */
    private fun approvalRequest(): AgentApprovalRequest = AgentApprovalRequest(
        requestId = "request-1",
        round = 1,
        toolCallId = "call-1",
        toolName = "echo",
        argsPreview = "{}",
        requirement = approvalRequirement(),
    )
}
