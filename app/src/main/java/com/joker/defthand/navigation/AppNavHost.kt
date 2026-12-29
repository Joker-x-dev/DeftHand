package com.joker.defthand.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.feature.main.api.navigation.MainRoutes
import com.joker.defthand.feature.auth.impl.navigation.authGraph
import com.joker.defthand.feature.ai.impl.navigation.aiGraph
import com.joker.defthand.feature.common.impl.navigation.commonGraph
import com.joker.defthand.feature.demo.impl.navigation.demoGraph
import com.joker.defthand.ui.floating.FloatingSample
import com.joker.defthand.feature.launch.impl.navigation.launchGraph
import com.joker.defthand.feature.main.impl.navigation.mainGraph
import com.joker.defthand.feature.market.impl.navigation.marketGraph
import com.joker.defthand.feature.rule.impl.navigation.ruleGraph
import com.joker.defthand.feature.system.impl.navigation.systemGraph
import com.joker.defthand.feature.user.impl.navigation.userGraph
import com.joker.defthand.core.navigation.AppNavigator
import com.joker.defthand.core.navigation.ContainerTransitions
import com.joker.defthand.core.navigation.LocalContainerTransitions
import com.joker.defthand.core.navigation.NavigationService
import com.joker.defthand.core.navigation.createBackStackNavigationController
import ui.feice.mochi.navigation.MochiNavDefaults
import ui.feice.mochi.navigation.MochiPageTransition
import ui.feice.mochi.navigation3.MochiNav3Display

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
    // 来源只属于当前宿主，进程恢复后按普通路由展示。
    val transitions = remember(backStack, navigator) { ContainerTransitions() }
    // 基于当前回退栈构建导航控制器，供 AppNavigator 分发命令时使用。
    val navigationController = remember(backStack, navigator) {
        createBackStackNavigationController(backStack, navigator, transitions)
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

    // 仅由麻薯驱动页面与返回手势，背景沿用应用主题。
    val provider = remember { appEntryProvider() }
    CompositionLocalProvider(LocalContainerTransitions provides transitions) {
        NavigationMotionTheme {
            MochiNav3Display(
                backStack = backStack.mapIndexed(transitions::page),
                modifier = modifier,
                onBack = { navigationController.navigateBack() },
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(),
                ),
                defaultTransition = MochiPageTransition.MochiDepthPush,
                spec = MochiNavDefaults.spec(pushBackdrop = AppColors.background),
                windowGlass = false,
                entryProvider = { page -> page.decorate(provider(page.route)) },
            )
        }
    }
}

/** 聚合各模块的路由注册表。 */
private fun appEntryProvider() = entryProvider<NavKey> {
    launchGraph()
    mainGraph()
    ruleGraph()
    systemGraph()
    aiGraph()
    marketGraph()
    commonGraph()
    demoGraph { scene -> FloatingSample(scene) }
    authGraph()
    userGraph()
}
