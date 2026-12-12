package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 查询声音状态工具执行器。
 *
 * 返回响铃模式、勿扰状态与各通道音量档位及百分比，供模型决定是否调整音量或响铃模式。
 *
 * @param facts 设备能力读取接口
 * @author Joker.X
 */
internal class GetSoundStateToolHandler(
    private val facts: AgentDeviceFacts,
) : AgentToolHandler<EmptyArguments>(
    name = NAME,
    argumentsSerializer = EmptyArguments.serializer(),
) {

    /**
     * 查询声音状态。
     *
     * @param arguments 空参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: EmptyArguments): AgentToolOutcome {
        val state = facts.soundState()
        return AgentToolOutcome.success {
            put("ringer_mode", AgentAudioContract.soundModeName(state.ringerMode))
            put("ringer_mode_value", state.ringerMode)
            put(
                "do_not_disturb",
                buildJsonObject {
                    put("zen_mode", state.zenMode)
                    put("enabled", state.zenMode != null && state.zenMode != 0)
                },
            )
            put(
                "streams",
                buildJsonObject {
                    state.streams.forEach { (stream, volume) ->
                        put(
                            stream.stream,
                            buildJsonObject {
                                put("level", volume.level)
                                put("min_level", volume.minLevel)
                                put("max_level", volume.maxLevel)
                                put("percent", AgentAudioContract.percentOf(
                                    minLevel = volume.minLevel,
                                    maxLevel = volume.maxLevel,
                                    level = volume.level,
                                ))
                            },
                        )
                    }
                },
            )
        }
    }

    /** 工具名。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "get_sound_state"
    }
}
