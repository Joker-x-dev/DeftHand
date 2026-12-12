package com.joker.defthand.feature.rule.api.network

import com.joker.defthand.core.network.base.BaseNetworkDataSource
import com.joker.defthand.core.network.exception.HttpFailureException
import com.joker.defthand.feature.rule.api.network.SubscriptionManifestService
import javax.inject.Inject
import retrofit2.HttpException

/**
 * 订阅更新正文数据源实现。
 *
 * @param subscriptionManifestService 订阅更新服务接口
 * @author Joker.X
 */
class SubscriptionManifestNetworkDataSourceImpl @Inject constructor(
    private val subscriptionManifestService: SubscriptionManifestService,
) : BaseNetworkDataSource(), SubscriptionManifestNetworkDataSource {

    override suspend fun fetchManifest(url: String): String =
        runCatching { subscriptionManifestService.fetchManifest(url).string() }
            .getOrElse { throw it.asHttpFailure(url) }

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
