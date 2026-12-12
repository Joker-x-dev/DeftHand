package com.joker.defthand.feature.demo.impl.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.button.AppButtonStyle
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.button.AppTextButtonTone
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.demo.api.R
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.RadiusMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.feature.demo.impl.viewmodel.StateManagementViewModel
import com.joker.defthand.feature.demo.api.R as DemoRes

/**
 * 状态管理示例路由
 *
 * @param viewModel Hilt 注入的 StateManagementViewModel
 * @author Joker.X
 */
@Composable
fun StateManagementRoute(
    viewModel: StateManagementViewModel = hiltViewModel()
) {
    // 收集计数器状态
    val count by viewModel.count.collectAsState()

    StateManagementScreen(
        count = count,
        onIncrease = viewModel::increase,
        onDecrease = viewModel::decrease,
        onReset = viewModel::reset
    )
}

/**
 * 状态管理示例界面
 *
 * @param count 计数器值
 * @param onIncrease +1 回调
 * @param onDecrease -1 回调
 * @param onReset 重置回调
 * @author Joker.X
 */
@Composable
fun StateManagementScreen(
    count: Int = 0,
    onIncrease: () -> Unit = {},
    onDecrease: () -> Unit = {},
    onReset: () -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(DemoRes.string.state_management_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        StateManagementContent(
            contentPadding = paddingValues,
            count = count,
            onIncrease = onIncrease,
            onDecrease = onDecrease,
            onReset = onReset
        )
    }
}

/**
 * 状态管理页面内容
 *
 * @param count 当前计数
 * @param onIncrease 递增回调
 * @param onDecrease 递减回调
 * @param onReset 重置回调
 * @author Joker.X
 */
@Composable
private fun StateManagementContent(
    contentPadding: PaddingValues,
    count: Int,
    onIncrease: () -> Unit,
    onDecrease: () -> Unit,
    onReset: () -> Unit
) {
    MiuixPageLazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        item(key = "state-intro") {
            IntroCard()
        }
        item(key = "state-counter") {
            CounterCard(
                count = count,
                onIncrease = onIncrease,
                onDecrease = onDecrease,
                onReset = onReset
            )
        }
    }
}

/**
 * 状态管理介绍卡片
 *
 * @author Joker.X
 */
@Composable
private fun IntroCard() {
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = RadiusMedium
    ) {
        AppColumn(
            modifier = Modifier.padding(SpacePaddingLarge),
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium)
        ) {
            AppText(
                text = stringResource(DemoRes.string.state_intro_title),
                level = AppTextLevel.SUBTITLE,
            )
            AppText(
                text = stringResource(DemoRes.string.state_intro_description),
                color = AppColors.onSurfaceSecondary,
                level = AppTextLevel.SECONDARY
            )
        }
    }
}

/**
 * 计数器卡片
 *
 * @param count 当前计数
 * @param onIncrease 递增回调
 * @param onDecrease 递减回调
 * @param onReset 重置回调
 * @author Joker.X
 */
@Composable
private fun CounterCard(
    count: Int,
    onIncrease: () -> Unit,
    onDecrease: () -> Unit,
    onReset: () -> Unit
) {
    AppCard {
        AppColumn(
            modifier = Modifier.padding(SpacePaddingLarge),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium)
        ) {
            AppText(
                text = stringResource(DemoRes.string.state_counter_title),
                level = AppTextLevel.SUBTITLE
            )
            AppText(
                text = count.toString(),
                style = AppTextStyles.title1,
            )
            AppRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(
                    SpaceHorizontalSmall,
                    Alignment.CenterHorizontally
                ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppButton(text = "-1",
                    onClick = onDecrease,
                    enabled = count > 0,
                    style = AppButtonStyle.OUTLINED
                )
                AppTextButton(text = stringResource(DemoRes.string.state_reset), onClick = onReset, tone = AppTextButtonTone.FILLED)
                AppButton(text = "+1", onClick = onIncrease, style = AppButtonStyle.OUTLINED)
            }
            AppText(
                text = stringResource(DemoRes.string.state_counter_description),
                color = AppColors.onSurfaceContainerVariant,
                level = AppTextLevel.CAPTION,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * 状态管理界面浅色主题预览
 *
 * @author Joker.X
 */
@Preview(showBackground = true)
@Composable
private fun StateManagementPreview() {
    AppTheme {
        StateManagementScreen(count = 5)
    }
}

/**
 * 状态管理界面深色主题预览
 *
 * @author Joker.X
 */
@Preview(showBackground = true)
@Composable
private fun StateManagementPreviewDark() {
    AppTheme(darkTheme = true) {
        StateManagementScreen(count = 5)
    }
}
