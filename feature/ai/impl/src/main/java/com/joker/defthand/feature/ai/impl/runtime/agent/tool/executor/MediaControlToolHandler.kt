package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * media_control 工具参数。
 *
 * @param action 媒体动作
 * @author Joker.X
 */
@Serializable
internal data class MediaControlArguments(
    val action: AgentMediaAction,
)

/**
 * 媒体控制工具执行器。
 *
 * 媒体按键只送达活动媒体会话，因此先把会话列表当作目标存在性校验：没有活动会话时
 * 按键不会产生任何效果，直接返回失败。有会话时派发按键并再次读取会话列表，
 * 读回仍存在会话才标记 verified=true，并在结果中给出会话状态文本供模型判断。
 *
 * 特权通道不可用时仍可派发按键，但无法读回会话，结果标记 verified=false 并说明原因。
 *
 * @param runner 特权命令执行接口
 * @param facts 设备能力读取接口
 * @author Joker.X
 */
internal class MediaControlToolHandler(
    private val runner: AgentPrivilegeCommandRunner,
    private val facts: AgentDeviceFacts,
) : AgentToolHandler<MediaControlArguments>(
    name = NAME,
    argumentsSerializer = MediaControlArguments.serializer(),
) {

    /**
     * 控制媒体播放。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: MediaControlArguments): AgentToolOutcome {
        val before = readSessions()
        if (before != null && before.isEmpty()) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.ACTION_FAILED,
                message = "没有活动媒体会话，媒体按键不会生效；先打开音频或视频应用再重试。",
            ) {
                put("action", arguments.action.action)
            }
        }
        if (!facts.dispatchMediaKey(arguments.action)) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.ACTION_FAILED,
                message = "系统拒绝派发媒体按键；确认系统音频服务可用后重试。",
            ) {
                put("action", arguments.action.action)
            }
        }
        val after = readSessions()
        val verified = after != null && after.isNotEmpty()
        return AgentToolOutcome.success {
            put("action", arguments.action.action)
            put("dispatched", true)
            put("sessions_before", before?.size)
            put("sessions_after", after?.size)
            put("verified", verified)
            put("session_state_before", buildJsonArray {
                before.orEmpty().forEach { line -> add(line.take(MAX_SESSION_CHARS)) }
            })
            put("session_state_after", buildJsonArray {
                after.orEmpty().forEach { line -> add(line.take(MAX_SESSION_CHARS)) }
            })
            put(
                "note",
                if (verified) {
                    NOTE_VERIFIED
                } else {
                    NOTE_UNVERIFIED
                },
            )
        }
    }

    /**
     * 读取活动媒体会话。
     *
     * @return 会话描述行，通道不可用时为 null
     * @author Joker.X
     */
    private suspend fun readSessions(): List<String>? = when (
        val run = runner.execute(AgentMediaContract.listSessionsCommand, "读取媒体会话")
    ) {
        is AgentCommandRun.Accepted -> AgentMediaContract.parseSessions(run.output)
        is AgentCommandRun.Rejected -> null
    }

    /** 工具名与会话文本约束。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "media_control"

        /** 单个会话描述保留的字符数。 */
        const val MAX_SESSION_CHARS = 200

        /** 已验证说明。 */
        const val NOTE_VERIFIED = "媒体按键已派发，且读回发现活动媒体会话；播放状态是否变化由会话状态文本决定。"

        /** 未验证说明。 */
        const val NOTE_UNVERIFIED =
            "媒体按键已派发，但特权通道不可用，无法读取活动媒体会话；需要确认播放状态时先启动特权通道再重试。"
    }
}
