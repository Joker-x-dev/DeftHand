package com.joker.defthand.feature.user.impl.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.joker.defthand.core.navigation.AppPageTransition
import com.joker.defthand.core.ui.component.image.USER_AVATAR_SHARED_KEY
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
    entry<UserRoutes.Profile>(metadata = AppPageTransition.Zoom.metadata(USER_AVATAR_SHARED_KEY)) { key ->
        ProfileRoute(avatarUrl = key.avatarUrl)
    }
    entry<UserRoutes.BindEmail> {
        BindEmailRoute()
    }
    entry<UserRoutes.UpdatePassword> {
        UpdatePasswordRoute()
    }
}
