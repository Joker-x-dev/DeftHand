package com.joker.defthand.bootstrap

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 启动引导器聚合模块。
 *
 * 以列表形式提供引导器，保证执行顺序与依赖方向一致：
 * 平台基础 → 网络入口 → 状态水合 → 规则运行时 → 悬浮窗 → 录制 → AI → 定时任务。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal object BootstrapModule {

    /**
     * 提供按序执行的引导器列表。
     *
     * @param platform 平台基础引导器
     * @param network 网络与会话入口引导器
     * @param session 全局状态水合引导器
     * @param rule 规则运行时引导器
     * @param overlay 悬浮窗与常驻通知引导器
     * @param record 录制模块引导器
     * @param ai AI 模块引导器
     * @param voiceControl 语音操控模块引导器
     * @param scheduledTasks 定时任务模块引导器
     * @return 启动引导器列表
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideBootstrappers(
        platform: PlatformBootstrapper,
        network: NetworkBootstrapper,
        session: SessionBootstrapper,
        rule: RuleBootstrapper,
        overlay: OverlayBootstrapper,
        record: RecordBootstrapper,
        ai: AiBootstrapper,
        voiceControl: VoiceControlBootstrapper,
        scheduledTasks: ScheduledTaskAppBootstrapper,
    ): List<AppBootstrapper> = listOf(platform, network, session, rule, overlay, record, ai, voiceControl, scheduledTasks)
}
