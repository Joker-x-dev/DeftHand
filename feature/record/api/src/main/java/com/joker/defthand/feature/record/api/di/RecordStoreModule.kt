package com.joker.defthand.feature.record.api.di

import com.joker.defthand.feature.record.api.datastore.RecordMacroStoreDataSource
import com.joker.defthand.feature.record.api.datastore.RecordMacroStoreDataSourceImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * record 模块本地存储数据源绑定。
 *
 * 数据源只在本模块内可见，跨模块访问统一走仓库。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class RecordStoreModule {

    /**
     * 绑定RecordMacro本地存储数据源。
     *
     * @param impl 数据源实现
     * @return 数据源接口
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindRecordMacroStoreDataSource(
        impl: RecordMacroStoreDataSourceImpl,
    ): RecordMacroStoreDataSource
}
