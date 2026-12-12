package com.joker.defthand.feature.market.api.util

import com.joker.defthand.core.network.BuildConfig

/**
 * 市场订阅正文来源地址。
 *
 * 市场规则方案下载后以订阅形式落库，正文地址同时作为订阅来源与版本检查地址：
 * 该接口免登录，单订阅更新直接复用同一条地址即可拉取最新正文。
 *
 * @author Joker.X
 */
object MarketSubscriptionSource {

    /**
     * 拼接方案对应的订阅正文地址。
     *
     * @param planId 方案 ID
     * @return 订阅正文地址
     * @author Joker.X
     */
    fun updateUrl(planId: Long): String = "${BuildConfig.BASE_URL}market/rule/raw?id=$planId"
}
