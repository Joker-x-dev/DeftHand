package com.joker.defthand.core.model.request

import kotlinx.serialization.Serializable

/**
 * 我的收藏列表请求体。
 *
 * @param page 页码
 * @param size 每页大小
 * @param mode 方案类型值：0 规则、1 录制，为空表示不限类型
 * @author Joker.X
 */
@Serializable
data class MarketFavoritePageRequest(
    val page: Int = 1,
    val size: Int = 20,
    val mode: Int? = null,
)
