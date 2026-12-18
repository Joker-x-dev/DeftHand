package com.joker.defthand.bootstrap

import android.app.Application
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskBootstrapper
import javax.inject.Inject

/**
 * 定时任务模块引导器。
 *
 * 应用启动时创建定时任务通知渠道，并在后台对账上次进程残留的运行状态与唯一主闹钟。
 *
 * @param bootstrapper 定时任务模块初始化入口
 */
class ScheduledTaskAppBootstrapper @Inject constructor(
    private val bootstrapper: ScheduledTaskBootstrapper,
) : AppBootstrapper {

    /**
     * 执行定时任务模块初始化。
     *
     * @param application 应用实例
     */
    override fun boot(application: Application) {
        bootstrapper.initialize(application)
    }
}
