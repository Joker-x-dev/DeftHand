package com.joker.defthand.feature.launch.impl.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.joker.defthand.feature.launch.api.navigation.LaunchRoutes
import com.joker.defthand.feature.launch.impl.view.GuideRoute

/**
 * 启动模块导航图
 *
 * @author Joker.X
 */
fun EntryProviderScope<NavKey>.launchGraph() {
    entry<LaunchRoutes.Guide> {
        GuideRoute()
    }
}
