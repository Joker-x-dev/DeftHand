package com.joker.defthand.feature.user.impl.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.joker.defthand.feature.user.api.navigation.UserRoutes
import com.joker.defthand.feature.user.impl.view.BindEmailRoute
import com.joker.defthand.feature.user.impl.view.ProfileRoute
import com.joker.defthand.feature.user.impl.view.UpdatePasswordRoute

/**
 * 用户模块导航图
 *
 * @author Joker.X
 */
fun EntryProviderScope<NavKey>.userGraph() {
    entry<UserRoutes.Profile> { key ->
        ProfileRoute(avatarUrl = key.avatarUrl)
    }
    entry<UserRoutes.BindEmail> {
        BindEmailRoute()
    }
    entry<UserRoutes.UpdatePassword> {
        UpdatePasswordRoute()
    }
}
