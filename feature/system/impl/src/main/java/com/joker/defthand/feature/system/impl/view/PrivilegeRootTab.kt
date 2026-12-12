package com.joker.defthand.feature.system.impl.view

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.button.AppButtonStyle
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.system.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.RadiusMedium
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.automation.privilege.PrivilegeUiState
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.feature.system.impl.viewmodel.PrivilegeRootViewModel
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import com.joker.defthand.feature.system.api.R as SystemRes

/**
 * Root 子标签路由入口。
 *
 * @param contentPadding 页面安全区边距
 * @param viewModel Root 子标签 ViewModel
 * @author Joker.X
 */
@Composable
fun PrivilegeRootTabRoute(
    contentPadding: PaddingValues = PaddingValues(),
    viewModel: PrivilegeRootViewModel = hiltViewModel(),
) {
    // Root 探测与特权服务启动状态。
    val uiState by viewModel.uiState.collectAsState()

    // 从系统设置返回时重新探测 Root，避免状态过期。
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }

    PrivilegeRootTabScreen(
        contentPadding = contentPadding,
        uiState = uiState,
        onStartByRoot = viewModel::startByRoot,
    )
}

/**
 * Root 子标签界面。
 *
 * @param contentPadding 页面安全区边距
 * @param uiState 页面状态
 * @param onStartByRoot 以 Root 开启回调
 * @author Joker.X
 */
@Composable
fun PrivilegeRootTabScreen(
    contentPadding: PaddingValues = PaddingValues(),
    uiState: PrivilegeUiState = PrivilegeUiState(),
    onStartByRoot: () -> Unit = {},
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        item(key = "privilege-root-warning") {
            // Card 使用 colors 自定义视觉，保留 COUI Card 以保持现有观感。
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = RadiusMedium,
                insideMargin = PaddingValues(SpacePaddingMedium),
                colors = CardDefaults.defaultColors(
                    color = AppColors.warningContainer,
                    contentColor = AppColors.onWarningContainer,
                ),
            ) {
                Column {
                    AppText(
                        text = stringResource(SystemRes.string.privilege_root_warning_title),
                        level = AppTextLevel.SECONDARY,
                    )
                    Spacer(modifier = Modifier.height(SpaceVerticalSmall))
                    AppText(
                        text = stringResource(SystemRes.string.privilege_root_warning_summary),
                        level = AppTextLevel.LABEL,
                        color = AppColors.onWarningContainer.copy(alpha = 0.72f),
                    )
                }
            }
        }
        item(key = "privilege-root-status") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(horizontal = SpacePaddingLarge, vertical = SpacePaddingMedium)) {
                    AppText(
                        text = stringResource(SystemRes.string.privilege_root_status, rootStatusText(uiState)),
                        level = AppTextLevel.SECONDARY,
                    )
                    Spacer(modifier = Modifier.height(SpaceVerticalSmall))
                    AppText(
                        text = stringResource(SystemRes.string.privilege_root_desc),
                        level = AppTextLevel.LABEL,
                        color = AppColors.onSurfaceVariantSummary,
                    )
                }
            }
        }
        item(key = "privilege-root-actions") {
            AppButton(text = stringResource(SystemRes.string.privilege_action_start_root),
                modifier = Modifier.fillMaxWidth(),
                onClick = onStartByRoot,
                enabled = !uiState.starting && uiState.rootAvailable,
                style = AppButtonStyle.OUTLINED
            )
        }
    }
}

/**
 * 取 Root 状态文案。
 *
 * @param uiState 页面状态
 * @return 状态文案
 * @author Joker.X
 */
@Composable
private fun rootStatusText(uiState: PrivilegeUiState): String = when {
    uiState.rootProbing -> stringResource(SystemRes.string.system_privilege_root_probing)
    uiState.rootAvailable -> stringResource(SystemRes.string.privilege_root_detected)
    else -> stringResource(SystemRes.string.privilege_root_not_detected)
}

/**
 * Root 子标签浅色预览。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun PrivilegeRootTabPreview() {
    AppTheme {
        PrivilegeRootTabScreen(uiState = PrivilegeUiState(rootAvailable = true, rootProbing = false))
    }
}

/**
 * Root 子标签深色预览。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun PrivilegeRootTabPreviewDark() {
    AppTheme(darkTheme = true) {
        PrivilegeRootTabScreen()
    }
}
