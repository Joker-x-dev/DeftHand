package com.joker.defthand.feature.common.impl.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.joker.defthand.feature.common.api.navigation.CommonRoutes
import com.joker.defthand.feature.common.impl.view.AboutRoute
import com.joker.defthand.feature.common.impl.view.ImageViewerRoute
import com.joker.defthand.feature.common.impl.view.LegalDocRoute

/**
 * Common 功能域导航图。
 *
 * @author Joker.X
 */
fun EntryProviderScope<NavKey>.commonGraph() {
    entry<CommonRoutes.About> {
        AboutRoute()
    }
    entry<CommonRoutes.LegalDoc> { navKey ->
        LegalDocRoute(navKey = navKey)
    }
    entry<CommonRoutes.ImageViewer> { navKey ->
        ImageViewerRoute(navKey = navKey)
    }
}
