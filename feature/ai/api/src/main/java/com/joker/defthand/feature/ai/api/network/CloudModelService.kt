package com.joker.defthand.feature.ai.api.network

import com.joker.defthand.feature.ai.api.model.CloudModelCatalog
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Url

/**
 * 云端模型接口：用户自建 LLM 接口的模型列表。
 *
 * 地址由用户在运行期填写，因此以 `@Url` 传入完整地址，并使用
 * `core/network/di/ExternalNetworkModule` 提供的外部端点 Retrofit 实例
 * （不带本应用鉴权拦截器，避免覆盖用户自己的 API Key）。
 *
 * @author Joker.X
 */
interface CloudModelService {

    /**
     * 拉取 OpenAI 兼容接口的模型列表。
     *
     * @param url 完整的 `/models` 地址
     * @param authorization 用户填写的 API Key，为空时不附带鉴权头
     * @return 模型列表响应
     * @author Joker.X
     */
    @GET
    suspend fun fetchCatalog(
        @Url url: String,
        @Header("Authorization") authorization: String?,
    ): CloudModelCatalog
}
