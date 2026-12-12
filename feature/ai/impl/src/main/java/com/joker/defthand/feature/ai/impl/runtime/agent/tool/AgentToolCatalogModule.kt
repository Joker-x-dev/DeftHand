package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolRequirementRegistry
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentProfileCatalog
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
     * @param profiles 子代理档案目录，用于在子代理工具说明中列出可用档案
     * @return 使用默认分区与运行期动态工具的目录组装器
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAgentToolCatalog(
        registry: AgentToolRequirementRegistry,
        dynamicTools: AgentDynamicToolRegistry,
        profiles: SubagentProfileCatalog,
    ): DefaultAgentToolCatalog = DefaultAgentToolCatalog(
        registry = registry,
        // 档案清单随设置页变化，按渲染入口延迟到每次组装时读取。
        sections = DefaultAgentToolCatalog.defaultSections(profiles::describeForModel),
        dynamicTools = dynamicTools,
    )
}
