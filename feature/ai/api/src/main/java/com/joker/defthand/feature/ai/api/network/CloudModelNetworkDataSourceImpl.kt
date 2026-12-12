package com.joker.defthand.feature.ai.api.network

import com.joker.defthand.core.network.base.BaseNetworkDataSource
import com.joker.defthand.core.network.exception.HttpFailureException
import javax.inject.Inject
import retrofit2.HttpException

/**
 * 云端模型接口数据源实现。
 *
 * 负责 OpenAI 兼容协议的地址归一化，并把 Retrofit 的 [HttpException] 统一转换为
 * [HttpFailureException]，使外部端点的失败类型与 OkHttp 路径保持一致。
 *
 * @param cloudModelService 云端模型服务接口
 * @author Joker.X
 */
class CloudModelNetworkDataSourceImpl @Inject constructor(
    private val cloudModelService: CloudModelService,
) : BaseNetworkDataSource(), CloudModelNetworkDataSource {

    override suspend fun fetchModelIds(baseUrl: String, apiKey: String): List<String> {
        val url = modelsEndpoint(baseUrl)
        val authorization = apiKey.takeIf { it.isNotBlank() }?.let { "Bearer $it" }
        return runCatching { cloudModelService.fetchCatalog(url, authorization) }
            .map { catalog -> catalog.data.map { it.id }.filter { it.isNotBlank() } }
            .getOrElse { throw it.asHttpFailure(url) }
    }

    /**
     * 归一化模型列表地址。
     *
     * 用户可能只填域名、填到 `/v1`，或直接填到 `/models`，三种写法都要能落到最终端点。
     *
     * @param baseUrl 用户填写的接口地址
     * @return 完整的 `/models` 地址
     * @author Joker.X
     */
    private fun modelsEndpoint(baseUrl: String): String {
        val trimmed = baseUrl.trim().trimEnd('/')
        return when {
            trimmed.endsWith("/models") -> trimmed
            trimmed.endsWith("/v1") -> "$trimmed/models"
            else -> "$trimmed/v1/models"
        }
    }

    /**
     * 把 Retrofit 的 HTTP 异常转换为统一的外部端点失败类型。
     *
     * @param url 请求地址
     * @return 统一的外部端点失败异常；非 HTTP 异常原样返回
     * @author Joker.X
     */
    private fun Throwable.asHttpFailure(url: String): Throwable = when (this) {
        is HttpException -> HttpFailureException(code(), url, this)
        else -> this
    }
}
