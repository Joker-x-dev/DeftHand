package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 移交呈现工具参数。
 *
 * @param reason 可选的移交原因，用于日志与结果回填
 * @author Joker.X
 */
@Serializable
internal data class PresentToUserArguments(
    val reason: String? = null,
)

/**
 * 把后台虚拟屏画面移交给用户的工具执行器。
 *
 * 语义来自工具目录：把虚拟屏中已准备就绪的应用无缝放大并移交到物理主屏前台。
 * 流程为「确认会话存在 → 读取会话目标应用 → 在物理主屏启动同一应用 → 关闭小窗」，
 * 任一步骤失败都给出可区分的失败原因，不把"没有会话"当成成功。
 *
 * @param appController 应用启动能力
 * @param handover 虚拟屏会话状态与释放能力
 * @author Joker.X
 */
internal class PresentToUserToolHandler(
    private val appController: AgentAppController,
    private val handover: AgentDisplayHandover,
) : AgentToolHandler<PresentToUserArguments>(
    name = NAME,
    argumentsSerializer = PresentToUserArguments.serializer(),
) {

    /**
     * 把小窗会话移交给用户。
     *
     * @param arguments 工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: PresentToUserArguments): AgentToolOutcome {
        if (!handover.isSessionActive()) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.VIRTUAL_DISPLAY_UNAVAILABLE,
                message = "当前没有运行中的小窗会话，没有可移交的画面；" +
                    "先在虚拟屏启动并准备好目标应用，再调用本工具。",
            ) {
                put("display", "virtual")
            }
        }
        val targetPackage = handover.targetPackage()
            ?: return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.VIRTUAL_DISPLAY_UNAVAILABLE,
                message = "小窗会话中尚未启动任何应用，没有可移交的画面。",
            ) {
                put("display", "virtual")
            }
        return when (
            val launch = appController.launch(targetPackage, AgentLaunchDisplay.MAIN)
        ) {
            is AgentAppLaunch.Started -> {
                handover.releaseSession()
                AgentToolOutcome.success {
                    put("package_name", launch.packageName)
                    put("label", launch.label)
                    put("from_display", "virtual")
                    put("to_display", launch.display)
                    put("session_released", true)
                    arguments.reason?.takeIf { it.isNotBlank() }?.let { reason -> put("reason", reason) }
                }
            }

            is AgentAppLaunch.NotFound -> failure(
                code = AgentToolErrorCodes.APP_NOT_FOUND,
                message = "小窗目标应用 " + targetPackage + " 已不在当前用户中安装，无法移交到主屏。",
                targetPackage = targetPackage,
            )

            is AgentAppLaunch.NoLaunchEntry -> failure(
                code = AgentToolErrorCodes.APP_LAUNCH_UNAVAILABLE,
                message = "小窗目标应用 " + targetPackage + " 没有可启动界面，无法移交到主屏。",
                targetPackage = targetPackage,
            )

            is AgentAppLaunch.SelfTarget -> failure(
                code = AgentToolErrorCodes.APP_SELF_TARGET,
                message = "小窗目标是 DeftHand 自身，不做主屏移交。",
                targetPackage = targetPackage,
            )

            is AgentAppLaunch.VirtualUnavailable,
            is AgentAppLaunch.Rejected,
            -> failure(
                code = AgentToolErrorCodes.APP_LAUNCH_REJECTED,
                message = "系统拒绝把 " + targetPackage + " 启动到主屏；小窗会话保持不变，请重试或让用户手动切换。",
                targetPackage = targetPackage,
            )
        }
    }

    /**
     * 构造移交失败结果。
     *
     * @param code 失败原因码
     * @param message 面向模型的说明
     * @param targetPackage 小窗目标应用
     * @return 失败结果
     * @author Joker.X
     */
    private fun failure(
        code: String,
        message: String,
        targetPackage: String,
    ): AgentToolOutcome = AgentToolOutcome.failure(code = code, message = message) {
        put("package_name", targetPackage)
        put("from_display", "virtual")
        put("to_display", "main")
        put("session_released", false)
    }

    /** 工具名。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "present_to_user"
    }
}
