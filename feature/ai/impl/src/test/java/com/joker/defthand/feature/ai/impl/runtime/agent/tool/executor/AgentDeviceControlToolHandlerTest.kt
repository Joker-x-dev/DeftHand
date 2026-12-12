package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 设备状态与显示控制执行器测试。
 *
 * 覆盖开关读写命令、应用状态读回、亮度与息屏时间换算、勿扰模式读回，
 * 以及通道不可用、权限被拒、状态未确认三类失败的区分。
 *
 * @author Joker.X
 */
class AgentDeviceControlToolHandlerTest {

    /** 特权命令执行接口假实现。 */
    private val runner = FakeAgentPrivilegeCommandRunner()

    /** 设备能力读取接口假实现。 */
    private val facts = FakeAgentDeviceFacts()

    /** 查询开关执行器。 */
    private val getStateHandler = GetDeviceStateToolHandler(runner, facts)

    /** 设置开关执行器。 */
    private val setStateHandler = SetDeviceStateToolHandler(runner, facts)

    /** 应用状态执行器。 */
    private val appStateHandler = AppStateControlToolHandler(runner, facts)

    /** 显示状态执行器。 */
    private val displayHandler = GetDisplayStateToolHandler(runner, facts)

    /** 亮度执行器。 */
    private val brightnessHandler = SetBrightnessToolHandler(runner, facts)

    /** 息屏时间执行器。 */
    private val timeoutHandler = SetScreenTimeoutToolHandler(runner, facts)

    /** 勿扰执行器。 */
    private val dndHandler = SetDoNotDisturbToolHandler(runner, facts)

    /** 查询开关状态。 */
    @Test
    fun `查询 Wi-Fi 状态`() = runBlocking {
        runner.answerInOrder(FakeAgentPrivilegeCommandRunner.success("Wifi is enabled"))
        val result = getStateHandler.execute(stateArguments("wifi"))
        assertEquals(null, result.codeOrNull())
        assertEquals("service wifi status", runner.descriptions()[0])
        assertEquals("true", result.payload["enabled"].toString())
    }

    /** 无法解析状态时返回状态不可用。 */
    @Test
    fun `无法解析状态时失败`() = runBlocking {
        runner.answerInOrder(FakeAgentPrivilegeCommandRunner.success("unexpected"))
        val result = getStateHandler.execute(stateArguments("wifi"))
        assertEquals(AgentToolErrorCodes.STATE_UNAVAILABLE, result.codeOrNull())
    }

    /** NFC 查询返回设备不支持且不执行命令。 */
    @Test
    fun `NFC 查询返回设备不支持`() = runBlocking {
        val result = getStateHandler.execute(stateArguments("nfc"))
        assertEquals(AgentToolErrorCodes.DEVICE_UNSUPPORTED, result.codeOrNull())
        assertTrue(runner.commands.isEmpty())
    }

    /** 已处于目标状态时不重复切换。 */
    @Test
    fun `已处于目标状态时不切换`() = runBlocking {
        runner.answerInOrder(FakeAgentPrivilegeCommandRunner.success("Wifi is enabled"))
        val result = setStateHandler.execute(setStateArguments("wifi", true))
        assertEquals(null, result.codeOrNull())
        assertEquals(1, runner.commands.size)
        assertEquals("false", result.payload["changed"].toString())
        assertEquals("true", result.payload["verified"].toString())
    }

    /** 切换后读回一致返回已验证。 */
    @Test
    fun `切换后读回一致`() = runBlocking {
        runner.answerInOrder(
            FakeAgentPrivilegeCommandRunner.success("Wifi is disabled"),
            FakeAgentPrivilegeCommandRunner.success(""),
            FakeAgentPrivilegeCommandRunner.success("Wifi is enabled"),
        )
        val result = setStateHandler.execute(setStateArguments("wifi", true))
        assertEquals(null, result.codeOrNull())
        assertEquals("service wifi set-wifi-enabled enabled", runner.descriptions()[1])
        assertEquals("true", result.payload["verified"].toString())
        assertEquals("true", result.payload["changed"].toString())
    }

    /** 切换后读回不一致返回状态未确认。 */
    @Test
    fun `切换后读回不一致`() = runBlocking {
        runner.answerInOrder(
            FakeAgentPrivilegeCommandRunner.success("Wifi is disabled"),
            FakeAgentPrivilegeCommandRunner.success(""),
            FakeAgentPrivilegeCommandRunner.success("Wifi is disabled"),
        )
        val result = setStateHandler.execute(setStateArguments("wifi", true))
        assertEquals(AgentToolErrorCodes.STATE_CHANGE_UNCONFIRMED, result.codeOrNull())
        assertEquals("false", result.payload["after"].toString())
        assertEquals("true", result.payload["expected"].toString())
    }

    /** 通道不可用时切换立即失败。 */
    @Test
    fun `通道不可用时切换失败`() = runBlocking {
        runner.answerInOrder(FakeAgentPrivilegeCommandRunner.channelUnavailable())
        val result = setStateHandler.execute(setStateArguments("bluetooth", true))
        assertEquals(AgentToolErrorCodes.PRIVILEGE_UNAVAILABLE, result.codeOrNull())
        assertEquals(1, runner.commands.size)
    }

    /** 写入被系统拒绝时返回权限错误。 */
    @Test
    fun `写入被拒绝返回权限错误`() = runBlocking {
        runner.answerInOrder(
            FakeAgentPrivilegeCommandRunner.success("Wifi is disabled"),
            FakeAgentPrivilegeCommandRunner.success("", exitCode = 1, stderr = "Permission Denial: not allowed"),
        )
        val result = setStateHandler.execute(setStateArguments("wifi", true))
        assertEquals(AgentToolErrorCodes.PRIVILEGE_PERMISSION_DENIED, result.codeOrNull())
    }

    /** 强制停止应用并读回停止状态。 */
    @Test
    fun `强制停止应用读回状态`() = runBlocking {
        runner.answerInOrder(
            FakeAgentPrivilegeCommandRunner.success("  User 0: installed=true stopped=false enabled=0\n"),
            FakeAgentPrivilegeCommandRunner.success(""),
            FakeAgentPrivilegeCommandRunner.success("  User 0: installed=true stopped=true enabled=0\n"),
        )
        val result = appStateHandler.execute(appArguments("com.example.app", "force_stop"))
        assertEquals(null, result.codeOrNull())
        assertEquals(
            "service activity force-stop --user 0 com.example.app",
            runner.descriptions()[1],
        )
        assertEquals("true", result.payload["verified"].toString())
        assertEquals("stopped", result.payload["state_field"].toString().trim('"'))
    }

    /** 包名非法时不执行命令。 */
    @Test
    fun `包名非法时不执行命令`() = runBlocking {
        val result = appStateHandler.execute(appArguments("com.example;reboot", "freeze"))
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
        assertTrue(runner.commands.isEmpty())
    }

    /** 读不到应用状态时不执行冻结。 */
    @Test
    fun `读不到应用状态时不执行`() = runBlocking {
        runner.answerInOrder(FakeAgentPrivilegeCommandRunner.success("no user line"))
        val result = appStateHandler.execute(appArguments("com.example.app", "freeze"))
        assertEquals(AgentToolErrorCodes.STATE_UNAVAILABLE, result.codeOrNull())
        assertEquals(1, runner.commands.size)
    }

    /** 显示状态读取亮度与设置。 */
    @Test
    fun `显示状态读取亮度与设置`() = runBlocking {
        runner.answerInOrder(FakeAgentPrivilegeCommandRunner.success("55.5\n"))
        val result = displayHandler.execute(buildJsonObject { })
        assertEquals(null, result.codeOrNull())
        assertEquals("55.5", result.payload["brightness_percent"].toString())
        assertEquals("true", result.payload["auto_brightness"].toString())
        assertEquals("30", result.payload["screen_timeout_seconds"].toString())
    }

    /** 亮度读回在 1 个百分点内视为成功。 */
    @Test
    fun `亮度读回在误差内视为成功`() = runBlocking {
        runner.answerInOrder(
            FakeAgentPrivilegeCommandRunner.success("10.0\n"),
            FakeAgentPrivilegeCommandRunner.success(""),
            FakeAgentPrivilegeCommandRunner.success("55.4\n"),
        )
        val result = brightnessHandler.execute(buildJsonObject { put("percent", 55) })
        assertEquals(null, result.codeOrNull())
        assertEquals(
            "service display set-brightness 55 --unit percentage",
            runner.descriptions()[1],
        )
        assertEquals("true", result.payload["verified"].toString())
    }

    /** 亮度读回超出误差返回状态未确认。 */
    @Test
    fun `亮度读回超出误差`() = runBlocking {
        runner.answerInOrder(
            FakeAgentPrivilegeCommandRunner.success("10.0\n"),
            FakeAgentPrivilegeCommandRunner.success(""),
            FakeAgentPrivilegeCommandRunner.success("80.0\n"),
        )
        val result = brightnessHandler.execute(buildJsonObject { put("percent", 55) })
        assertEquals(AgentToolErrorCodes.STATE_CHANGE_UNCONFIRMED, result.codeOrNull())
        assertEquals("80.0", result.payload["after_percent"].toString())
    }

    /** 亮度越界被拒绝且不执行命令。 */
    @Test
    fun `亮度越界被拒绝`() = runBlocking {
        val result = brightnessHandler.execute(buildJsonObject { put("percent", 101) })
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
        assertTrue(runner.commands.isEmpty())
    }

    /** 息屏时间按毫秒写入并读回。 */
    @Test
    fun `息屏时间按毫秒写入并读回`() = runBlocking {
        runner.answerInOrder(
            FakeAgentPrivilegeCommandRunner.success("15000\n"),
            FakeAgentPrivilegeCommandRunner.success(""),
            FakeAgentPrivilegeCommandRunner.success("30000\n"),
        )
        val result = timeoutHandler.execute(buildJsonObject { put("seconds", 30) })
        assertEquals(null, result.codeOrNull())
        assertEquals(
            "service settings put --user 0 system screen_off_timeout 30000",
            runner.descriptions()[1],
        )
        assertEquals("true", result.payload["verified"].toString())
    }

    /** 息屏时间越界被拒绝。 */
    @Test
    fun `息屏时间越界被拒绝`() = runBlocking {
        val result = timeoutHandler.execute(buildJsonObject { put("seconds", 5) })
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
    }

    /** 勿扰模式写入后读回一致。 */
    @Test
    fun `勿扰模式读回一致`() = runBlocking {
        runner.answerInOrder(
            FakeAgentPrivilegeCommandRunner.success("0\n"),
            FakeAgentPrivilegeCommandRunner.success(""),
            FakeAgentPrivilegeCommandRunner.success("1\n"),
        )
        val result = dndHandler.execute(buildJsonObject { put("mode", "priority") })
        assertEquals(null, result.codeOrNull())
        assertEquals("service notification set_dnd priority", runner.descriptions()[1])
        assertEquals("true", result.payload["verified"].toString())
    }

    /** 已处于目标勿扰模式时不写入。 */
    @Test
    fun `已处于目标勿扰模式时不写入`() = runBlocking {
        runner.answerInOrder(FakeAgentPrivilegeCommandRunner.success("1\n"))
        val result = dndHandler.execute(buildJsonObject { put("mode", "priority") })
        assertEquals(null, result.codeOrNull())
        assertEquals(1, runner.commands.size)
        assertEquals("false", result.payload["changed"].toString())
    }

    /** 查询开关参数。 */
    private fun stateArguments(target: String) = buildJsonObject { put("target", target) }

    /** 设置开关参数。 */
    private fun setStateArguments(target: String, enabled: Boolean) = buildJsonObject {
        put("target", target)
        put("enabled", enabled)
    }

    /** 应用状态参数。 */
    private fun appArguments(packageName: String, action: String) = buildJsonObject {
        put("package_name", packageName)
        put("action", action)
    }
}
