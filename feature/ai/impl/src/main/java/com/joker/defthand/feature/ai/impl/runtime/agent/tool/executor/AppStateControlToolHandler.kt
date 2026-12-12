package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * app_state_control 工具参数。
 *
 * @param packageName 精确包名
 * @param action 状态动作
 * @param userId 目标 Android 用户，省略表示应用所属用户
 * @author Joker.X
 */
@Serializable
internal data class AppStateControlArguments(
    @SerialName("package_name")
    val packageName: String,
    val action: AgentAppStateAction,
    @SerialName("user_id")
    val userId: Int? = null,
)

/**
 * 应用状态控制工具执行器。
 *
 * 执行前必须读到目标用户行，读不到时直接返回状态不可用而不执行动作，避免停止或冻结
 * 一个不可见的包。执行后重新读取目标用户行并比较 stopped 或 enabled 状态：
 * 读回满足目标才返回 verified=true。
 *
 * @param runner 特权命令执行接口
 * @param facts 设备能力读取接口
 * @author Joker.X
 */
internal class AppStateControlToolHandler(
    private val runner: AgentPrivilegeCommandRunner,
    private val facts: AgentDeviceFacts,
) : AgentToolHandler<AppStateControlArguments>(
    name = NAME,
    argumentsSerializer = AppStateControlArguments.serializer(),
) {

    /**
     * 控制应用状态并读回验证。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: AppStateControlArguments): AgentToolOutcome {
        val userId = AgentDeviceUserScope.resolve(arguments.userId, facts.currentUserId())
            ?: return AgentDeviceUserScope.scopeFailure(arguments.userId)
        AgentPackagePolicy.rejectionReason(arguments.packageName)?.let { reason ->
            return AgentToolOutcome.failure(AgentToolErrorCodes.INVALID_ARGUMENTS, reason)
        }
        val dumpCommand = AgentAppStateContract.dumpCommand(arguments.packageName)
        val beforeRun = runner.execute(dumpCommand, "读取应用状态")
        if (beforeRun is AgentCommandRun.Rejected) return beforeRun.outcome
        val before = AgentAppStateContract.parseState(
            (beforeRun as AgentCommandRun.Accepted).output,
            userId,
        ) ?: return AgentToolOutcome.failure(
            code = AgentToolErrorCodes.STATE_UNAVAILABLE,
            message = "未执行操作：无法读取该应用在目标用户中的状态；应用可能未安装、不可见或查询被拒绝。",
        ) {
            put("package_name", arguments.packageName)
            put("user_id", userId)
        }
        val write = runner.execute(
            AgentAppStateContract.writeCommand(
                action = arguments.action,
                packageName = arguments.packageName,
                userId = userId,
            ),
            "控制应用状态",
        )
        if (write is AgentCommandRun.Rejected) return write.outcome
        val afterRun = runner.execute(dumpCommand, "读取应用状态")
        if (afterRun is AgentCommandRun.Rejected) return afterRun.outcome
        val after = AgentAppStateContract.parseState(
            (afterRun as AgentCommandRun.Accepted).output,
            userId,
        ) ?: return AgentToolOutcome.failure(
            code = AgentToolErrorCodes.STATE_CHANGE_UNCONFIRMED,
            message = "操作请求已被接受，但无法重新读取应用状态；先查询当前状态再决定是否重试。",
        ) {
            put("package_name", arguments.packageName)
            put("user_id", userId)
        }
        val satisfied = AgentAppStateContract.satisfied(arguments.action, after)
        if (!satisfied) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.STATE_CHANGE_UNCONFIRMED,
                message = "操作请求已被接受，但读回状态未达到目标；先查询当前状态再决定是否重试。",
            ) {
                put("package_name", arguments.packageName)
                put("action", arguments.action.action)
                put("user_id", userId)
                put("before", before.toJson())
                put("after", after.toJson())
                put("verified", false)
            }
        }
        return AgentToolOutcome.success {
            put("package_name", arguments.packageName)
            put("action", arguments.action.action)
            put("user_id", userId)
            put("scope", "app_user")
            put("before", before.toJson())
            put("after", after.toJson())
            put("state_field", stateFieldOf(arguments.action))
            put("verified", true)
        }
    }

    /**
     * 构造状态快照 JSON。
     *
     * @return 状态快照
     * @author Joker.X
     */
    private fun AgentAppState.toJson() = buildJsonObject {
        put("stopped", stopped)
        put("enabled_state", enabledState)
    }

    /**
     * 读取状态字段名。
     *
     * @param action 状态动作
     * @return 读回的字段名
     * @author Joker.X
     */
    private fun stateFieldOf(action: AgentAppStateAction): String =
        if (action == AgentAppStateAction.FORCE_STOP) "stopped" else "enabled_state"

    /** 工具名。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "app_state_control"
    }
}
