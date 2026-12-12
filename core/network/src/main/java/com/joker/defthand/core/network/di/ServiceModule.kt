package com.joker.defthand.core.network.di

import com.joker.defthand.core.network.annotation.ExternalApi
import com.joker.defthand.core.network.service.DictService
import com.joker.defthand.core.network.service.GoodsService
import com.joker.defthand.core.network.service.ParamService
import com.joker.defthand.core.network.service.UpdateService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import retrofit2.Retrofit

/**
 * 服务模块，提供所有网络服务接口的依赖注入
 * 为Hilt提供各种网络服务接口的实例
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
object ServiceModule {

    /**
     * 提供商品相关服务接口
     *
     * @param retrofit Retrofit实例
     * @return 商品服务接口实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideGoodsService(retrofit: Retrofit): GoodsService {
        return retrofit.create(GoodsService::class.java)
    }



    /**
     * 提供字典服务接口
     *
     * @param retrofit Retrofit 实例
     * @return 字典服务接口实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideDictService(retrofit: Retrofit): DictService {
        return retrofit.create(DictService::class.java)
    }

    /**
     * 提供系统参数服务接口
     *
     * @param retrofit Retrofit 实例
     * @return 系统参数服务接口实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideParamService(retrofit: Retrofit): ParamService {
        return retrofit.create(ParamService::class.java)
    }

    /**
     * 提供应用更新服务接口
     *
     * @param retrofit Retrofit 实例
     * @return 应用更新服务接口实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideUpdateService(retrofit: Retrofit): UpdateService {
        return retrofit.create(UpdateService::class.java)
    }
}