package com.joker.defthand.feature.ai.impl.runtime.agent.coordinator

import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalDecision
import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalRequest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield

/**
 * 协调器运行控制测试。
 *
 * 覆盖暂停与取消标记、补充指令队列以及工具审批的挂起、回传与清理，重点验证等待方不会永久挂起。
 *
 * @author Joker.X
 */
class CoordinatedRunControlTest {

    @Test
    fun pauseAndResumeToggleWithoutTouchingCancel() {
        val control = CoordinatedRunControl()

        control.pause()
        assertTrue(control.isPaused)
        assertFalse(control.isCancelled)

        control.resume()
        assertFalse(control.isPaused)
        assertFalse(control.isCancelled)
    }

    @Test
    fun steeringQueuesInOrderUntilPolled() {
        val control = CoordinatedRunControl()

        assertTrue(control.steer("  继续执行  "))
        assertTrue(control.steer("顺便报告电量"))
        assertTrue(control.hasPendingSteering)
        assertEquals("继续执行", control.pollSteering())
        assertEquals("顺便报告电量", control.pollSteering())
        assertNull(control.pollSteering())
        assertFalse(control.hasPendingSteering)
    }

    @Test
    fun steeringRejectedForBlankTextAndCancelledRun() {
        val control = CoordinatedRunControl()

        assertFalse(control.steer("   "))

        control.cancel()
        assertFalse(control.steer("继续执行"))
        assertFalse(control.hasPendingSteering)
    }

    @Test
    fun awaitApprovalResumesOnDecision() = runBlocking {
        val control = CoordinatedRunControl()
        val waiting = async { control.awaitApproval(approvalRequest()) }
        // 等待控制登记审批请求后再回传决策
        while (!control.isAwaitingApproval) yield()

        assertTrue(control.resolveApproval(REQUEST_ID, AgentApprovalDecision.Approve))
        assertEquals(AgentApprovalDecision.Approve, withTimeout(TIMEOUT_MS) { waiting.await() })
        assertFalse(control.isAwaitingApproval)
    }

    @Test
    fun resolveApprovalOfMatchesToolCallId() = runBlocking {
        val control = CoordinatedRunControl()
        val waiting = async { control.awaitApproval(approvalRequest()) }
        while (!control.isAwaitingApproval) yield()

        assertTrue(control.resolveApprovalOf(TOOL_CALL_ID, AgentApprovalDecision.AlwaysApprove))
        assertEquals(
            AgentApprovalDecision.AlwaysApprove,
            withTimeout(TIMEOUT_MS) { waiting.await() },
        )
    }

    @Test
    fun resolveUnknownApprovalIsIgnored() {
        val control = CoordinatedRunControl()

        assertFalse(control.resolveApproval("request-missing", AgentApprovalDecision.Approve))
        assertFalse(control.resolveApprovalOf("call-missing", AgentApprovalDecision.Approve))
    }

    @Test
    fun releasePendingApprovalsRejectsWaiters() = runBlocking {
        val control = CoordinatedRunControl()
        val waiting = async { control.awaitApproval(approvalRequest()) }
        while (!control.isAwaitingApproval) yield()

        control.releasePendingApprovals("运行已结束")

        val decision = withTimeout(TIMEOUT_MS) { waiting.await() }
        assertEquals("运行已结束", assertIs<AgentApprovalDecision.Reject>(decision).reason)
        assertFalse(control.isAwaitingApproval)
    }

    @Test
    fun awaitApprovalAfterCancelRejectsImmediately() = runBlocking {
        val control = CoordinatedRunControl()
        control.cancel()

        val decision = withTimeout(TIMEOUT_MS) { control.awaitApproval(approvalRequest()) }

        assertEquals(
            CoordinatedRunControl.REASON_RUN_ENDED,
            assertIs<AgentApprovalDecision.Reject>(decision).reason,
        )
        assertFalse(control.isAwaitingApproval)
    }

    /**
     * 构造审批请求。
     *
     * @return 审批请求
     * @author Joker.X
     */
    private fun approvalRequest(): AgentApprovalRequest = AgentApprovalRequest(
        requestId = REQUEST_ID,
        round = 1,
        toolCallId = TOOL_CALL_ID,
        toolName = "echo",
        argsPreview = "{}",
        requirement = approvalRequirement(),
    )

    private companion object {

        /** 测试审批请求标识。 */
        const val REQUEST_ID = "request-1"

        /** 测试工具调用标识。 */
        const val TOOL_CALL_ID = "call-1"

        /** 等待超时毫秒数。 */
        const val TIMEOUT_MS = 5_000L
    }
}
