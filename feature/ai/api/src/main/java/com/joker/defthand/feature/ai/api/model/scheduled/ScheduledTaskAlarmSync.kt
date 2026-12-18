package com.joker.defthand.feature.ai.api.model.scheduled

/**
 * 定时任务闹钟对账入口。
 *
 * 仓库在任务新增、启停、删除与执行结果落库后调用本接口，使系统只保留最近到期的一个唤醒点。
 * 纯函数单元测试可替换为记录调用的假实现。
 */
fun interface ScheduledTaskAlarmSync {
    /** 按当前已启用任务重算并注册最近到期闹钟，无后续触发时取消闹钟。 */
    suspend fun syncNextAlarm(nowMs: Long)

    companion object {
        /** 不对系统闹钟做任何操作的空实现。 */
        val NONE: ScheduledTaskAlarmSync = ScheduledTaskAlarmSync { }
    }
}
