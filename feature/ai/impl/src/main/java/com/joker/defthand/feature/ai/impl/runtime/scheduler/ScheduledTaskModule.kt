package com.joker.defthand.feature.ai.impl.runtime.scheduler

import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskAlarmSync
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 定时任务运行装配。
 *
 * 绑定运行编排所需的平台实现、通知实现与归档会话实现，使运行编排只依赖抽象接口。
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class ScheduledTaskModule {

    /** 绑定唯一主闹钟调度器。 */
    @Binds
    @Singleton
    abstract fun bindAlarmSync(impl: ScheduledTaskAlarmScheduler): ScheduledTaskAlarmSync

    /** 绑定模型执行实现。 */
    @Binds
    @Singleton
    abstract fun bindEngine(impl: ScheduledTaskAgentEngine): ScheduledTaskEngine

    /** 绑定结果通知实现。 */
    @Binds
    @Singleton
    abstract fun bindNotifier(impl: AndroidScheduledTaskNotifier): ScheduledTaskNotifier

    /** 绑定平台副作用实现。 */
    @Binds
    @Singleton
    abstract fun bindPlatformEffects(impl: AndroidScheduledTaskPlatformEffects): ScheduledTaskPlatformEffects

    /** 绑定归档会话实现。 */
    @Binds
    @Singleton
    abstract fun bindArchive(impl: ScheduledTaskConversationArchive): ScheduledTaskArchive
}
