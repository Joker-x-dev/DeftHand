package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * set_volume 工具参数。
 *
 * @param stream 音量通道
 * @param percent 目标百分比
 * @param userId 目标 Android 用户，省略表示应用所属用户
 * @author Joker.X
 */
@Serializable
internal data class SetVolumeArguments(
    val stream: AgentVolumeStream,
    val percent: Int,
    @SerialName("user_id")
    val userId: Int? = null,
)

/**
 * 设置音量工具执行器。
 *
 * 百分比按通道的最小与最大档位换算为具体档位后写入音频服务，写入后读回档位比较：
 * 档位一致返回 verified=true，档位不一致返回状态未确认。
 *
 * @param facts 设备能力读取接口
 * @author Joker.X
 */
internal class SetVolumeToolHandler(
    private val facts: AgentDeviceFacts,
) : AgentToolHandler<SetVolumeArguments>(
    name = NAME,
    argumentsSerializer = SetVolumeArguments.serializer(),
) {

    /**
     * 设置音量并读回验证。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: SetVolumeArguments): AgentToolOutcome {
        val userId = AgentDeviceUserScope.resolve(arguments.userId, facts.currentUserId())
            ?: return AgentDeviceUserScope.scopeFailure(arguments.userId)
        if (arguments.percent !in 0..100) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "percent 必须在 0 到 100 之间。",
            )
        }
        val before = facts.soundState().streams[arguments.stream] ?: return stateUnavailable(
            arguments,
            userId,
        )
        val requested = AgentAudioContract.levelForPercent(
            minLevel = before.minLevel,
            maxLevel = before.maxLevel,
            percent = arguments.percent,
        )
        facts.setStreamVolume(arguments.stream, requested)
        val after = facts.soundState().streams[arguments.stream] ?: return stateUnavailable(
            arguments,
            userId,
        )
        if (after.level != requested) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.STATE_CHANGE_UNCONFIRMED,
                message = "音量请求已提交，但读回档位与目标不一致；先重新读取当前音量再决定是否重试。",
            ) {
                put("stream", arguments.stream.stream)
                put("percent", arguments.percent)
                put("requested_level", requested)
                put("before_level", before.level)
                put("after_level", after.level)
                put("min_level", after.minLevel)
                put("max_level", after.maxLevel)
                put("user_id", userId)
                put("verified", false)
            }
        }
        return AgentToolOutcome.success {
            put("stream", arguments.stream.stream)
            put("percent", arguments.percent)
            put("before_level", before.level)
            put("after_level", after.level)
            put("level", after.level)
            put("min_level", after.minLevel)
            put("max_level", after.maxLevel)
            put("user_id", userId)
            put("scope", "device")
            put("verified", true)
        }
    }

    /**
     * 构造通道不可用的失败结果。
     *
     * @param arguments 工具参数
     * @param userId 生效用户
     * @return 失败结果
     * @author Joker.X
     */
    private fun stateUnavailable(
        arguments: SetVolumeArguments,
        userId: Int,
    ): AgentToolOutcome = AgentToolOutcome.failure(
        code = AgentToolErrorCodes.STATE_UNAVAILABLE,
        message = "未执行设置：无法读取该音量通道的当前档位；确认系统音频服务可用后重试。",
    ) {
        put("stream", arguments.stream.stream)
        put("user_id", userId)
    }

    /** 工具名。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "set_volume"
    }
}
