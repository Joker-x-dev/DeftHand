package com.joker.defthand.feature.demo.impl.navigation

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.joker.defthand.feature.demo.api.navigation.DemoRoutes
import com.joker.defthand.feature.demo.impl.view.ComposerStatesRoute
import com.joker.defthand.feature.demo.impl.view.DatabaseRoute
import com.joker.defthand.feature.demo.impl.view.DialogDemoRoute
import com.joker.defthand.feature.demo.impl.view.ListGuideRoute
import com.joker.defthand.feature.demo.impl.view.floating.FloatingRoute
import com.joker.defthand.feature.demo.impl.view.floating.WindowSampleRoute
import com.joker.defthand.feature.demo.impl.view.FormGuideRoute
import com.joker.defthand.feature.demo.impl.view.LocalStorageRoute
import com.joker.defthand.feature.demo.impl.view.MotionRoute
import com.joker.defthand.feature.demo.impl.view.NavigationResultRoute
import com.joker.defthand.feature.demo.impl.view.NavigationWithArgsRoute
import com.joker.defthand.feature.demo.impl.view.NetworkDemoRoute
import com.joker.defthand.feature.demo.impl.view.NetworkListDemoRoute
import com.joker.defthand.feature.demo.impl.view.NetworkRequestRoute
import com.joker.defthand.feature.demo.impl.view.ScreenAdaptDemoRoute
import com.joker.defthand.feature.demo.impl.view.SmallWindowDemoRoute
import com.joker.defthand.feature.demo.impl.view.SnackbarDemoRoute
import com.joker.defthand.feature.demo.impl.view.StateManagementRoute

/**
 * Demo 模块导航图
 * @param floatingSample 宿主提供的跨业务悬浮窗内容
 *
 * @author Joker.X
 */
fun EntryProviderScope<NavKey>.demoGraph(
    floatingSample: @Composable BoxScope.(DemoRoutes.WindowScene) -> Unit,
) {
    entry<DemoRoutes.WindowSample> { key ->
        WindowSampleRoute(key.scene, floatingSample)
    }
    entry<DemoRoutes.Floating> {
        FloatingRoute()
    }
    entry<DemoRoutes.Motion>(
        metadata = { key ->
            key.transition?.let { it.metadata(key.sourceKey) }.orEmpty()
        },
    ) { key ->
        MotionRoute(key)
    }
    entry<DemoRoutes.SmallWindow> {
        SmallWindowDemoRoute()
    }
    entry<DemoRoutes.NetworkDemo> {
        NetworkDemoRoute()
    }
    entry<DemoRoutes.NetworkListDemo> {
        NetworkListDemoRoute()
    }
    entry<DemoRoutes.Database> {
        DatabaseRoute()
    }
    entry<DemoRoutes.LocalStorage> {
        LocalStorageRoute()
    }
    entry<DemoRoutes.StateManagement> {
        StateManagementRoute()
    }
    entry<DemoRoutes.NetworkRequest> {
        NetworkRequestRoute()
    }
    entry<DemoRoutes.NavigationWithArgs> { key ->
        NavigationWithArgsRoute(navKey = key)
    }
    entry<DemoRoutes.NavigationResult> {
        NavigationResultRoute()
    }
    entry<DemoRoutes.ScreenAdaptDemo> {
        ScreenAdaptDemoRoute()
    }
    entry<DemoRoutes.SnackbarDemo> {
        SnackbarDemoRoute()
    }
    entry<DemoRoutes.DialogDemo> {
        DialogDemoRoute()
    }
    entry<DemoRoutes.ComposerStates> {
        ComposerStatesRoute()
    }
    entry<DemoRoutes.ListGuide> {
        ListGuideRoute()
    }
    entry<DemoRoutes.FormGuide> {
        FormGuideRoute()
    }
}
