package com.joker.defthand.feature.system.impl.component

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.system.impl.model.PermissionHealthItem
import com.joker.defthand.feature.system.impl.model.PermissionHealthItemId
import com.joker.defthand.feature.system.impl.model.PermissionStatus
import com.joker.defthand.core.ui.component.card.AppCard

/**
 * 补充权限项状态行。
 *
 * 使用 ArrowPreference 展示名称、用途说明与右侧状态文案；未就绪的权限项保留点击，
 * 由页面按权限项类型发起系统授权弹窗或跳转系统设置页。
 *
 * @param item 权限项与当前授权状态
 * @param onClick 点击回调
 * @author Joker.X
 */
@Composable
internal fun PermissionHealthRow(
    item: PermissionHealthItem,
    onClick: () -> Unit,
) {
    AppArrowPreference(
        title = stringResource(item.id.titleResId),
        summary = stringResource(item.id.summaryResId),
        startAction = { AppPreferenceIcon(permissionHealthIcon(item.id)) },
        onClick = onClick,
        // 已就绪的权限项禁用点击，避免重复授权引导。
        enabled = item.status != PermissionStatus.AVAILABLE,
        endActions = {
            AppText(
                text = stringResource(item.status.labelResId),
                level = AppTextLevel.SECONDARY,
                color = item.status.statusColor(),
            )
        },
    )
}

/**
 * 读取权限状态对应的文本颜色。
 *
 * 已就绪与已停用使用次要文本色，未授权使用错误色，受限状态使用警告色。
 *
 * @return 状态文本颜色
 * @author Joker.X
 */
@Composable
private fun PermissionStatus.statusColor(): Color = when (this) {
    PermissionStatus.AVAILABLE -> AppColors.onSurfaceVariantSummary
    PermissionStatus.MISSING -> AppColors.error
    PermissionStatus.WARNING -> AppColors.onWarningContainer
    PermissionStatus.DISABLED -> AppColors.onSurfaceVariantSummary
}

/**
 * 补充权限项预览参数提供者。
 *
 * 七项权限各自提供已授权与未授权两种输入，覆盖状态文案、文本颜色与点击可用性。
 *
 * @author Joker.X
 */
internal class PermissionHealthItemPreviewParameterProvider :
    PreviewParameterProvider<PermissionHealthItem> {

    /** 七项补充权限在已授权与未授权状态下的固定输入。 */
    override val values: Sequence<PermissionHealthItem>
        get() = PermissionHealthItemId.entries.asSequence().flatMap { id ->
            sequenceOf(
                PermissionHealthItem(id = id, status = PermissionStatus.AVAILABLE),
                PermissionHealthItem(id = id, status = PermissionStatus.MISSING),
            )
        }
}

/**
 * 补充权限项状态行浅色与深色预览。
 *
 * @param item 权限项与当前授权状态
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun PermissionHealthRowPreview(
    // 七项补充权限各自的已授权与未授权两种状态。
    @PreviewParameter(PermissionHealthItemPreviewParameterProvider::class)
    item: PermissionHealthItem,
) {
    AppTheme {
        AppCard {
            PermissionHealthRow(item = item, onClick = {})
        }
    }
}
/**
 * 权限项图标资源。
 *
 * 每个补充权限项对应一个语义图标，与权限名称一起帮助用户在列表中快速定位能力类型。
 *
 * @param id 权限项标识
 * @return 图标资源 ID
 * @author Joker.X
 */
@DrawableRes
private fun permissionHealthIcon(id: PermissionHealthItemId): Int = when (id) {
    PermissionHealthItemId.CALENDAR -> CoreRes.drawable.ic_tabler_calendar
    PermissionHealthItemId.DND -> CoreRes.drawable.ic_tabler_bell_off
    PermissionHealthItemId.LOCATION -> CoreRes.drawable.ic_tabler_map_pin
    PermissionHealthItemId.USAGE_ACCESS -> CoreRes.drawable.ic_tabler_chart_line
    PermissionHealthItemId.NOTIFICATION_LISTENER -> CoreRes.drawable.ic_tabler_bell_ringing
    PermissionHealthItemId.BACKGROUND_RUNNING -> CoreRes.drawable.ic_tabler_battery_charging
    PermissionHealthItemId.LOCAL_NETWORK -> CoreRes.drawable.ic_tabler_wifi
}
