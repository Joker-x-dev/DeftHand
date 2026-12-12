package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 系统面板。
 *
 * @author Joker.X
 */
@Serializable
internal enum class AgentSystemPanel {

    /** 通知栏。 */
    @SerialName("notifications")
    NOTIFICATIONS,

    /** 快捷设置面板。 */
    @SerialName("quick_settings")
    QUICK_SETTINGS,
}

/**
 * open_system_panel 工具参数。
 *
 * @param panel 要打开的系统面板
 * @author Joker.X
 */
@Serializable
internal data class OpenSystemPanelArguments(
    val panel: AgentSystemPanel,
)

/**
 * 打开系统面板工具执行器。
 *
 * 通知栏与快捷设置都通过无障碍全局动作打开，动作未被接受时返回失败而不是默认成功。
 *
 * @param gateway 动作执行接口
 * @author Joker.X
 */
internal class OpenSystemPanelToolHandler(
    private val gateway: AgentToolActionGateway,
) : AgentToolHandler<OpenSystemPanelArguments>(
    name = NAME,
    argumentsSerializer = OpenSystemPanelArguments.serializer(),
) {

    /**
     * 打开系统面板。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: OpenSystemPanelArguments): AgentToolOutcome {
        val action = when (arguments.panel) {
            AgentSystemPanel.NOTIFICATIONS -> AgentGlobalAction.NOTIFICATIONS
            AgentSystemPanel.QUICK_SETTINGS -> AgentGlobalAction.QUICK_SETTINGS
        }
        if (!gateway.performGlobalAction(action)) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.ACTION_FAILED,
                message = "系统面板未打开，确认无障碍服务已连接。",
            )
        }
        return AgentToolOutcome.success {
            put("panel", arguments.panel.name.lowercase())
        }
    }

    /** 工具名。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "open_system_panel"
    }
}
