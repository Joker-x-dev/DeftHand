package com.joker.defthand.core.ui.component.section

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.ui.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.component.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.component.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.component.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.state.EngineChannelInfo
import com.joker.defthand.core.ui.component.state.EngineChannelState
import com.joker.defthand.core.ui.component.state.StatusText
import com.joker.defthand.core.ui.component.state.labelResId
import com.joker.defthand.core.ui.component.state.tone
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import io.github.suqi8.coui.kmp.basic.Switch

/**
 * 服务运行卡片。
 *
 * 统一承载录制服务、规则服务与执行引擎的总开关、说明文字和执行通道状态行。
 *
 * @param titleResId 服务标题资源 ID
 * @param summaryResId 服务说明资源 ID
 * @param enabled 服务总开关状态
 * @param onEnabledChange 服务总开关回调
 * @param modifier 修饰符
 * @param channels 服务依赖的执行通道
 * @param content 卡片内追加的额外内容
 * @author Joker.X
 */
@Composable
fun ServiceStatusCard(
    @StringRes titleResId: Int,
    @StringRes summaryResId: Int,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    channels: List<EngineChannelInfo> = emptyList(),
    content: @Composable ColumnScope.() -> Unit = {},
) {
    AppCard(modifier = modifier) {
        AppRow {
            AppColumn(modifier = Modifier.weight(1f)) {
                AppText(
                    text = stringResource(titleResId),
                    level = AppTextLevel.BODY,
                )
                SpaceVerticalXSmall()
                AppText(
                    text = stringResource(summaryResId),
                    level = AppTextLevel.LABEL,
                    color = AppColors.onSurfaceVariantSummary,
                )
            }
            SpaceHorizontalMedium()
            Switch(
                checked = enabled,
                onCheckedChange = onEnabledChange,
            )
        }
        channels.forEach { channel ->
            AppBasicComponent(
                title = stringResource(channel.titleResId),
                summary = stringResource(channel.summaryResId),
                endActions = {
                    StatusText(
                        text = stringResource(channel.state.labelResId()),
                        tone = channel.state.tone(),
                    )
                },
                insideMargin = PaddingValues(vertical = SpacePaddingMedium),
            )
        }
        content()
    }
}

/**
 * 服务运行卡片预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun ServiceStatusCardPreview() {
    AppTheme {
        ServiceStatusCard(
            titleResId = R.string.record_service_title,
            summaryResId = R.string.record_service_summary,
            enabled = true,
            onEnabledChange = {},
            channels = listOf(
                EngineChannelInfo(
                    titleResId = R.string.system_permission_a11y,
                    summaryResId = R.string.system_permission_a11y_summary,
                    state = EngineChannelState.ENABLED,
                ),
                EngineChannelInfo(
                    titleResId = R.string.system_privilege_shizuku,
                    summaryResId = R.string.system_permission_shizuku_summary,
                    state = EngineChannelState.DISCONNECTED,
                ),
            ),
        )
    }
}
