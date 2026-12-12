package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/**
 * get_setting 工具参数。
 *
 * @param namespace 设置命名空间
 * @param key 设置键
 * @param userId 目标 Android 用户，省略表示应用所属用户
 * @author Joker.X
 */
@Serializable
internal data class GetSettingArguments(
    val namespace: AgentSettingNamespace,
    val key: String,
    @SerialName("user_id")
    val userId: Int? = null,
)

/**
 * 读取系统设置工具执行器。
 *
 * 优先经特权通道读取系统设置服务，得到与写入完全一致的取值口径；特权通道不可用时
 * 退回设置提供者直接读取，并在结果中标注来源。两种方式都读不到时返回状态不可用，
 * 不把「键不存在」与「无法读取」混为一谈。
 *
 * 读取结果可能包含设备标识等个人信息，结果标记为敏感，不写入持久会话。
 *
 * @param runner 特权命令执行接口
 * @param facts 设备能力读取接口
 * @author Joker.X
 */
internal class GetSettingToolHandler(
    private val runner: AgentPrivilegeCommandRunner,
    private val facts: AgentDeviceFacts,
) : AgentToolHandler<GetSettingArguments>(
    name = NAME,
    argumentsSerializer = GetSettingArguments.serializer(),
) {

    /**
     * 读取设置值。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: GetSettingArguments): AgentToolOutcome {
        val userId = AgentDeviceUserScope.resolve(arguments.userId, facts.currentUserId())
            ?: return AgentDeviceUserScope.scopeFailure(arguments.userId)
        AgentSettingContract.formatRejectionReason(arguments.key)?.let { reason ->
            return AgentToolOutcome.failure(AgentToolErrorCodes.INVALID_ARGUMENTS, reason)
        }
        val command = AgentSettingContract.readCommand(arguments.namespace, arguments.key, userId)
        return when (val run = runner.execute(command, "读取设置")) {
            is AgentCommandRun.Accepted -> {
                val value = AgentSettingContract.parseValue(run.output)
                present(
                    arguments = arguments,
                    userId = userId,
                    value = value,
                    present = value != null,
                    source = SOURCE_SYSTEM_SERVICE,
                )
            }

            is AgentCommandRun.Rejected -> {
                val local = facts.readSetting(arguments.namespace, arguments.key)
                if (local != null) {
                    present(
                        arguments = arguments,
                        userId = userId,
                        value = local,
                        present = true,
                        source = SOURCE_SETTINGS_PROVIDER,
                    )
                } else {
                    run.outcome
                }
            }
        }
    }

    /**
     * 构造成功载荷。
     *
     * @param arguments 工具参数
     * @param userId 生效用户
     * @param value 设置值
     * @param present 设置项是否存在
     * @param source 读取来源
     * @return 工具执行结果
     * @author Joker.X
     */
    private fun present(
        arguments: GetSettingArguments,
        userId: Int,
        value: String?,
        present: Boolean,
        source: String,
    ): AgentToolOutcome = AgentToolOutcome.success(sensitive = true) {
        put("namespace", arguments.namespace.namespace)
        put("key", arguments.key)
        put("user_id", userId)
        put("scope", arguments.namespace.scope)
        put("value", value)
        put("present", present)
        put("source", source)
    }

    /** 工具名与读取来源标记。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "get_setting"

        /** 读取来源：系统设置服务。 */
        const val SOURCE_SYSTEM_SERVICE = "system_service"

        /** 读取来源：设置提供者。 */
        const val SOURCE_SETTINGS_PROVIDER = "settings_provider"
    }
}
