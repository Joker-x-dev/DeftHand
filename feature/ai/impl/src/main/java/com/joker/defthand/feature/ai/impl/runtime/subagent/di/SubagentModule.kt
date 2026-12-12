package com.joker.defthand.feature.ai.impl.runtime.subagent.di

import com.joker.defthand.feature.ai.api.repository.SubagentProfileRepository
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentExecutor
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentProfileCatalog
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentProfileRepositoryImpl
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentProfileToolHandler
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentRunToolHandler
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 子代理模块装配。
 *
 * 档案仓库契约位于 api 层，实现位于本模块；两个工具执行器在此集中构造，工具执行聚合器只按类型
 * 取值，不在装配入口写档案读写逻辑。
 *
 * 执行器与档案目录以单例装配：两者都不持有单次运行状态，运行期状态由每次派发创建。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal object SubagentToolModule {

    /**
     * 提供子代理派发工具执行器。
     *
     * @param executor 子代理执行器
     * @return 派发工具执行器
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideSubagentRunToolHandler(executor: SubagentExecutor): SubagentRunToolHandler =
        SubagentRunToolHandler(executor)

    /**
     * 提供子代理档案管理工具执行器。
     *
     * @param repository 档案仓库
     * @param catalog 档案目录
     * @return 档案管理工具执行器
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideSubagentProfileToolHandler(
        repository: SubagentProfileRepository,
        catalog: SubagentProfileCatalog,
    ): SubagentProfileToolHandler = SubagentProfileToolHandler(repository, catalog)
}

/**
 * 子代理仓库绑定。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class SubagentModule {

    /**
     * 绑定子代理档案仓库。
     *
     * @param impl 仓库实现
     * @return 仓库契约
     * @author Joker.X
     */
    @Binds
    @Singleton
    internal abstract fun bindSubagentProfileRepository(
        impl: SubagentProfileRepositoryImpl,
    ): SubagentProfileRepository
}
