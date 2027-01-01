package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * set_timer 工具参数。
 *
 * 字段与工具目录 Schema 对应：`duration_seconds` 必填且范围 1 到 86400，
 * `label` 最多 100 字。
 *
 * @param durationSeconds 计时秒数
 * @param label 标签
 * @author Joker.X
 */
@Serializable
internal data class SetTimerArguments(
    @SerialName("duration_seconds") val durationSeconds: Int,
    @SerialName("label") val label: String? = null,
)

/**
 * 创建计时器工具执行器。
 *
 * 时长与标签按工具 Schema 校验，合法请求交给系统时钟应用的标准计时器 Intent，
 * 不维护本地计时器存储。时钟应用缺失、需要打开页面确认与系统拒绝分别返回独立原因码。
 *
 * @param clock 系统时钟应用读写能力
 * @author Joker.X
 */
internal class SetTimerToolHandler(
    private val clock: AgentClockController,
) : AgentToolHandler<SetTimerArguments>(
    name = NAME,
    argumentsSerializer = SetTimerArguments.serializer(),
) {

    /**
     * 执行计时器创建。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: SetTimerArguments): AgentToolOutcome {
        if (arguments.durationSeconds !in MIN_DURATION_SECONDS..MAX_DURATION_SECONDS) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "duration_seconds 必须在 " + MIN_DURATION_SECONDS + " 到 " +
                    MAX_DURATION_SECONDS + " 秒之间。",
            )
        }
        val label = arguments.label?.trim()?.takeIf { value -> value.isNotEmpty() }
        if (label != null && label.length > MAX_LABEL_LENGTH) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "label 最多 " + MAX_LABEL_LENGTH + " 个字符。",
            )
        }
        val spec = AgentTimerSpec(durationSeconds = arguments.durationSeconds, label = label)
        return when (val result = withContext(Dispatchers.IO) { clock.setTimer(spec) }) {
            AgentClockWrite.Accepted -> AgentToolOutcome.success(sensitive = true) {
                put("request", REQUEST_SET_TIMER)
                put("duration_seconds", spec.durationSeconds)
                put("label", spec.label)
                // 系统接收 Intent 不代表时钟应用已经保存记录。
                put("submitted", true)
                put("verified", false)
                put("note", NOTE_ACCEPTED)
            }

            AgentClockWrite.UiFallback -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.CLOCK_UI_FALLBACK,
                message = "系统未接受直接创建计时器，已打开时钟页面；请让用户手动确认时长。",
            ) {
                put("duration_seconds", spec.durationSeconds)
            }

            AgentClockWrite.Unavailable -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.CLOCK_APP_UNAVAILABLE,
                message = "没有可处理创建计时器请求的时钟应用；确认系统时钟应用已启用后重试。",
            )

            AgentClockWrite.Rejected -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.CLOCK_ACTION_REJECTED,
                message = "系统拒绝创建计时器请求；确认时钟应用未被停用后重试。",
            )
        }
    }

    /** 工具名与时长约束。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "set_timer"

        /** 最小时长秒数。 */
        const val MIN_DURATION_SECONDS = 1

        /** 最大时长秒数。 */
        const val MAX_DURATION_SECONDS = 86_400

        /** 标签长度上限。 */
        const val MAX_LABEL_LENGTH = 100

        /** 请求标记。 */
        const val REQUEST_SET_TIMER = "set_timer"

        /** 接受说明。 */
        const val NOTE_ACCEPTED =
            "计时器创建请求已交给系统时钟应用；用 list_active_timers 读取时钟数据确认结果。"
    }
}
