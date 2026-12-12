package com.joker.defthand.core.model.request

import kotlinx.serialization.Serializable

/**
 * 方案市场列表请求体。
 *
 * 只包含已上架方案，服务端按 [sort] 决定排序方式，未传时按最新发布排序。
 *
 * @param page 页码
 * @param size 每页大小
 * @param sort 排序参数：`hot` 最热、`download` 下载最多，为空表示最新发布
 * @param category 分类筛选，取字典 marketCategory 的文本，为空表示不限分类
 * @param keyword 搜索关键词，按方案名称模糊匹配，为空表示不筛选
 * @author Joker.X
 */
@Serializable
data class MarketPageRequest(
    val page: Int = 1,
    val size: Int = 20,
    val sort: String? = null,
    val category: String? = null,
    val keyword: String? = null,
)
