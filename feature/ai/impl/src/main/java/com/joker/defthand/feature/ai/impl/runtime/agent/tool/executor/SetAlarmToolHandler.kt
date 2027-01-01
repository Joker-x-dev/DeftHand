package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * set_alarm 工具参数。
 *
 * 字段与工具目录 Schema 对应：`hour`、`minute` 必填，`label` 最多 100 字，
 * `repeat_days` 最多 7 个不重复星期，`vibrate` 默认 true。
 *
 * @param hour 小时
 * @param minute 分钟
 * @param label 标签
 * @param repeatDays 重复星期
 * @param vibrate 是否振动
 * @author Joker.X
 */
@Serializable
internal data class SetAlarmArguments(
    @SerialName("hour") val hour: Int,
    @SerialName("minute") val minute: Int,
    @SerialName("label") val label: String? = null,
    @SerialName("repeat_days") val repeatDays: List<AgentAlarmDay> = emptyList(),
    @SerialName("vibrate") val vibrate: Boolean = true,
)

/**
 * 创建闹钟工具执行器。
 *
 * 参数按工具 Schema 的取值与长度约束校验，非法值直接拒绝；合法请求交给系统时钟应用的
 * 标准闹钟 Intent，不维护本地闹钟存储。时钟应用缺失、需要打开页面确认与系统拒绝分别返回
 * 独立原因码，不把「页面已打开」当成「闹钟已创建」。
 *
 * @param clock 系统时钟应用读写能力
 * @author Joker.X
 */
internal class SetAlarmToolHandler(
    private val clock: AgentClockController,
) : AgentToolHandler<SetAlarmArguments>(
    name = NAME,
    argumentsSerializer = SetAlarmArguments.serializer(),
) {

    /**
     * 执行闹钟创建。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: SetAlarmArguments): AgentToolOutcome {
        if (arguments.hour !in 0..MAX_HOUR) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "hour 必须在 0 到 23 之间。",
            )
        }
        if (arguments.minute !in 0..MAX_MINUTE) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "minute 必须在 0 到 59 之间。",
            )
        }
        val label = arguments.label?.trim()?.takeIf { value -> value.isNotEmpty() }
        if (label != null && label.length > MAX_LABEL_LENGTH) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "label 最多 " + MAX_LABEL_LENGTH + " 个字符。",
            )
        }
        if (arguments.repeatDays.distinct().size != arguments.repeatDays.size) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "repeat_days 不能包含重复星期。",
            )
        }
        val repeatDays = arguments.repeatDays
        val spec = AgentAlarmSpec(
            hour = arguments.hour,
            minute = arguments.minute,
            label = label,
            repeatDays = repeatDays,
            vibrate = arguments.vibrate,
        )
        return when (val result = withContext(Dispatchers.IO) { clock.setAlarm(spec) }) {
            AgentClockWrite.Accepted -> AgentToolOutcome.success(sensitive = true) {
                put("request", REQUEST_SET_ALARM)
                put("hour", spec.hour)
                put("minute", spec.minute)
                put("label", spec.label)
                put(
                    "repeat_days",
                    buildJsonArray { repeatDays.forEach { day -> add(day.schemaValue) } },
                )
                put("vibrate", spec.vibrate)
                // 系统接收 Intent 不代表时钟应用已经保存记录。
                put("submitted", true)
                put("verified", false)
                put("note", NOTE_ACCEPTED)
            }

            AgentClockWrite.UiFallback -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.CLOCK_UI_FALLBACK,
                message = "系统未接受直接创建闹钟，已打开时钟页面；请让用户手动确认时间与重复规则。",
            ) {
                put("hour", spec.hour)
                put("minute", spec.minute)
            }

            AgentClockWrite.Unavailable -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.CLOCK_APP_UNAVAILABLE,
                message = "没有可处理创建闹钟请求的时钟应用；确认系统时钟应用已启用后重试。",
            )

            AgentClockWrite.Rejected -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.CLOCK_ACTION_REJECTED,
                message = "系统拒绝创建闹钟请求；确认时钟应用未被停用后重试。",
            )
        }
    }

    /** 工具名与参数约束。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "set_alarm"

        /** 最大小时数。 */
        const val MAX_HOUR = 23

        /** 最大分钟数。 */
        const val MAX_MINUTE = 59

        /** 标签长度上限。 */
        const val MAX_LABEL_LENGTH = 100

        /** 请求标记。 */
        const val REQUEST_SET_ALARM = "set_alarm"

        /** 接受说明。 */
        const val NOTE_ACCEPTED =
            "闹钟创建请求已交给系统时钟应用；用 list_alarms 读取时钟数据确认结果。"
    }
}
