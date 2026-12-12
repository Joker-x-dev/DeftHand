package com.joker.defthand.feature.market.impl.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.joker.defthand.feature.market.api.navigation.MarketRoutes
import com.joker.defthand.feature.market.impl.view.MarketDetailRoute
import com.joker.defthand.feature.market.impl.view.MarketFavoriteRoute
import com.joker.defthand.feature.market.impl.view.MarketMyPublishRoute
import com.joker.defthand.feature.market.impl.view.MarketPublishRoute

import com.joker.defthand.feature.market.impl.view.MarketRoute
import com.joker.defthand.feature.market.impl.view.MarketSearchRoute

/**
 * 方案市场功能域导航图。
 *
 * @author Joker.X
 */
fun EntryProviderScope<NavKey>.marketGraph() {
    entry<MarketRoutes.MarketHome> { navKey ->
        MarketRoute(initialTab = navKey.tab)
    }
    entry<MarketRoutes.MarketPublish> { navKey ->
        MarketPublishRoute(navKey = navKey)
    }
    entry<MarketRoutes.MarketDetail> { navKey ->
        MarketDetailRoute(navKey = navKey)
    }
    entry<MarketRoutes.MarketMyPublish> {
        MarketMyPublishRoute()
    }
    entry<MarketRoutes.MarketSearch> {
        MarketSearchRoute()
    }
    entry<MarketRoutes.MarketFavorite> {
        MarketFavoriteRoute()
    }

}
