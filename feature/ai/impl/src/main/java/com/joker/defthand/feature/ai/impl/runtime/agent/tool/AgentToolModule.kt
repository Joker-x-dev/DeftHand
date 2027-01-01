package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.impl.state.AgentCapabilitySource
import com.joker.defthand.feature.ai.impl.state.AgentToolCapabilityState
import com.joker.defthand.feature.ai.api.model.agent.AgentToolRequirementRegistry
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 工具权限注册表绑定。
 *
 * 注册表契约位于 api，实现留在 impl；工具目录发布与执行前复核注入同一实例，
 * 保证两处读取到同一份声明。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class AgentToolModule {

    /**
     * 统一运行时与界面查询入口。
     * @param state 工具能力状态
     * @return 实时能力来源
     */
    @Binds
    internal abstract fun bindCapabilitySource(state: AgentToolCapabilityState): AgentCapabilitySource

    /**
     * 绑定工具需求注册表实现。
     *
     * @param impl 工具需求注册表默认实现
     * @return 工具需求注册表契约
     * @author Joker.X
     */
    @Binds
    @Singleton
    internal abstract fun bindAgentToolRequirementRegistry(
        impl: DefaultAgentToolRequirementRegistry,
    ): AgentToolRequirementRegistry
}
