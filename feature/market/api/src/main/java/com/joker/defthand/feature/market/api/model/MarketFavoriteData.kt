package com.joker.defthand.feature.market.api.model

import kotlinx.serialization.Serializable

/**
 * 方案收藏切换结果。
 *
 * 服务端在切换后直接返回最终收藏状态与收藏数，客户端以该结果覆盖本地乐观更新的值。
 *
 * @param favorited 切换后当前用户是否已收藏
 * @param favoriteCount 切换后的收藏数
 * @author Joker.X
 */
@Serializable
data class MarketFavoriteData(
    val favorited: Boolean = false,
    val favoriteCount: Int = 0,
)
