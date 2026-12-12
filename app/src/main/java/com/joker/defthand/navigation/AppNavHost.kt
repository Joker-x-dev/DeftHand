package com.joker.defthand.navigation

import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.joker.defthand.feature.main.api.navigation.MainRoutes
import com.joker.defthand.feature.auth.impl.navigation.authGraph
import com.joker.defthand.feature.ai.impl.navigation.aiGraph
import com.joker.defthand.feature.common.impl.navigation.commonGraph
import com.joker.defthand.feature.demo.impl.navigation.demoGraph
import com.joker.defthand.feature.launch.impl.navigation.launchGraph
import com.joker.defthand.feature.main.impl.navigation.mainGraph
import com.joker.defthand.feature.market.impl.navigation.marketGraph
import com.joker.defthand.feature.rule.impl.navigation.ruleGraph
import com.joker.defthand.feature.system.impl.navigation.systemGraph
import com.joker.defthand.feature.user.impl.navigation.userGraph
import com.joker.defthand.core.navigation.AppNavigator
import com.joker.defthand.core.navigation.LocalSharedTransitionScope
import com.joker.defthand.core.navigation.NavigationService
import com.joker.defthand.core.navigation.createBackStackNavigationController
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.feature.demo.api.navigation.DemoRoutes

/**
 * 应用导航宿主
 *
 * @param navigator 导航管理器
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
fun AppNavHost(
    navigator: AppNavigator,
    modifier: Modifier = Modifier,
) {
    // 创建应用级回退栈，首个页面固定为主页面。
    val backStack = rememberNavBackStack(MainRoutes.Main)
//    val backStack = rememberNavBackStack(DemoRoutes.SmallWindow)
    // 基于当前回退栈构建导航控制器，供 AppNavigator 分发命令时使用。
    val navigationController = remember(backStack, navigator) {
        createBackStackNavigationController(backStack, navigator)
    }

    // 在组合生命周期内绑定/解绑导航控制器，确保导航命令总是指向当前有效宿主。
    DisposableEffect(navigationController) {
        // 绑定到 AppNavigator，接收全局导航命令。
        navigator.attachController(navigationController)
        // 绑定到全局导航服务，支持业务层直接调用 navigate(...)。
        NavigationService.bind(navigator)
        onDispose {
            // 宿主销毁时先解绑导航服务，避免持有失效导航器引用。
            NavigationService.unbind(navigator)
            // 解除失效宿主与 AppNavigator 的绑定。
            navigator.detachController(navigationController)
        }
    }

    SharedTransitionLayout {
        // 注入共享元素作用域，深层页面无需逐层传参即可参与转场
        CompositionLocalProvider(LocalSharedTransitionScope provides this@SharedTransitionLayout) {
            NavDisplay(
                backStack = backStack,
                modifier = modifier,
                onBack = { navigationController.navigateBack() },
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(),
                ),
                sharedTransitionScope = this@SharedTransitionLayout,
                entryProvider = appEntryProvider(this@SharedTransitionLayout),
            )
        }
    }
}

/**
 * 构建应用级路由注册器
 *
 * 按模块聚合 graph，避免全部 entry 混在同一个函数中。
 *
 * @param scope 共享转场作用域
 * @return 应用级 EntryProvider
 * @author Joker.X
 */
private fun appEntryProvider(scope: SharedTransitionScope) = entryProvider {
    launchGraph()
    mainGraph()
    ruleGraph()
    systemGraph()
    aiGraph()
    marketGraph()
    commonGraph()
    demoGraph()
    authGraph()
    userGraph()
}
