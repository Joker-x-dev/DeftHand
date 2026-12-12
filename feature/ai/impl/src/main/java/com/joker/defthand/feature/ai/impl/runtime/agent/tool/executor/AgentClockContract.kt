package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 时间提醒工具共用的描述类型。
 *
 * 写入与读取都面向系统时钟应用，执行器不维护自己的闹钟或计时器存储；Android 侧实现位于
 * [AndroidAgentClockController]，单元测试通过 [AgentClockController] 假实现验证参数与结果映射。
 *
 * @author Joker.X
 */

/**
 * 闹钟重复星期。
 *
 * 取值与工具目录 Schema 的 `repeat_days` 枚举一致。
 *
 * @author Joker.X
 */
@Serializable
internal enum class AgentAlarmDay {

    /** 周一。 */
    @SerialName("mon")
    MONDAY,

    /** 周二。 */
    @SerialName("tue")
    TUESDAY,

    /** 周三。 */
    @SerialName("wed")
    WEDNESDAY,

    /** 周四。 */
    @SerialName("thu")
    THURSDAY,

    /** 周五。 */
    @SerialName("fri")
    FRIDAY,

    /** 周六。 */
    @SerialName("sat")
    SATURDAY,

    /** 周日。 */
    @SerialName("sun")
    SUNDAY,
}

/** 重复星期在工具结果中的取值。 */
internal val AgentAlarmDay.schemaValue: String
    get() = name.lowercase().take(3)

/**
 * 创建闹钟的参数。
 *
 * @param hour 小时，0 到 23
 * @param minute 分钟，0 到 59
 * @param label 闹钟标签，空表示不设置
 * @param repeatDays 重复星期，空表示仅下一次
 * @param vibrate 是否振动
 * @author Joker.X
 */
internal data class AgentAlarmSpec(
    val hour: Int,
    val minute: Int,
    val label: String?,
    val repeatDays: List<AgentAlarmDay>,
    val vibrate: Boolean,
)

/**
 * 创建计时器的参数。
 *
 * @param durationSeconds 计时秒数
 * @param label 计时器标签，空表示不设置
 * @author Joker.X
 */
internal data class AgentTimerSpec(
    val durationSeconds: Int,
    val label: String?,
)

/**
 * 系统时钟应用写入结果。
 *
 * @author Joker.X
 */
internal sealed interface AgentClockWrite {

    /** 系统时钟应用已接受请求。 */
    data object Accepted : AgentClockWrite

    /** 系统没有可处理该请求的时钟应用。 */
    data object Unavailable : AgentClockWrite

    /** 已打开时钟页面，需要用户手动完成创建。 */
    data object UiFallback : AgentClockWrite

    /** 系统拒绝写入请求。 */
    data object Rejected : AgentClockWrite
}

/**
 * 系统时钟应用中的单条闹钟。
 *
 * @param id 时钟应用内的闹钟 ID
 * @param hour 小时
 * @param minute 分钟
 * @param repeatDays 重复星期
 * @param enabled 是否启用
 * @param label 标签
 * @param vibrate 是否振动
 * @author Joker.X
 */
internal data class AgentAlarmEntry(
    val id: Long,
    val hour: Int,
    val minute: Int,
    val repeatDays: List<AgentAlarmDay>,
    val enabled: Boolean,
    val label: String,
    val vibrate: Boolean,
)

/**
 * 系统时钟应用中的单个计时器。
 *
 * @param id 时钟应用内的计时器 ID
 * @param remainingSeconds 剩余秒数
 * @param paused 是否处于暂停状态
 * @param label 标签
 * @author Joker.X
 */
internal data class AgentTimerEntry(
    val id: Long,
    val remainingSeconds: Long,
    val paused: Boolean,
    val label: String,
)

/**
 * 闹钟读取结果。
 *
 * @author Joker.X
 */
internal sealed interface AgentAlarmRead {

    /**
     * 读取成功。
     *
     * @param entries 时钟应用中的全部闹钟
     * @author Joker.X
     */
    data class Data(val entries: List<AgentAlarmEntry>) : AgentAlarmRead

    /** 系统拒绝读取时钟应用数据。 */
    data object PermissionDenied : AgentAlarmRead

    /** 无法读取时钟应用数据。 */
    data object Unavailable : AgentAlarmRead
}

/**
 * 计时器读取结果。
 *
 * @author Joker.X
 */
internal sealed interface AgentTimerRead {

    /**
     * 读取成功。
     *
     * @param entries 时钟应用中的全部计时器
     * @author Joker.X
     */
    data class Data(val entries: List<AgentTimerEntry>) : AgentTimerRead

    /** 系统拒绝读取时钟应用数据。 */
    data object PermissionDenied : AgentTimerRead

    /** 无法读取时钟应用数据。 */
    data object Unavailable : AgentTimerRead
}

/**
 * 系统时钟应用的写入与读取能力。
 *
 * 写入通过标准时钟 Intent 提交，读取查询时钟应用暴露的数据；所有系统调用失败都转换为结果分支，
 * 不向调用方抛出异常。闹钟标签与查询结果不写入日志。
 *
 * @author Joker.X
 */
internal interface AgentClockController {

    /**
     * 创建闹钟。
     *
     * @param spec 闹钟参数
     * @return 写入结果
     * @author Joker.X
     */
    suspend fun setAlarm(spec: AgentAlarmSpec): AgentClockWrite

    /**
     * 创建计时器。
     *
     * @param spec 计时器参数
     * @return 写入结果
     * @author Joker.X
     */
    suspend fun setTimer(spec: AgentTimerSpec): AgentClockWrite

    /**
     * 读取时钟应用中的闹钟。
     *
     * @return 读取结果
     * @author Joker.X
     */
    suspend fun readAlarms(): AgentAlarmRead

    /**
     * 读取时钟应用中的计时器。
     *
     * @return 读取结果
     * @author Joker.X
     */
    suspend fun readTimers(): AgentTimerRead
}
