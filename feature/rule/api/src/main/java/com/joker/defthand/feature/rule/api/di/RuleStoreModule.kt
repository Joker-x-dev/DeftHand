package com.joker.defthand.feature.rule.api.di

import com.joker.defthand.feature.rule.api.database.RuleLogDataSource
import com.joker.defthand.feature.rule.api.database.RuleLogDataSourceImpl
import com.joker.defthand.feature.rule.api.database.RuleSnapshotDataSource
import com.joker.defthand.feature.rule.api.database.RuleSubsConfigStore
import com.joker.defthand.feature.rule.api.database.RuleSubsConfigStoreImpl
import com.joker.defthand.feature.rule.api.database.RuleSnapshotDataSourceImpl
import com.joker.defthand.feature.rule.api.database.SubscriptionIndexDataSource
import com.joker.defthand.feature.rule.api.database.SubscriptionIndexDataSourceImpl
import com.joker.defthand.feature.rule.api.datastore.RuleSettingsStoreDataSource
import com.joker.defthand.feature.rule.api.datastore.RuleSettingsStoreDataSourceImpl
import com.joker.defthand.feature.rule.api.file.SubscriptionFileDataSource
import com.joker.defthand.feature.rule.api.file.SubscriptionFileDataSourceImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 规则模块本地存储数据源绑定。
 *
 * 数据源只在本模块内可见，跨模块访问统一走仓库。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class RuleStoreModule {

    /**
     * 绑定规则设置数据源。
     *
     * @param impl 规则设置数据源实现
     * @return 规则设置数据源接口
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindRuleSettingsStoreDataSource(
        impl: RuleSettingsStoreDataSourceImpl,
    ): RuleSettingsStoreDataSource

    /**
     * 绑定规则快照数据源。
     *
     * @param impl 快照数据源实现
     * @return 快照数据源接口
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindRuleSnapshotDataSource(
        impl: RuleSnapshotDataSourceImpl,
    ): RuleSnapshotDataSource

    /**
     * 绑定订阅文件数据源。
     *
     * @param impl 订阅文件数据源实现
     * @return 订阅文件数据源接口
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindSubscriptionFileDataSource(
        impl: SubscriptionFileDataSourceImpl,
    ): SubscriptionFileDataSource

    /**
     * 绑定订阅索引数据源。
     *
     * @param impl 订阅索引数据源实现
     * @return 订阅索引数据源接口
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindSubscriptionIndexDataSource(
        impl: SubscriptionIndexDataSourceImpl,
    ): SubscriptionIndexDataSource

    /**
     * 绑定订阅配置聚合数据源。
     *
     * @param impl 订阅配置数据源实现
     * @return 订阅配置数据源接口
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindRuleSubsConfigStore(impl: RuleSubsConfigStoreImpl): RuleSubsConfigStore

    /**
     * 绑定规则记录数据源。
     *
     * @param impl 规则记录数据源实现
     * @return 规则记录数据源接口
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindRuleLogDataSource(impl: RuleLogDataSourceImpl): RuleLogDataSource
}
