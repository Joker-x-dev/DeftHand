package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * launch_app 工具参数。
 *
 * 字段与工具目录 Schema 对应：`package_name` 与 `app_name` 至少提供一个，
 * `display` 默认 auto。
 *
 * @param packageName 精确包名
 * @param appName 应用显示名
 * @param display 启动目标画布
 * @author Joker.X
 */
@Serializable
internal data class LaunchAppArguments(
    @SerialName("package_name") val packageName: String? = null,
    @SerialName("app_name") val appName: String? = null,
    @SerialName("display") val display: AgentLaunchDisplay = AgentLaunchDisplay.AUTO,
)

/**
 * 启动应用工具执行器。
 *
 * 优先按包名启动；包名缺失时经已安装应用注册表把显示名解析为包名。目标为本应用自身时不启动，
 * 直接返回明确原因，避免模型把当前前台包名当作待启动目标而空转。未安装、无启动入口、
 * 无虚拟屏会话与系统拒绝分别返回独立原因码。
 *
 * @param controller 应用检索与启动能力
 * @author Joker.X
 */
internal class LaunchAppToolHandler(
    private val controller: AgentAppController,
) : AgentToolHandler<LaunchAppArguments>(
    name = NAME,
    argumentsSerializer = LaunchAppArguments.serializer(),
) {

    /**
     * 执行应用启动。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: LaunchAppArguments): AgentToolOutcome {
        val requestedPackage = arguments.packageName?.trim()?.takeIf { value -> value.isNotEmpty() }
        val requestedName = arguments.appName?.trim()?.takeIf { value -> value.isNotEmpty() }
        if (requestedPackage == null && requestedName == null) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "package_name 与 app_name 至少提供一个。",
            )
        }
        if (requestedPackage != null) {
            AgentPackagePolicy.formatRejectionReason(requestedPackage)?.let { reason ->
                return AgentToolOutcome.failure(AgentToolErrorCodes.INVALID_ARGUMENTS, reason)
            }
        }
        if (requestedName != null && requestedName.length > MAX_APP_NAME) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "app_name 超过 " + MAX_APP_NAME + " 个字符。",
            )
        }
        val packageName = withContext(Dispatchers.IO) {
            val packageMissing = requestedPackage != null &&
                requestedName != null &&
                !controller.isInstalled(requestedPackage)
            when {
                // 包名未安装且同时给出应用名时按应用名回落，覆盖模型猜错包名的场景。
                packageMissing -> controller.resolveLabel(requestedName.orEmpty())
                requestedPackage != null -> requestedPackage
                requestedName != null -> controller.resolveLabel(requestedName)
                else -> null
            }
        } ?: return AgentToolOutcome.failure(
            code = AgentToolErrorCodes.APP_NOT_FOUND,
            message = "没有找到匹配的已安装应用；先调用 search_apps 确认包名。",
        ) {
            put("package_name", requestedPackage)
            put("app_name", requestedName)
        }
        if (packageName == controller.selfPackageName) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.APP_SELF_TARGET,
                message = "目标包名 " + packageName + " 是 DeftHand 自身，不执行启动；工具调用已在当前进程内完成。",
            ) {
                put("package_name", packageName)
            }
        }
        return when (val result = withContext(Dispatchers.IO) { controller.launch(packageName, arguments.display) }) {
            is AgentAppLaunch.Started -> AgentToolOutcome.success {
                put("package_name", result.packageName)
                put("app_name", result.label)
                put("display_requested", arguments.display.name.lowercase())
                put("display", result.display)
                put("launch_status", LAUNCH_STATUS_REQUESTED)
                put("note", NOTE_LAUNCH_STATUS)
            }

            AgentAppLaunch.SelfTarget -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.APP_SELF_TARGET,
                message = "目标应用是 DeftHand 自身，不执行启动。",
            ) {
                put("package_name", packageName)
            }

            AgentAppLaunch.NotFound -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.APP_NOT_FOUND,
                message = "当前用户未安装包名 " + packageName + "；先调用 search_apps 确认。",
            ) {
                put("package_name", packageName)
            }

            AgentAppLaunch.NoLaunchEntry -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.APP_LAUNCH_UNAVAILABLE,
                message = "应用 " + packageName + " 没有可启动界面，无法通过启动入口打开；改用其它工具或改为打开 URI。",
            ) {
                put("package_name", packageName)
            }

            AgentAppLaunch.VirtualUnavailable -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.VIRTUAL_DISPLAY_UNAVAILABLE,
                message = "后台虚拟屏会话未建立，无法在虚拟屏启动；显式设置 display=main 在主屏启动。",
            ) {
                put("package_name", packageName)
                put("display_requested", arguments.display.name.lowercase())
            }

            AgentAppLaunch.Rejected -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.APP_LAUNCH_REJECTED,
                message = "系统拒绝启动 " + packageName + "；确认应用处于启用状态后重试。",
            ) {
                put("package_name", packageName)
            }
        }
    }

    /** 工具名、参数上限与面向模型的状态说明。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "launch_app"

        /** 应用显示名长度上限。 */
        const val MAX_APP_NAME = 200

        /** 启动请求已提交。 */
        const val LAUNCH_STATUS_REQUESTED = "requested"

        /** 启动状态说明。 */
        const val NOTE_LAUNCH_STATUS =
            "launch_status=requested 表示启动请求已提交，窗口是否出现需用 wait_for_package 或 observe_screen 确认。"
    }
}
