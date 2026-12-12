package com.joker.defthand.core.network.di

import com.joker.defthand.core.network.datasource.goods.GoodsNetworkDataSource
import com.joker.defthand.core.network.datasource.goods.GoodsNetworkDataSourceImpl
import com.joker.defthand.core.network.datasource.dict.DictNetworkDataSource
import com.joker.defthand.core.network.datasource.dict.DictNetworkDataSourceImpl
import com.joker.defthand.core.network.datasource.param.ParamNetworkDataSource
import com.joker.defthand.core.network.datasource.param.ParamNetworkDataSourceImpl
import com.joker.defthand.core.network.datasource.update.UpdateNetworkDataSource
import com.joker.defthand.core.network.datasource.update.UpdateNetworkDataSourceImpl
import com.joker.defthand.core.network.service.DictService
import com.joker.defthand.core.network.service.GoodsService
import com.joker.defthand.core.network.service.ParamService
import com.joker.defthand.core.network.service.UpdateService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 数据源模块，提供所有网络数据源的依赖注入
 * 为Hilt提供各种网络数据源的实例
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
object DataSourceModule {


    /**
     * 提供商品相关网络数据源
     *
     * @param goodsService 商品服务接口
     * @return 商品网络数据源实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideGoodsNetworkDataSource(goodsService: GoodsService): GoodsNetworkDataSource {
        return GoodsNetworkDataSourceImpl(goodsService)
    }






    /**
     * 提供字典网络数据源
     *
     * @param dictService 字典服务接口
     * @return 字典网络数据源实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideDictNetworkDataSource(dictService: DictService): DictNetworkDataSource {
        return DictNetworkDataSourceImpl(dictService)
    }

    /**
     * 提供系统参数网络数据源
     *
     * @param paramService 系统参数服务接口
     * @return 系统参数网络数据源实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideParamNetworkDataSource(
        paramService: ParamService,
    ): ParamNetworkDataSource {
        return ParamNetworkDataSourceImpl(paramService)
    }

    /**
     * 提供应用更新网络数据源
     *
     * @param updateService 应用更新服务接口
     * @return 应用更新网络数据源实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideUpdateNetworkDataSource(
        updateService: UpdateService,
    ): UpdateNetworkDataSource {
        return UpdateNetworkDataSourceImpl(updateService)
    }
}