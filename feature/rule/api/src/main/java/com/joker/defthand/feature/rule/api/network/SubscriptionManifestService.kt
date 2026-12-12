package com.joker.defthand.feature.rule.api.network

import okhttp3.ResponseBody
import retrofit2.http.GET
import retrofit2.http.Streaming
import retrofit2.http.Url

/**
 * 订阅更新接口：按订阅声明的地址拉取远程正文。
 *
 * 更新地址由用户订阅内容提供，因此以 `@Url` 传入完整地址，并使用
 * `core/network/di/ExternalNetworkModule` 提供的外部端点 Retrofit 实例。
 *
 * 正文是 gkd 的 json5 宽松格式，由 `RawSubscription.parse` 自行解析，
 * 因此这里直接返回原始字节流，不经过 JSON 转换器。
 *
 * @author Joker.X
 */
interface SubscriptionManifestService {

    /**
     * 拉取订阅更新正文。
     *
     * @param url 订阅更新地址
     * @return 订阅正文原始响应体
     * @author Joker.X
     */
    @Streaming
    @GET
    suspend fun fetchManifest(@Url url: String): ResponseBody
}
