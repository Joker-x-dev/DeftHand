package com.joker.defthand.feature.market.api.model

/**
 * 方案市场排序方式。
 *
 * 与服务端约定的排序参数一一对应，未上架或不传排序时按最新发布排序。
 *
 * @param value 接口排序参数，为空表示按最新发布排序
 * @author Joker.X
 */
enum class MarketSort(val value: String?) {
    /** 最新发布。 */
    LATEST(null),

    /** 最热，按收藏与下载综合排序。 */
    HOT("hot"),

    /** 下载最多。 */
    DOWNLOAD("download"),
}
