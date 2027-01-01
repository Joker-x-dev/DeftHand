package com.joker.defthand.feature.ai.impl.coordinator

import com.joker.defthand.feature.ai.api.state.AiConversationState
import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalDecision
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.CoordinatedRunControl
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolCatalog
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolRequirementRegistry
import com.joker.defthand.feature.ai.impl.state.AgentCapabilitySource
import com.joker.defthand.feature.ai.impl.model.BuiltinTool
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Test

/** 授权卡片、执行身份与调用场景隔离测试。 */
class ChatToolAuthorizationTest {
    /** 实际内置工具声明。 */
    private val registry = DefaultAgentToolRequirementRegistry()

    /** 初始无高级服务连接。 */
    private var device = AgentToolCapabilities(rootAvailable = false)

    /** 本次调用独立控制通道。 */
    private val control = CoordinatedRunControl()

    /** 模拟设备授权变化。 */
    private val source = AgentCapabilitySource { device }

    /** 前台授权控制器。 */
    private val authorization = ChatToolAuthorization(registry, source)

    /** 待授权的显示状态查询。 */
    private val call = ToolCall("call", "get_display_state", "{}")

    /** 各内置动作均可按中文名找回，日常表达无需知道标识。 */
    @Test
    fun allBuiltinIntents() {
        for (tool in BuiltinTool.entries) {
            assertEquals(listOf(tool.id), discoveryHints(tool.title), tool.id)
            assertEquals(listOf(tool.id), discoveryHints(tool.id), tool.id)
        }
        assertEquals("search_apps", explicitDeviceTool("请帮我搜索手机上安装的时钟应用，告诉我名字和包名，不用打开。"))
        assertEquals("recent_notifications", explicitDeviceTool("请帮我查一下通知栏有几条通知，只要数量，别读正文。"))
        assertEquals("search_notification_history", explicitDeviceTool("帮我看看昨天的通知"))
        assertEquals("launch_app", explicitDeviceTool("帮我打开高德地图"))
        assertEquals("list_alarms", explicitDeviceTool("帮我查一下明天的闹钟"))
        assertEquals("get_sound_state", explicitDeviceTool("现在音量是多少"))
        assertNull(explicitDeviceTool("请不要读取通知"))
        assertNull(explicitDeviceTool("如何查看通知"))
        assertNull(explicitDeviceTool("请解释怎么打开手电筒"))
    }

    /** 常用指令匹配候选，精确名称优先于说明中的关键词。 */
    @Test
    fun discoverCommonActions() {
        assertEquals(listOf("set_alarm"), discoveryHints("明早七点叫醒我"))
        assertEquals(listOf("set_flashlight"), discoveryHints("打开手电筒"))
        assertEquals(listOf("launch_app"), discoveryHints("帮我打开微信"))
        assertEquals(listOf("set_brightness"), discoveryHints("调亮一点"))
        assertTrue(discoveryRank("set_alarm", "", "闹钟") > discoveryRank("list_alarms", "闹钟", "闹钟"))
        assertEquals("launch_app", explicitDeviceTool("帮我打开微信"))
        assertEquals("set_alarm", explicitDeviceTool("帮我设置一个明天早上八点的闹钟"))
        assertEquals("set_brightness", explicitDeviceTool("把亮度调到80%"))
        assertNull(explicitDeviceTool("不要打开手电筒"))
        assertNull(explicitDeviceTool("怎么打开手电筒"))
        assertNull(explicitDeviceTool("打开微信并发消息"))
        assertEquals(0, discoveryRank("set_alarm", "", ""))
    }

    /** 无系统权限要求的工具仍需独立的开启确认。 */
    @Test
    fun enableNeedsItsOwnDecision() = runBlocking {
        val waiting = async(start = CoroutineStart.UNDISPATCHED) {
            authorization.awaitCard("set_alarm", assertNotNull(registry.find("set_alarm")), control, 1, true)
        }
        val card = assertNotNull(authorization.pending.value)
        assertTrue(card.enableTool)
        assertTrue(assertNotNull(card.authorization).observed.isEmpty())
        control.resolveApprovalOf(card.toolCallId, AgentApprovalDecision.Reject("取消"))
        assertFalse(waiting.await())
        assertNull(authorization.pending.value)
    }

    /** Shell 可进入高级执行路径，敏感项保留 Root 策略。 */
    @Test
    fun distinguishShellAndRoot() {
        val shell = device.copy(shellAvailable = true)
        val root = device.copy(rootAvailable = true)
        assertEquals(AgentToolCapabilities.CODE_PRIVILEGE_REQUIRED, device.unavailableCode(call.name, registry))
        assertNull(shell.unavailableCode(call.name, registry))
        assertNull(root.unavailableCode(call.name, registry))
        assertEquals(AgentToolCapabilities.CODE_ROOT_REQUIRED, shell.unavailableCode("read_sms_code", registry))
        assertNull(root.unavailableCode("read_sms_code", registry))
        assertEquals(AgentToolCapabilities.CODE_BACKEND_UNAVAILABLE, root.unavailableCode("set_hotspot", registry))
        assertEquals(AgentToolCapabilities.CODE_BACKEND_UNAVAILABLE, root.unavailableCode("get_health_summary", registry))
        assertNull(device.unavailableCode("set_alarm", registry))
        assertNull(device.unavailableCode("set_timer", registry))
    }

    /** 系统访问权足够时不附加高级执行通道要求。 */
    @Test
    fun systemAccessWithoutPrivilege() {
        for (name in listOf("recent_notifications", "search_notification_history")) {
            assertNull(device.unavailableCode(name, registry))
            assertEquals(AgentToolCapabilities.CODE_NOTIFICATION_ACCESS_REQUIRED,
                device.copy(rootAvailable = true, notificationsAllowed = false).unavailableCode(name, registry))
        }
        for (name in listOf("recent_app_activity", "app_usage_summary")) {
            assertNull(device.unavailableCode(name, registry))
            assertEquals(AgentToolCapabilities.CODE_APP_USAGE_ACCESS_REQUIRED,
                device.copy(shellAvailable = true, usageAllowed = false).unavailableCode(name, registry))
        }
    }

    /** 切走并返回原对话时旧请求失效。 */
    @Test
    fun returningToConversationInvalidatesAuthorization() = runBlocking {
        val original = AiConversationState.currentConversationId.value
        try {
            AiConversationState.selectConversation("first")
            val valid = AiConversationState.bindSelection("first")
            val waiting = async(start = CoroutineStart.UNDISPATCHED) { authorization.check(call, control, valid) }
            val token = assertNotNull(authorization.pending.value).toolCallId
            AiConversationState.selectConversation("second")
            AiConversationState.selectConversation("first")
            device = device.copy(shellAvailable = true)
            assertTrue(control.resolveApprovalOf(token, AgentApprovalDecision.Approve))
            assertNotNull(waiting.await())
            assertFalse(valid())
        } finally {
            if (original != null) AiConversationState.selectConversation(original)
        }
    }

    /** 缺失能力只允许前台发现，关闭工具后不再暴露。 */
    @Test
    fun interactiveExposureRespectsPolicy() {
        val catalog = DefaultAgentToolCatalog(registry, DefaultAgentToolCatalog.defaultSections())
        val options = AgentToolCatalogOptions(interactiveAuthorization = true)
        assertFalse(catalog.descriptors(device).first { it.name == call.name }.enabled)
        assertTrue(catalog.descriptors(device, options).first { it.name == call.name }.enabled)
        val disabled = options.copy(disabledTools = setOf(call.name))
        assertFalse(catalog.descriptors(device, disabled).first { it.name == call.name }.enabled)
    }

    /** 授权回调只能消费一次，且不会批准同名的操作确认。 */
    @Test
    fun resumeExactlyOnce() = runBlocking {
        val waiting = async(start = CoroutineStart.UNDISPATCHED) { authorization.check(call, control) { true } }
        val token = assertNotNull(authorization.pending.value).toolCallId
        assertFalse(control.resolveApprovalOf(call.id, AgentApprovalDecision.Approve))
        device = device.copy(shellAvailable = true)
        assertTrue(control.resolveApprovalOf(token, AgentApprovalDecision.Approve))
        assertFalse(control.resolveApprovalOf(token, AgentApprovalDecision.Approve))
        assertNull(waiting.await())
        assertNull(authorization.pending.value)
    }

    /** 返回设置页面后重新核对真实能力与开关，缺一不可。 */
    @Test
    fun staleApprovalCannotExecute() = runBlocking {
        for (connected in listOf(false, true)) {
            var enabled = true
            val waiting = async(start = CoroutineStart.UNDISPATCHED) { authorization.check(call, control) { enabled } }
            val token = assertNotNull(authorization.pending.value).toolCallId
            enabled = !connected
            device = device.copy(shellAvailable = connected)
            control.resolveApprovalOf(token, AgentApprovalDecision.Approve)
            assertNotNull(waiting.await())
            assertNull(authorization.pending.value)
        }
    }

    /** 等待超时或用户取消会释放所有待办。 */
    @Test
    fun timeoutAndCancelClearPending() = runBlocking {
        val expired = ChatToolAuthorization(registry, source, timeoutMillis = 0L)
        assertNotNull(expired.check(call, control) { true })
        assertNull(expired.pending.value)
        val waiting = async(start = CoroutineStart.UNDISPATCHED) { authorization.check(call, control) { true } }
        control.cancel()
        assertNotNull(waiting.await())
        assertNull(authorization.pending.value)
        assertFalse(control.isAwaitingApproval)
    }
}
