package com.joker.defthand.feature.ai.impl.di

import com.joker.defthand.core.network.annotation.ExternalApi
import com.joker.defthand.feature.ai.api.repository.McpServerRepository
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpHttpTransport
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.OkHttpMcpHttpTransport
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthClient
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthHttp
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.OkHttpMcpOAuthHttp
import com.joker.defthand.feature.ai.impl.runtime.mcp.registration.McpToolRegistrar
import com.joker.defthand.feature.ai.api.repository.McpServerRepositoryImpl
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentDynamicToolRegistry
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import okhttp3.OkHttpClient

/**
 * MCP 模块装配。
 *
 * 传输层单独构造 OkHttp 客户端：连接池与调度器复用外部端点客户端，但**不继承**其拦截器链。
 * 外部端点客户端在调试构建中挂载请求体日志与抓包拦截器，MCP 请求携带用户填写的 Bearer Token，
 * 复用同一拦截器链会把凭据写入日志与抓包记录，因此这里重新构建客户端而不是 newBuilder 复制。
 *
 * 关闭连接失败重试，避免远程工具调用在服务端已执行后被重复提交。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal object McpNetworkModule {

    /** 连接超时秒数。 */
    private const val CONNECT_TIMEOUT_SECONDS = 15L

    /** 写入超时秒数。 */
    private const val WRITE_TIMEOUT_SECONDS = 30L

    /** 读取超时秒数，远端工具调用可能较慢。 */
    private const val READ_TIMEOUT_SECONDS = 60L

    /**
     * 提供 MCP HTTP 传输层。
     *
     * @param baseClient 外部端点共享客户端，仅复用其连接池与调度器
     * @return OkHttp 传输实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideMcpHttpTransport(@ExternalApi baseClient: OkHttpClient): McpHttpTransport {
        val client = OkHttpClient.Builder()
            .connectionPool(baseClient.connectionPool)
            .dispatcher(baseClient.dispatcher)
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
        return OkHttpMcpHttpTransport(client)
    }

    /**
     * 提供 OAuth 流程 HTTP 实现。
     *
     * 独立客户端禁止重定向与自动重试，响应正文有大小上限，避免授权码或令牌被带到其他主机。
     *
     * @param baseClient 外部端点共享客户端，仅复用其连接池与调度器
     * @return OAuth HTTP 实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideMcpOAuthHttp(@ExternalApi baseClient: OkHttpClient): McpOAuthHttp {
        val client = OkHttpClient.Builder()
            .connectionPool(baseClient.connectionPool)
            .dispatcher(baseClient.dispatcher)
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .build()
        return OkHttpMcpOAuthHttp(client)
    }

    /**
     * 提供 OAuth 客户端。
     *
     * @param http OAuth 流程 HTTP 实现
     * @return OAuth 2.1 客户端
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideMcpOAuthClient(http: McpOAuthHttp): McpOAuthClient = McpOAuthClient(http)

    /**
     * 提供远端工具登记器。
     *
     * @param dynamicTools 动态工具注册表
     * @return 使用默认命名的登记器
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideMcpToolRegistrar(dynamicTools: AgentDynamicToolRegistry): McpToolRegistrar =
        McpToolRegistrar(dynamicTools)
}

/**
 * MCP 仓库绑定。
 *
 * 契约位于 api 层，实现位于 impl 层，绑定位于 impl。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class McpModule {

    /**
     * 绑定 MCP 服务器配置仓库。
     *
     * @param impl 仓库实现
     * @return 仓库契约
     * @author Joker.X
     */
    @Binds
    @Singleton
    internal abstract fun bindMcpServerRepository(impl: McpServerRepositoryImpl): McpServerRepository
}
