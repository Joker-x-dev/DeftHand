package com.joker.defthand.feature.rule.api.network

/**
 * 订阅更新正文数据源。
 *
 * 负责按订阅声明的地址拉取远程正文，并把传输失败统一为外部端点异常。
 *
 * @author Joker.X
 */
interface SubscriptionManifestNetworkDataSource {

    /**
     * 拉取订阅更新正文。
     *
     * @param url 订阅更新地址
     * @return 订阅正文文本
     * @author Joker.X
     */
    suspend fun fetchManifest(url: String): String
}
