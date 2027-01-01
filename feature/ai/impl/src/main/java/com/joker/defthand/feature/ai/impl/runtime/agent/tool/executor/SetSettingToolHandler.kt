package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * set_setting 工具参数。
 *
 * @param namespace 设置命名空间
 * @param key 设置键
 * @param value 目标值
 * @param userId 目标 Android 用户，省略表示应用所属用户
 * @author Joker.X
 */
@Serializable
internal data class SetSettingArguments(
    val namespace: AgentSettingNamespace,
    val key: String,
    val value: String,
    @SerialName("user_id")
    val userId: Int? = null,
)

/**
 * 修改系统设置工具执行器。
 *
 * 写入前校验键格式与受保护键，写入后按同一命名空间读回：命令退出码只表示请求被接受，
 * 只有读回值与目标值一致才返回 verified=true；读回不一致返回状态未确认，
 * 读不到则返回状态不可用，两者都不允许模型按成功继续。
 *
 * 设置值可能包含隐私内容，参数与结果都标记为敏感。
 *
 * @param runner 特权命令执行接口
 * @param facts 设备能力读取接口
 * @author Joker.X
 */
internal class SetSettingToolHandler(
    private val runner: AgentPrivilegeCommandRunner,
    private val facts: AgentDeviceFacts,
) : AgentToolHandler<SetSettingArguments>(
    name = NAME,
    argumentsSerializer = SetSettingArguments.serializer(),
) {

    /**
     * 校验操作参数，拦截无效授权请求。
     * @param arguments 已解码参数
     * @return 参数错误或空引用
     */
    override fun invalidOperation(arguments: SetSettingArguments): AgentToolOutcome? {
        AgentSettingContract.writeRejectionReason(arguments.key)?.let { reason ->
            return AgentToolOutcome.failure(AgentToolErrorCodes.INVALID_ARGUMENTS, reason)
        }
        AgentSettingContract.valueRejectionReason(arguments.value)?.let { reason ->
            return AgentToolOutcome.failure(AgentToolErrorCodes.INVALID_ARGUMENTS, reason)
        }
        return null
    }

    /**
     * 修改设置并读回验证。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: SetSettingArguments): AgentToolOutcome {
        val userId = AgentDeviceUserScope.resolve(arguments.userId, facts.currentUserId())
            ?: return AgentDeviceUserScope.scopeFailure(arguments.userId)
        val readCommand = AgentSettingContract.readCommand(arguments.namespace, arguments.key, userId)
        val beforeRun = runner.execute(readCommand, "读取设置")
        if (beforeRun is AgentCommandRun.Rejected) return beforeRun.outcome
        val beforeValue = AgentSettingContract.parseValue(
            (beforeRun as AgentCommandRun.Accepted).output,
        )
        val write = runner.execute(
            AgentSettingContract.writeCommand(
                namespace = arguments.namespace,
                key = arguments.key,
                value = arguments.value,
                userId = userId,
            ),
            "修改设置",
        )
        if (write is AgentCommandRun.Rejected) return write.outcome
        val afterRun = runner.execute(readCommand, "读取设置")
        if (afterRun is AgentCommandRun.Rejected) return afterRun.outcome
        val afterValue = AgentSettingContract.parseValue(
            (afterRun as AgentCommandRun.Accepted).output,
        )
        val verified = afterValue == arguments.value
        if (!verified) {
            return unconfirmed(
                arguments = arguments,
                userId = userId,
                before = beforeValue,
                after = afterValue,
            )
        }
        return AgentToolOutcome.success(sensitive = true) {
            put("namespace", arguments.namespace.namespace)
            put("key", arguments.key)
            put("user_id", userId)
            put("scope", arguments.namespace.scope)
            put("before", beforeValue)
            put("after", afterValue)
            put("verified", true)
            put("changed", beforeValue != afterValue)
        }
    }

    /**
     * 构造状态未确认结果。
     *
     * @param arguments 工具参数
     * @param userId 生效用户
     * @param before 写入前取值
     * @param after 写入后取值
     * @return 失败结果
     * @author Joker.X
     */
    private fun unconfirmed(
        arguments: SetSettingArguments,
        userId: Int,
        before: String?,
        after: String?,
    ): AgentToolOutcome = AgentToolOutcome.failure(
        code = AgentToolErrorCodes.STATE_CHANGE_UNCONFIRMED,
        message = "写入请求已被接受，但读回值与目标值不一致；先重新读取当前值再决定是否重试。",
    ) {
        put("namespace", arguments.namespace.namespace)
        put("key", arguments.key)
        put("user_id", userId)
        put("scope", arguments.namespace.scope)
        put("before", before)
        put("after", after)
        put("expected", arguments.value)
        put("verified", false)
    }

    /** 工具名。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "set_setting"
    }
}
