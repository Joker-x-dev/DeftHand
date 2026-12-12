package com.joker.defthand.core.model.request

import kotlinx.serialization.Serializable

/**
 * 方案收藏切换请求体。
 *
 * @param mode 方案类型值：0 规则、1 录制
 * @param planId 方案 ID
 * @author Joker.X
 */
@Serializable
data class MarketFavoriteRequest(
    val mode: Int,
    val planId: Long,
)
