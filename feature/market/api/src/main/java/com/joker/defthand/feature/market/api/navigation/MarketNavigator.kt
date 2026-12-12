package com.joker.defthand.feature.market.api.navigation

import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.core.navigation.navigate

/**
 * 方案市场功能域导航入口。
 *
 * @author Joker.X
 */
object MarketNavigator {

    /**
     * 打开分享到市场页面。
     *
     * @param mode 方案类型
     * @author Joker.X
     */
    fun toPublish(mode: MarketMode) = navigate(MarketRoutes.MarketPublish(mode = mode.value))

    /**
     * 打开方案详情页面。
     *
     * @param mode 方案类型
     * @param id 方案 ID
     * @author Joker.X
     */
    fun toDetail(mode: MarketMode, id: Long) =
        navigate(MarketRoutes.MarketDetail(mode = mode.value, id = id))

    /**
     * 打开我的发布页面。
     *
     * @author Joker.X
     */
    fun toMyPublish() = navigate(MarketRoutes.MarketMyPublish)

    /**
     * 打开方案市场搜索页面。
     *
     * @author Joker.X
     */
    fun toSearch() = navigate(MarketRoutes.MarketSearch)

    /**
     * 打开我的收藏页面。
     *
     * @author Joker.X
     */
    fun toFavorite() = navigate(MarketRoutes.MarketFavorite)

    /**
     * 打开方案市场主页面。
     *
     * @param tab 初始子标签序号，0 为录制、1 为规则
     * @author Joker.X
     */
    fun toHome(tab: Int = 0) = navigate(MarketRoutes.MarketHome(tab = tab))
}
