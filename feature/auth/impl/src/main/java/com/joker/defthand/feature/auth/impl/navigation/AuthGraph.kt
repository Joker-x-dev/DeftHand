package com.joker.defthand.feature.auth.impl.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.joker.defthand.feature.auth.api.navigation.AuthRoutes
import com.joker.defthand.feature.auth.impl.view.AccountLoginRoute
import com.joker.defthand.feature.auth.impl.view.LoginRoute
import com.joker.defthand.feature.auth.impl.view.RegisterRoute
import com.joker.defthand.feature.auth.impl.view.ResetPasswordRoute
import com.joker.defthand.feature.auth.impl.view.SmsLoginRoute

/**
 * 认证模块导航图
 *
 * @author Joker.X
 */
fun EntryProviderScope<NavKey>.authGraph() {
    entry<AuthRoutes.Login> {
        LoginRoute()
    }
    entry<AuthRoutes.AccountLogin> {
        AccountLoginRoute()
    }
    entry<AuthRoutes.SmsLogin> {
        SmsLoginRoute()
    }
    entry<AuthRoutes.Register> {
        RegisterRoute()
    }
    entry<AuthRoutes.ResetPassword> {
        ResetPasswordRoute()
    }
}
