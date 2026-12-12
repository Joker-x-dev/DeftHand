package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 读写系统设置执行器测试。
 *
 * 覆盖命令构造、设置提供者回退、越权键名拒绝、跨用户拒绝、读回验证成功与失败、
 * 通道不可用与权限被拒的原因码以及敏感标记。
 *
 * @author Joker.X
 */
class AgentSettingToolHandlerTest {

    /** 特权命令执行接口假实现。 */
    private val runner = FakeAgentPrivilegeCommandRunner()

    /** 设备能力读取接口假实现。 */
    private val facts = FakeAgentDeviceFacts()

    /** 读取设置执行器。 */
    private val getHandler = GetSettingToolHandler(runner, facts)

    /** 修改设置执行器。 */
    private val setHandler = SetSettingToolHandler(runner, facts)

    /** 读取参数。 */
    private fun getArguments(
        key: String = "screen_brightness",
        userId: Int? = null,
        namespace: String = "system",
    ) = buildJsonObject {
        put("namespace", namespace)
        put("key", key)
        userId?.let { put("user_id", it) }
    }

    /** 设置参数。 */
    private fun setArguments(
        key: String = "screen_brightness",
        value: String = "42",
        userId: Int? = null,
    ) = buildJsonObject {
        put("namespace", "system")
        put("key", key)
        put("value", value)
        userId?.let { put("user_id", it) }
    }

    /** 读取设置经系统服务执行并标记敏感。 */
    @Test
    fun `读取设置经系统服务执行`() = runBlocking {
        runner.answerInOrder(FakeAgentPrivilegeCommandRunner.success("42\n"))
        val result = getHandler.execute(getArguments())
        assertEquals("service settings get --user 0 system screen_brightness", runner.descriptions()[0])
        assertTrue(result.sensitive)
        assertEquals("42", result.payload["value"].toString().trim('"'))
        assertEquals("true", result.payload["present"].toString())
        assertEquals("system_service", result.payload["source"].toString().trim('"'))
    }

    /** 通道不可用时退回设置提供者读取。 */
    @Test
    fun `通道不可用时退回设置提供者`() = runBlocking {
        runner.answerInOrder(FakeAgentPrivilegeCommandRunner.channelUnavailable())
        facts.settingValues[AgentSettingNamespace.SYSTEM to "screen_brightness"] = "7"
        val result = getHandler.execute(getArguments())
        assertEquals("7", result.payload["value"].toString().trim('"'))
        assertEquals("settings_provider", result.payload["source"].toString().trim('"'))
    }

    /** 通道与提供者都读不到时返回通道不可用。 */
    @Test
    fun `通道与提供者都不可用时失败`() = runBlocking {
        runner.answerInOrder(FakeAgentPrivilegeCommandRunner.channelUnavailable())
        val result = getHandler.execute(getArguments())
        assertEquals(AgentToolErrorCodes.PRIVILEGE_UNAVAILABLE, result.codeOrNull())
    }

    /** 跨用户读取被拒绝且不执行命令。 */
    @Test
    fun `跨用户读取被拒绝`() = runBlocking {
        val result = getHandler.execute(getArguments(userId = 10))
        assertEquals(AgentToolErrorCodes.USER_SCOPE_UNSUPPORTED, result.codeOrNull())
        assertTrue(runner.commands.isEmpty())
    }

    /** 非法键名被拒绝且不执行命令。 */
    @Test
    fun `非法键名被拒绝`() = runBlocking {
        val result = getHandler.execute(getArguments(key = "screen_brightness;reboot"))
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
        assertTrue(runner.commands.isEmpty())
    }

    /** 受保护键允许读取。 */
    @Test
    fun `受保护键允许读取`() = runBlocking {
        runner.answerInOrder(FakeAgentPrivilegeCommandRunner.success("0\n"))
        val result = getHandler.execute(getArguments(key = "adb_enabled", namespace = "global"))
        assertEquals(null, result.codeOrNull())
        assertEquals("service settings get --user 0 global adb_enabled", runner.descriptions()[0])
    }

    /** 写入后读回一致返回已验证。 */
    @Test
    fun `写入读回一致`() = runBlocking {
        runner.answerInOrder(
            FakeAgentPrivilegeCommandRunner.success("10\n"),
            FakeAgentPrivilegeCommandRunner.success(""),
            FakeAgentPrivilegeCommandRunner.success("42\n"),
        )
        val result = setHandler.execute(setArguments(value = "42"))
        assertEquals(null, result.codeOrNull())
        assertTrue(result.sensitive)
        assertEquals(
            "service settings put --user 0 system screen_brightness 42",
            runner.descriptions()[1],
        )
        assertEquals("true", result.payload["verified"].toString())
        assertEquals("10", result.payload["before"].toString().trim('"'))
        assertEquals("42", result.payload["after"].toString().trim('"'))
    }

    /** 写入后读回不一致返回状态未确认。 */
    @Test
    fun `写入读回不一致`() = runBlocking {
        runner.answerInOrder(
            FakeAgentPrivilegeCommandRunner.success("10\n"),
            FakeAgentPrivilegeCommandRunner.success(""),
            FakeAgentPrivilegeCommandRunner.success("10\n"),
        )
        val result = setHandler.execute(setArguments(value = "42"))
        assertEquals(AgentToolErrorCodes.STATE_CHANGE_UNCONFIRMED, result.codeOrNull())
        assertEquals("10", result.payload["after"].toString().trim('"'))
        assertEquals("42", result.payload["expected"].toString().trim('"'))
        assertFalse(result.payload["verified"].toString().toBoolean())
    }

    /** 受保护键写入被拒绝且不执行命令。 */
    @Test
    fun `受保护键写入被拒绝`() = runBlocking {
        val result = setHandler.execute(setArguments(key = "adb_enabled", value = "1"))
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
        assertTrue(runner.commands.isEmpty())
    }

    /** 超长设置值写入被拒绝。 */
    @Test
    fun `超长设置值被拒绝`() = runBlocking {
        val result = setHandler.execute(setArguments(value = "x".repeat(2_001)))
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
        assertTrue(runner.commands.isEmpty())
    }

    /** 读取失败时写入不执行。 */
    @Test
    fun `读取失败时不写入`() = runBlocking {
        runner.answerInOrder(FakeAgentPrivilegeCommandRunner.permissionDenied())
        val result = setHandler.execute(setArguments())
        assertEquals(AgentToolErrorCodes.PRIVILEGE_PERMISSION_DENIED, result.codeOrNull())
        assertTrue(runner.commands.size == 1)
    }

    /** 命令被系统拒绝时返回权限错误。 */
    @Test
    fun `写入被拒绝返回权限错误`() = runBlocking {
        runner.answerInOrder(
            FakeAgentPrivilegeCommandRunner.success("10\n"),
            FakeAgentPrivilegeCommandRunner.success("", exitCode = 1, stderr = "Permission Denial: writing secure settings"),
        )
        val result = setHandler.execute(setArguments())
        assertEquals(AgentToolErrorCodes.PRIVILEGE_PERMISSION_DENIED, result.codeOrNull())
    }
}
