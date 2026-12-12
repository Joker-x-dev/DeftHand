package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 系统按键工具执行器测试。
 *
 * 覆盖全局动作分支、输入法回车分支与粘贴分支：粘贴必须读取剪贴板并写入输入框，
 * 不进入全局动作通道；剪贴板为空时返回明确失败。
 *
 * @author Joker.X
 */
class PressKeyToolHandlerTest {

    /** 动作执行接口假实现。 */
    private val gateway = FakeAgentToolActionGateway()

    /** 待测执行器。 */
    private val handler = PressKeyToolHandler(gateway)

    /** 请求参数。 */
    private fun arguments(button: String): kotlinx.serialization.json.JsonObject =
        buildJsonObject { put("button", button) }

    /** 返回键走无障碍全局动作。 */
    @Test
    fun `BACK 走全局动作`() = runBlocking {
        val result = handler.execute(arguments("BACK"))
        assertEquals(null, result.codeOrNull())
        assertTrue(result.booleanOrFalse("ok") || result.codeOrNull() == null)
        assertEquals(listOf(AgentGlobalAction.BACK), gateway.globalActions)
        assertEquals(0, gateway.pasteCount)
    }

    /** 通知栏按键走全局动作。 */
    @Test
    fun `NOTIFICATIONS 走全局动作`() = runBlocking {
        handler.execute(arguments("NOTIFICATIONS"))
        assertEquals(listOf(AgentGlobalAction.NOTIFICATIONS), gateway.globalActions)
    }

    /** 回车键触发输入法回车。 */
    @Test
    fun `ENTER 触发输入法回车`() = runBlocking {
        val result = handler.execute(arguments("ENTER"))
        assertEquals(null, result.codeOrNull())
        assertEquals(1, gateway.enterCount)
        assertEquals(0, gateway.globalActions.size)
    }

    /** 没有输入框时回车返回动作失败。 */
    @Test
    fun `无输入框时回车失败`() = runBlocking {
        gateway.pressEnterResult = false
        val result = handler.execute(arguments("ENTER"))
        assertEquals(AgentToolErrorCodes.ACTION_FAILED, result.codeOrNull())
    }

    /** 粘贴分支读取剪贴板并写入输入框。 */
    @Test
    fun `PASTE 读取剪贴板并粘贴`() = runBlocking {
        gateway.pasteResult = AgentClipboardPaste.Pasted(5)
        val result = handler.execute(arguments("PASTE"))
        assertEquals(null, result.codeOrNull())
        assertEquals(1, gateway.pasteCount)
        assertEquals(5, result.intOrNull("characters"))
        assertEquals(0, gateway.globalActions.size)
    }

    /** 剪贴板为空时粘贴返回剪贴板不可用。 */
    @Test
    fun `PASTE 剪贴板为空时失败`() = runBlocking {
        gateway.pasteResult = AgentClipboardPaste.Empty
        val result = handler.execute(arguments("PASTE"))
        assertEquals(AgentToolErrorCodes.CLIPBOARD_UNAVAILABLE, result.codeOrNull())
    }

    /** 没有输入框时粘贴返回输入不可用。 */
    @Test
    fun `PASTE 无输入框时失败`() = runBlocking {
        gateway.pasteResult = AgentClipboardPaste.NoTarget
        val result = handler.execute(arguments("PASTE"))
        assertEquals(AgentToolErrorCodes.TEXT_INPUT_UNAVAILABLE, result.codeOrNull())
    }

    /** 按键枚举非法时返回参数错误。 */
    @Test
    fun `按键枚举非法时返回参数错误`() = runBlocking {
        val result = handler.execute(arguments("POWER"))
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
    }
}
