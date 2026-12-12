package com.joker.defthand.feature.demo.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.feature.demo.api.R
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.feature.demo.api.navigation.DemoRoutes
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.feature.demo.impl.viewmodel.NavigationWithArgsViewModel
import com.joker.defthand.feature.demo.api.R as DemoRes

/**
 * 带参跳转示例路由
 *
 * @param navKey 导航参数
 * @param viewModel Hilt 注入的 NavigationWithArgsViewModel
 * @author Joker.X
 */
@Composable
fun NavigationWithArgsRoute(
    navKey: DemoRoutes.NavigationWithArgs,
    viewModel: NavigationWithArgsViewModel = hiltViewModel<NavigationWithArgsViewModel, NavigationWithArgsViewModel.Factory>(
        creationCallback = { factory ->
            factory.create(navKey)
        }
    )
) {
    NavigationWithArgsScreen(
        goodsId = viewModel.goodsId
    )
}

/**
 * 带参跳转示例界面
 *
 * @param goodsId 传入的商品 ID
 * @author Joker.X
 */
@Composable
fun NavigationWithArgsScreen(
    goodsId: Long = 0,
) {
    AppScaffold(
        titleText = stringResource(DemoRes.string.navigation_args_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        NavigationWithArgsContent(contentPadding = paddingValues, goodsId = goodsId)
    }
}

/**
 * 带参跳转页面内容
 *
 * @param goodsId 传入的商品 ID
 * @author Joker.X
 */
@Composable
private fun NavigationWithArgsContent(contentPadding: PaddingValues, goodsId: Long) {
    MiuixPageLazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        item(key = "navigation-args-card") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    item(key = "navigation-args-row") {
                        AppBasicComponent(
                            title = stringResource(DemoRes.string.navigation_goods_id),
                            summary = goodsId.toString(),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 带参跳转界面浅色主题预览
 *
 * @author Joker.X
 */
@Preview(showBackground = true)
@Composable
private fun NavigationWithArgsPreview() {
    AppTheme {
        NavigationWithArgsScreen(goodsId = 1)
    }
}

/**
 * 带参跳转界面深色主题预览
 *
 * @author Joker.X
 */
@Preview(showBackground = true)
@Composable
private fun NavigationWithArgsPreviewDark() {
    AppTheme(darkTheme = true) {
        NavigationWithArgsScreen(goodsId = 1)
    }
}
