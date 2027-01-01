package com.joker.defthand.core.permission

import com.joker.defthand.core.automation.privilege.PrivilegeUiState
import com.joker.defthand.core.automation.privilege.PrivilegeTransport
import com.joker.defthand.core.automation.privilege.PrivilegeSource
import com.joker.defthand.core.accessibility.A11yPresence
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Test

/**
 * 能力校验测试。
 *
 * 各入口按模式声明的必须能力校验，多校验一项会拦住本不需要该能力的入口。
 *
 * @author Joker.X
 */
class CapabilityStateTest {

    /** 连接身份不变时，断开请求立即阻止放行，退出失败后重新开放原有能力。 */
    @Test
    fun executionChangesFollowDisconnectAttempt() = runBlocking {
        val root = PrivilegeUiState(privilegeConnected = true, privilegeSource = PrivilegeSource.ROOT)
        val shell = root.copy(privilegeSource = PrivilegeSource.SHELL)
        val changes = flowOf(
            root,
            root.copy(disconnecting = true),
            root.copy(disconnecting = true, privilegeConnected = false),
            root,
            shell,
            shell.copy(disconnecting = true),
            shell,
        ).executionChanges().toList()
        kotlin.test.assertEquals(
            listOf(true to true, false to false, true to true, true to false, false to false, true to false),
            changes,
        )
    }

    /** 服务身份与启动方式正交，断连、未知身份和设备 Root 探测均不可放行。 */
    @Test
    fun executionDependsOnConnectedIdentity() {
        for (transport in PrivilegeTransport.entries) {
            for (identity in PrivilegeSource.entries) {
                val state = PrivilegeUiState(
                    privilegeConnected = true,
                    transport = transport,
                    privilegeSource = identity,
                    rootProviderDetected = true,
                )
                kotlin.test.assertEquals(identity == PrivilegeSource.ROOT, state.rootExecution)
                kotlin.test.assertEquals(identity == PrivilegeSource.SHELL, state.shellExecution)
                assertFalse(state.copy(privilegeConnected = false).privilegedExecution)
                // 退出请求发出至 Binder 真正释放前，禁止继续派发任务。
                assertFalse(state.copy(disconnecting = true).privilegedExecution)
                kotlin.test.assertEquals(
                    identity == PrivilegeSource.SHELL || identity == PrivilegeSource.ROOT,
                    state.privilegedExecution,
                )
            }
        }
    }

    /** 灵动岛入口只校验无障碍，不受应用列表限制。 */
    @Test
    fun `灵动岛入口只校验无障碍`() {
        assertFalse(Capability.APP_LIST in PermissionMode.AI_ISLAND.required)
        try {
            A11yPresence.update(false)
            assertFalse(CapabilityState.isReady(PermissionMode.AI_ISLAND))
            A11yPresence.update(true)
            assertTrue(CapabilityState.isReady(PermissionMode.AI_ISLAND))
        } finally {
            A11yPresence.update(false)
        }
    }

    /** 任选完整路径，缺少可选通知不阻塞执行。 */
    @Test
    fun resolveCompleteAlternative() {
        val request = CapabilityRequest(
            paths = listOf(setOf(Capability.A11Y, Capability.APP_LIST), setOf(Capability.PRIVILEGE)),
            optional = setOf(Capability.NOTIFY),
        )
        val partial = CapabilityGrants(mapOf(Capability.A11Y to true, Capability.NOTIFY to true))
        assertTrue(request.resolve(partial) == null)
        val shell = CapabilityGrants(mapOf(Capability.PRIVILEGE to true))
        assertTrue(request.resolve(shell) == setOf(Capability.PRIVILEGE))
        assertTrue(request.suggested(shell) == request.resolve(shell))
    }

    /** 录制不能通过无障碍代替高级通道，独立窗口无需高级权限。 */
    @Test
    fun recordingRequiresBothChannels() {
        val grants = CapabilityGrants(mapOf(Capability.OVERLAY to true, Capability.A11Y to true))
        assertFalse(grants.isReady(PermissionMode.RECORD.required))
        assertTrue(grants.isReady(PermissionMode.OVERLAY_ONLY.required))
        assertTrue(grants.isReady(PermissionMode.ACCESSIBILITY_OVERLAY.required))
    }
}
