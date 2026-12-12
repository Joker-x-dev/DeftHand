package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 系统按键。
 *
 * 取值与 press_key 的 button 枚举一致；PASTE 需要剪贴板读取与文本写入能力。
 *
 * @author Joker.X
 */
@Serializable
internal enum class AgentSystemButton {

    /** 返回。 */
    BACK,

    /** 回到桌面。 */
    HOME,

    /** 输入法回车。 */
    ENTER,

    /** 最近任务。 */
    RECENTS,

    /** 粘贴剪贴板。 */
    PASTE,

    /** 下拉通知栏。 */
    NOTIFICATIONS,

    /** 展开快捷设置。 */
    QUICK_SETTINGS,
}

/**
 * press_key 工具参数。
 *
 * @param button 系统按键
 * @author Joker.X
 */
@Serializable
internal data class PressKeyArguments(
    val button: AgentSystemButton,
)

/**
 * 系统按键工具执行器。
 *
 * BACK、HOME、RECENTS、NOTIFICATIONS 与 QUICK_SETTINGS 走无障碍全局动作；ENTER 触发输入法回车；
 * PASTE 先读取剪贴板再写入当前输入框，不回显粘贴内容。
 *
 * @param gateway 动作执行接口
 * @author Joker.X
 */
internal class PressKeyToolHandler(
    private val gateway: AgentToolActionGateway,
) : AgentToolHandler<PressKeyArguments>(
    name = NAME,
    argumentsSerializer = PressKeyArguments.serializer(),
) {

    /**
     * 执行系统按键。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: PressKeyArguments): AgentToolOutcome =
        when (arguments.button) {
            AgentSystemButton.BACK -> global(AgentGlobalAction.BACK)
            AgentSystemButton.HOME -> global(AgentGlobalAction.HOME)
            AgentSystemButton.RECENTS -> global(AgentGlobalAction.RECENTS)
            AgentSystemButton.NOTIFICATIONS -> global(AgentGlobalAction.NOTIFICATIONS)
            AgentSystemButton.QUICK_SETTINGS -> global(AgentGlobalAction.QUICK_SETTINGS)
            AgentSystemButton.ENTER -> if (gateway.pressEnter()) {
                AgentToolOutcome.success {
                    put("button", AgentSystemButton.ENTER.name)
                    put("method", METHOD_IME_ENTER)
                }
            } else {
                AgentToolOutcome.failure(
                    code = AgentToolErrorCodes.ACTION_FAILED,
                    message = "没有可触发回车的输入框。",
                )
            }

            AgentSystemButton.PASTE -> paste()
        }

    /**
     * 执行全局动作。
     *
     * @param action 全局动作
     * @return 工具执行结果
     * @author Joker.X
     */
    private suspend fun global(action: AgentGlobalAction): AgentToolOutcome =
        if (gateway.performGlobalAction(action)) {
            AgentToolOutcome.success {
                put("button", action.name)
                put("method", METHOD_GLOBAL_ACTION)
            }
        } else {
            AgentToolOutcome.failure(
                code = AgentToolErrorCodes.ACTION_FAILED,
                message = "全局动作未执行成功，确认无障碍服务已连接。",
            )
        }

    /**
     * 执行剪贴板粘贴。
     *
     * @return 工具执行结果
     * @author Joker.X
     */
    private suspend fun paste(): AgentToolOutcome = when (val paste = gateway.pasteClipboard()) {
        is AgentClipboardPaste.Pasted -> AgentToolOutcome.success {
            put("button", AgentSystemButton.PASTE.name)
            put("method", METHOD_CLIPBOARD)
            put("characters", paste.characters)
        }

        AgentClipboardPaste.Empty -> AgentToolOutcome.failure(
            code = AgentToolErrorCodes.CLIPBOARD_UNAVAILABLE,
            message = "剪贴板为空，先写入内容再粘贴。",
        )

        AgentClipboardPaste.Unavailable -> AgentToolOutcome.failure(
            code = AgentToolErrorCodes.CLIPBOARD_UNAVAILABLE,
            message = "剪贴板读取失败或输入框拒绝写入。",
        )

        AgentClipboardPaste.NoTarget -> AgentToolOutcome.failure(
            code = AgentToolErrorCodes.TEXT_INPUT_UNAVAILABLE,
            message = "没有可粘贴的输入框；先点击目标输入框。",
        )
    }

    /** 工具名与执行方式标记。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "press_key"

        /** 执行方式：无障碍全局动作。 */
        const val METHOD_GLOBAL_ACTION = "global_action"

        /** 执行方式：输入法回车。 */
        const val METHOD_IME_ENTER = "ime_enter"

        /** 执行方式：剪贴板粘贴。 */
        const val METHOD_CLIPBOARD = "clipboard"
    }
}
