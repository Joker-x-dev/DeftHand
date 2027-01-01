package com.joker.defthand.feature.system.impl.component

import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.feature.system.impl.model.PermissionHealthAction
import com.joker.defthand.feature.system.impl.model.PermissionHealthItem
import com.joker.defthand.feature.system.impl.model.PermissionHealthItemId
import com.joker.defthand.feature.system.impl.model.settingsTitle
import com.joker.defthand.feature.system.impl.model.PermissionStatus
import com.joker.defthand.feature.system.impl.model.action

/**
 * 补充权限项状态行。
 *
 * 权限操作类型决定箭头与点击区域，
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
    val action = item.action(Build.VERSION.SDK_INT)
    PermissionListRow(
        title = stringResource(item.id.settingsTitle(Build.VERSION.SDK_INT)),
        summary = item.guidanceResId?.let { stringResource(it) },
        iconRes = permissionHealthIcon(item.id),
        value = stringResource(item.status.labelResId),
        showArrow = true,
        enabled = action != PermissionHealthAction.Idle,
        onClick = onClick,
    )
}

/**
 * 补充权限项预览参数提供者。
 *
 * 八项权限各自提供已授权与未授权两种输入，覆盖状态文案与点击可用性。
 *
 * @author Joker.X
 */
internal class PermissionHealthItemPreviewParameterProvider :
    PreviewParameterProvider<PermissionHealthItem> {

    /** 八项补充权限在已授权与未授权状态下的固定输入。 */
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
    // 八项补充权限各自的已授权与未授权两种状态。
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
    PermissionHealthItemId.CALENDAR_READ, PermissionHealthItemId.CALENDAR_WRITE -> CoreRes.drawable.ic_tabler_calendar
    PermissionHealthItemId.DND -> CoreRes.drawable.ic_tabler_bell_off
    PermissionHealthItemId.LOCATION -> CoreRes.drawable.ic_tabler_map_pin
    PermissionHealthItemId.USAGE_ACCESS -> CoreRes.drawable.ic_tabler_chart_line
    PermissionHealthItemId.NOTIFICATION_LISTENER -> CoreRes.drawable.ic_tabler_bell_ringing
    PermissionHealthItemId.BACKGROUND_RUNNING -> CoreRes.drawable.ic_tabler_battery_charging
    PermissionHealthItemId.LOCAL_NETWORK -> CoreRes.drawable.ic_tabler_wifi
}
