package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolRequirementRegistry
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 工具目录组装器装配。
 *
 * 目录组装器本身无状态，装配结果由需求注册表、默认分区与动态工具注册表决定；集中在此声明避免调用点
 * 各自拼装分区，新增分区只修改 [DefaultAgentToolCatalog.defaultSections]。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal object AgentToolCatalogModule {

    /**
     * 提供工具目录组装器。
     *
     * @param registry 工具需求注册表
     * @param dynamicTools 动态工具注册表，提供运行期登记的外部工具
     * @return 使用默认分区与运行期动态工具的目录组装器
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAgentToolCatalog(
        registry: AgentToolRequirementRegistry,
        dynamicTools: AgentDynamicToolRegistry,
    ): DefaultAgentToolCatalog = DefaultAgentToolCatalog(
        registry = registry,
        sections = DefaultAgentToolCatalog.defaultSections(),
        dynamicTools = dynamicTools,
    )
}
