package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.core.network.annotation.ExternalApi
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import okhttp3.OkHttpClient

/**
 * 模型请求专用 HTTP 客户端。
 *
 * 复用外部端点共享客户端的连接池与调度器，只按模型请求的特点放宽读取超时：
 * 流式响应在生成过程中可能长时间没有新字节，默认读取超时会把正常生成误判为超时。
 * 客户端由依赖注入提供，协议实现不自行创建客户端，便于整体替换与测试。
 *
 * @param baseClient 外部端点共享客户端
 * @author Joker.X
 */
@Singleton
internal class AgentHttpClient @Inject constructor(
    @ExternalApi baseClient: OkHttpClient,
) {

    /**
     * 对话请求客户端。
     *
     * 关闭连接失败重试，避免同一请求在服务端已开始生成时被重复执行。
     */
    private val modelClient: OkHttpClient by lazy {
        baseClient.newBuilder()
            .readTimeout(MODEL_READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    /**
     * 上下文压缩请求客户端。
     *
     * 压缩请求是一次性长文本请求，追加整体调用超时，避免连接长时间占用。
     */
    private val compactionClient: OkHttpClient by lazy {
        modelClient.newBuilder()
            .callTimeout(MODEL_READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .build()
    }

    /**
     * 按请求用途选择客户端。
     *
     * @param purpose 请求用途
     * @return 对应用途的客户端
     * @author Joker.X
     */
    fun modelClient(purpose: ProviderRequestPurpose): OkHttpClient =
        if (purpose == ProviderRequestPurpose.COMPACTION) compactionClient else modelClient

    companion object {

        /** 模型请求读取超时毫秒数。 */
        const val MODEL_READ_TIMEOUT_MS = 300_000L
    }
}
