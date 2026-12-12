package com.joker.defthand.feature.demo.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.button.AppButtonStyle
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.feature.demo.api.R
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.model.entity.Goods
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.feature.demo.impl.viewmodel.NetworkRequestViewModel
import com.joker.defthand.feature.demo.api.R as DemoRes

/**
 * 网络请求示例路由
 *
 * @param viewModel Hilt 注入的 NetworkRequestViewModel
 * @author Joker.X
 */
@Composable
fun NetworkRequestRoute(
    viewModel: NetworkRequestViewModel = hiltViewModel()
) {
    // 收集商品信息状态
    val goods by viewModel.goods.collectAsState()

    NetworkRequestScreen(
        goods = goods,
        onRequestClick = viewModel::onRequestClick
    )
}

/**
 * 网络请求示例界面
 *
 * @param goods 商品信息
 * @param onRequestClick 请求按钮回调
 * @author Joker.X
 */
@Composable
fun NetworkRequestScreen(
    goods: Goods? = null,
    onRequestClick: () -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(DemoRes.string.network_request_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        NetworkRequestContent(
            contentPadding = paddingValues,
            goods = goods,
            onRequestClick = onRequestClick
        )
    }
}

/**
 * 网络请求页面内容
 *
 * @param goods 商品信息
 * @param onRequestClick 请求按钮回调
 * @author Joker.X
 */
@Composable
private fun NetworkRequestContent(
    contentPadding: PaddingValues,
    goods: Goods?,
    onRequestClick: () -> Unit,
) {
    MiuixPageLazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        item(key = "network-request-operation") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    item(key = "network-request-operation-row") {
                        AppBasicComponent(
                            title = stringResource(DemoRes.string.network_request_operation),
                            summary = stringResource(DemoRes.string.network_request_operation_summary),
                            bottomAction = {
                                AppButton(text = stringResource(DemoRes.string.network_request_action),
                                    onClick = onRequestClick,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = SpaceVerticalMedium),
                                    style = AppButtonStyle.OUTLINED
                                )
                            },
                        )
                    }
                }
            }
        }

        if (goods != null) {
            item(key = "network-request-result") {
                CardResult(goods = goods)
            }
        }
    }
}

/**
 * 网络请求结果卡片视图
 *
 * @param goods 商品信息
 * @author Joker.X
 */
@Composable
private fun CardResult(goods: Goods) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        AppListGroup {
            item(key = "network-request-name") {
                AppBasicComponent(
                    title = stringResource(DemoRes.string.product_name),
                    summary = goods.title,
                )
            }
            item(key = "network-request-subtitle") {
                AppBasicComponent(
                    title = stringResource(DemoRes.string.product_subtitle),
                    summary = goods.subTitle ?: stringResource(DemoRes.string.no_content),
                )
            }
            item(key = "network-request-price") {
                AppBasicComponent(
                    title = stringResource(DemoRes.string.product_price),
                    summary = stringResource(DemoRes.string.product_price_format, goods.price),
                )
            }
            item(key = "network-request-sold") {
                AppBasicComponent(
                    title = stringResource(DemoRes.string.product_sold),
                    summary = stringResource(DemoRes.string.product_sold_format, goods.sold),
                )
            }
        }
    }
}

/**
 * 模拟商品信息
 *
 * @return 示例商品
 * @author Joker.X
 */
private fun mockGoods() = Goods(
    id = 1,
    title = "手机",
    subTitle = "示例副标题",
    mainPic = "",
    price = 199,
    sold = 88,
)

/**
 * 网络请求界面浅色主题预览
 *
 * @author Joker.X
 */
@Preview(showBackground = true)
@Composable
private fun NetworkRequestPreview() {
    AppTheme {
        NetworkRequestScreen(
            goods = mockGoods(),
        )
    }
}

/**
 * 网络请求界面深色主题预览
 *
 * @author Joker.X
 */
@Preview(showBackground = true)
@Composable
private fun NetworkRequestPreviewDark() {
    AppTheme(darkTheme = true) {
        NetworkRequestScreen(
            goods = mockGoods(),
        )
    }
}
