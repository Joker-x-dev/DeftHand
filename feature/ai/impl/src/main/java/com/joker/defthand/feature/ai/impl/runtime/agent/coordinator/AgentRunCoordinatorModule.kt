package com.joker.defthand.feature.ai.impl.runtime.agent.coordinator

import com.joker.defthand.feature.ai.impl.runtime.agent.loop.AgentLoop
import com.joker.defthand.feature.ai.impl.runtime.display.AndroidAiDisplayGateway
import com.joker.defthand.feature.ai.impl.runtime.display.AiDisplayGateway
import com.joker.defthand.feature.ai.impl.runtime.display.AiRunScreenSession
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Agent 运行协调装配。
 *
 * 把 Agent 主循环装配为运行事件流入口，使协调器不直接依赖循环的构造依赖；主循环本身不持有运行期
 * 状态，装配为单例即可反复启动运行。
 *
 * 同时提供 [AgentRunOverlayBridge]，为覆盖层（光圈、灵动岛、小窗）统一接入新引擎快照。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal object AgentRunCoordinatorModule {

    /**
     * 提供运行事件流入口。
     *
     * @param agentLoop Agent 主循环
     * @return 以主循环支撑的事件流入口
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAgentRunStream(agentLoop: AgentLoop): AgentRunStream = AgentRunStream { request ->
        agentLoop.run(request)
    }

    /**
     * 提供虚拟屏建屏通道。
     *
     * 运行期屏幕会话只依赖该接口解析目标屏，单元测试可替换为假实现验证建屏时机。
     *
     * @return 转发到真实虚拟屏与小窗服务的建屏通道
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAiDisplayGateway(): AiDisplayGateway = AndroidAiDisplayGateway

    /**
     * 提供覆盖层用运行快照桥梁。
     *
     * 覆盖层通过 [AgentRunOverlayBridge.state] 订阅新引擎运行状态，
     * 无需感知 [AgentRunCoordinator] 内部结构。
     *
     * @param coordinator Agent 运行协调器
     * @param screen 本轮屏幕目标会话
     * @return 覆盖层快照桥梁
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAgentRunOverlayBridge(
        coordinator: AgentRunCoordinator,
        screen: AiRunScreenSession,
    ): AgentRunOverlayBridge = AgentRunOverlayBridge(coordinator, screen)
}