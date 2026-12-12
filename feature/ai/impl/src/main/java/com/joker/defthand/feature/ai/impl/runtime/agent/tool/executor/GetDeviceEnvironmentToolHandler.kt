package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.json.put

/**
 * 设备环境读取工具执行器。
 *
 * 汇总锁屏、勿扰、响铃模式、自动亮度与旋转、息屏时间、各通道音量以及音频输出与外接显示器状态。
 * 系统不提供或读取失败的环境项返回 null，不猜测默认值。
 *
 * 结果描述用户当前所处环境，标记为敏感。
 *
 * @param facts 设备能力读取接口
 * @author Joker.X
 */
internal class GetDeviceEnvironmentToolHandler(
    private val facts: AgentDeviceFacts,
) : AgentToolHandler<EmptyArguments>(
    name = NAME,
    argumentsSerializer = EmptyArguments.serializer(),
) {

    /**
     * 读取设备环境。
     *
     * @param arguments 空参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: EmptyArguments): AgentToolOutcome {
        val sound = facts.soundState()
        val display = facts.displaySettings()
        return AgentToolOutcome.success(sensitive = true) {
            put("screen_locked", facts.isScreenLocked())
            put("ringer_mode", AgentAudioContract.soundModeName(sound.ringerMode))
            put("zen_mode", sound.zenMode)
            put("audio_output", facts.audioOutputName())
            put("external_display", facts.isExternalDisplayConnected())
            put("auto_brightness", display.autoBrightness)
            put("auto_rotate", display.autoRotate)
            put("screen_timeout_seconds", display.screenTimeoutSeconds)
            put("volumes", androidJsonOf(sound))
        }
    }

    /**
     * 把各通道音量写入 JSON 对象。
     *
     * @param sound 声音状态
     * @return 通道名到档位的 JSON 对象
     * @author Joker.X
     */
    private fun androidJsonOf(sound: AgentSoundState) = kotlinx.serialization.json.buildJsonObject {
        sound.streams.forEach { (stream, volume) ->
            put(stream.stream, volume.level)
        }
    }

    /** 工具名。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "get_device_environment"
    }
}
