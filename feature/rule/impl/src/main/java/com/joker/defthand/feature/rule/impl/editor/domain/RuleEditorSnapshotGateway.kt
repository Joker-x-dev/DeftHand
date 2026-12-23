package com.joker.defthand.feature.rule.impl.editor.domain

import com.joker.defthand.feature.rule.api.model.RuleSnapshotRow
import com.joker.defthand.feature.rule.api.repository.RuleSnapshotRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

/**
 * 规则编辑页依赖的快照能力。
 *
 * 规则编辑页只需要观察快照列表与采集当前页面快照，抽出接口便于单元测试替换实现。
 *
 * @author Joker.X
 */
internal interface RuleEditorSnapshotGateway {
    /**
     * 观察全部快照。
     *
     * @return 快照列表 Flow，按时间倒序
     */
    fun observeSnapshots(): Flow<List<RuleSnapshotRow>>

    /**
     * 采集当前页面快照。
     *
     * @return 是否采集成功
     */
    suspend fun capture(): Boolean
}

/**
 * 基于 [RuleSnapshotRepository] 的快照能力实现。
 *
 * @param repository 快照仓库
 * @author Joker.X
 */
@Singleton
internal class RuleEditorSnapshotGatewayImpl @Inject constructor(
    private val repository: RuleSnapshotRepository,
) : RuleEditorSnapshotGateway {
    /** 委托快照仓库观察快照列表。 */
    override fun observeSnapshots(): Flow<List<RuleSnapshotRow>> = repository.observeSnapshots()

    /** 委托快照仓库采集当前页面快照。 */
    override suspend fun capture(): Boolean = repository.capture()
}

/**
 * 规则编辑页快照能力绑定模块。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class RuleEditorSnapshotModule {
    /**
     * 绑定快照能力实现。
     *
     * @param impl 快照能力实现
     * @return 快照能力接口
     */
    @Binds
    abstract fun bindRuleEditorSnapshotGateway(impl: RuleEditorSnapshotGatewayImpl): RuleEditorSnapshotGateway
}
