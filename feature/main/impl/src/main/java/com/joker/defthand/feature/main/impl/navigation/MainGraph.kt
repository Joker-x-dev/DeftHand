package com.joker.defthand.feature.main.impl.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.joker.defthand.feature.main.api.navigation.MainRoutes
import com.joker.defthand.feature.main.impl.view.MainRoute

/**
 * 主模块导航图
 *
 * @author Joker.X
 */
fun EntryProviderScope<NavKey>.mainGraph() {
    entry<MainRoutes.Main> {
        MainRoute()
    }
}
