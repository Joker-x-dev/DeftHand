package com.joker.defthand.feature.demo.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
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
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.feature.demo.impl.viewmodel.NavigationResultViewModel
import com.joker.defthand.feature.demo.api.R as DemoRes

/**
 * 结果回传示例路由
 *
 * @param viewModel Hilt 注入的 NavigationResultViewModel
 * @author Joker.X
 */
@Composable
fun NavigationResultRoute(
    viewModel: NavigationResultViewModel = hiltViewModel()
) {
    NavigationResultScreen(
        onSendResult = viewModel::sendResultAndBack
    )
}

/**
 * 结果回传示例界面
 *
 * @param onSendResult 发送结果并返回回调
 * @author Joker.X
 */
@Composable
fun NavigationResultScreen(
    onSendResult: () -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(DemoRes.string.navigation_result_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        NavigationResultContent(contentPadding = paddingValues, onSendResult = onSendResult)
    }
}

/**
 * 结果回传页面内容
 *
 * @param onSendResult 发送结果回调
 * @author Joker.X
 */
@Composable
private fun NavigationResultContent(contentPadding: PaddingValues, onSendResult: () -> Unit) {
    MiuixPageLazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        item(key = "navigation-result-card") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    item(key = "navigation-result-row") {
                        AppBasicComponent(
                            title = stringResource(DemoRes.string.navigation_result_title),
                            summary = stringResource(DemoRes.string.navigation_result_operation_summary),
                            bottomAction = {
                                AppButton(text = stringResource(DemoRes.string.navigation_result_action),
                                    onClick = onSendResult,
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
    }
}

/**
 * 结果回传界面浅色主题预览
 *
 * @author Joker.X
 */
@Preview(showBackground = true)
@Composable
private fun NavigationResultPreview() {
    AppTheme {
        NavigationResultScreen()
    }
}

/**
 * 结果回传界面深色主题预览
 *
 * @author Joker.X
 */
@Preview(showBackground = true)
@Composable
private fun NavigationResultPreviewDark() {
    AppTheme(darkTheme = true) {
        NavigationResultScreen()
    }
}
