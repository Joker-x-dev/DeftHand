package com.joker.defthand.core.network.di

import android.content.Context
import com.chuckerteam.chucker.api.ChuckerInterceptor
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.joker.defthand.core.network.BuildConfig
import com.joker.defthand.core.network.annotation.ExternalApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit

/**
 * 外部端点网络模块。
 *
 * 为「用户提供地址 + 自带凭据」的第三方端点提供共享客户端与 Retrofit 实例：
 * 用户自建 LLM 接口、订阅更新地址、端侧模型下载地址都走这里。
 *
 * 与业务网络模块的差异只有一点：**不挂 `AuthInterceptor`**。原因是该拦截器会无条件用
 * 本应用 token 覆盖 `Authorization`，而外部端点需要的是用户自己填写的 API Key。
 * 连接池、日志与调试抓包能力两者共用同一套配置思路。
 *
 * 当前实现的存在意义是收敛历史遗留：此前 4 处调用各自 `OkHttpClient.Builder()` 新建客户端，
 * 造成 4 份连接池与各自漂移的超时配置。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
object ExternalNetworkModule {

    /**
     * 外部端点 Retrofit 的占位基地址。
     *
     * 外部端点的地址由用户在运行期提供，所有请求都以 `@Url` 传入完整地址，
     * 因此这里的基地址不参与实际请求，仅用于满足 Retrofit 的构造要求。
     */
    private const val PLACEHOLDER_BASE_URL = "https://localhost/"

    /**
     * 提供外部端点共享客户端。
     *
     * 读取超时给到 30 秒以覆盖配置排查类请求；需要长连接的场景（流式推理、模型下载）
     * 由调用方在构造期通过 `newBuilder()` 单独放宽读取超时，连接池与调度器仍复用本实例。
     *
     * @param loggingInterceptor 日志拦截器
     * @param context 应用上下文
     * @return 外部端点客户端
     * @author Joker.X
     */
    @Provides
    @Singleton
    @ExternalApi
    fun provideExternalOkHttpClient(
        loggingInterceptor: HttpLoggingInterceptor,
        @ApplicationContext context: Context,
    ): OkHttpClient {
        return OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            // 只保留日志与调试抓包，不挂业务鉴权拦截器。
            .addInterceptor(loggingInterceptor)
            .apply {
                if (BuildConfig.HTTP_LOG) {
                    addInterceptor(ChuckerInterceptor.Builder(context).build())
                }
            }
            .retryOnConnectionFailure(true)
            .build()
    }

    /**
     * 提供外部端点 Retrofit 实例。
     *
     * @param okHttpClient 外部端点客户端
     * @param json JSON 序列化实例
     * @return 外部端点 Retrofit 实例
     * @author Joker.X
     */
    @Provides
    @Singleton
    @ExternalApi
    fun provideExternalRetrofit(
        @ExternalApi okHttpClient: OkHttpClient,
        json: Json,
    ): Retrofit {
        val contentType = "application/json".toMediaType()
        return Retrofit.Builder()
            .baseUrl(PLACEHOLDER_BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
    }
}
