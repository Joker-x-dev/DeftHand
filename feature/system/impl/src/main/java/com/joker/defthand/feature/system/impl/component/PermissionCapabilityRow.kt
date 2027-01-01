package com.joker.defthand.feature.system.impl.component

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.feature.system.api.R as SystemRes
import com.joker.defthand.feature.system.impl.R as ImplRes

/**
 * 能力状态行。
 *
 * 已就绪的能力禁用整行，可操作项统一显示箭头。
 *
 * @param iconRes 能力图标资源 ID
 * @param nameResId 能力名称资源 ID
 * @param summaryResId 能力说明资源 ID
 * @param granted 是否已就绪
 * @param onTextResId 已就绪文案资源 ID
 * @param offTextResId 未就绪文案资源 ID
 * @param connectedDetail 已连接时可查看的执行身份
 * @param containerTransform 仅应用内跳转使用容器展开
 * @param onClick 点击回调
 * @author Joker.X
 */
@Composable
internal fun PermissionCapabilityRow(
    @DrawableRes iconRes: Int,
    @StringRes nameResId: Int,
    @StringRes summaryResId: Int,
    granted: Boolean,
    @StringRes onTextResId: Int,
    @StringRes offTextResId: Int,
    onClick: () -> Unit,
    containerTransform: Boolean = false,
    connectedDetail: String? = null,
) {
    PermissionListRow(
        title = stringResource(nameResId),
        summary = listOfNotNull(
            stringResource(summaryResId),
            connectedDetail.takeIf { granted },
        ).joinToString("\n"),
        iconRes = iconRes,
        value = stringResource(if (granted) onTextResId else offTextResId),
        showArrow = true,
        enabled = !granted || connectedDetail != null,
        containerTransform = containerTransform,
        onClick = onClick,
    )
}

/**
 * 能力状态行的预览输入。
 *
 * @param nameResId 能力名称资源 ID
 * @param summaryResId 能力说明资源 ID
 * @param onTextResId 已就绪文案资源 ID
 * @param offTextResId 未就绪文案资源 ID
 * @param granted 是否已就绪
 * @author Joker.X
 */
@Immutable
internal data class PermissionCapabilityRowPreviewCase(
    @param:StringRes val nameResId: Int,
    @param:StringRes val summaryResId: Int,
    @param:StringRes val onTextResId: Int,
    @param:StringRes val offTextResId: Int,
    val granted: Boolean,
)

/**
 * 能力状态行预览参数提供者。
 *
 * 既有五项能力各自提供已就绪与未就绪两种输入，覆盖右侧状态文案与只读状态的两种渲染。
 *
 * @author Joker.X
 */
internal class PermissionCapabilityRowPreviewParameterProvider :
    PreviewParameterProvider<PermissionCapabilityRowPreviewCase> {

    /** 五项既有能力在两种授权状态下的固定输入。 */
    override val values: Sequence<PermissionCapabilityRowPreviewCase>
        get() = listOf(
            capabilityRowCase(
                nameResId = CoreRes.string.capability_a11y_name,
                summaryResId = ImplRes.string.impl_permission_a11y_summary,
                onTextResId = SystemRes.string.permission_center_a11y_on,
                offTextResId = SystemRes.string.permission_center_a11y_off,
            ),
            capabilityRowCase(
                nameResId = CoreRes.string.capability_privilege_name,
                summaryResId = ImplRes.string.impl_permission_privilege_summary,
                onTextResId = SystemRes.string.permission_center_privilege_on,
                offTextResId = SystemRes.string.permission_center_privilege_off,
            ),
            capabilityRowCase(
                nameResId = CoreRes.string.capability_app_list_name,
                summaryResId = ImplRes.string.impl_permission_app_list_summary,
                onTextResId = SystemRes.string.permission_center_app_list_on,
                offTextResId = SystemRes.string.permission_center_app_list_off,
            ),
            capabilityRowCase(
                nameResId = CoreRes.string.capability_overlay_name,
                summaryResId = ImplRes.string.impl_permission_overlay_summary,
                onTextResId = SystemRes.string.permission_center_overlay_on,
                offTextResId = SystemRes.string.permission_center_overlay_off,
            ),
            capabilityRowCase(
                nameResId = CoreRes.string.capability_notify_name,
                summaryResId = ImplRes.string.impl_permission_notify_summary,
                onTextResId = SystemRes.string.permission_center_notify_on,
                offTextResId = SystemRes.string.permission_center_notify_off,
            ),
        ).flatMap { case ->
            listOf(case.copy(granted = true), case.copy(granted = false))
        }.asSequence()
}

/**
 * 构造未就绪状态的能力行预览输入。
 *
 * @param nameResId 能力名称资源 ID
 * @param summaryResId 能力说明资源 ID
 * @param onTextResId 已就绪文案资源 ID
 * @param offTextResId 未就绪文案资源 ID
 * @return 能力行预览输入
 * @author Joker.X
 */
private fun capabilityRowCase(
    @StringRes nameResId: Int,
    @StringRes summaryResId: Int,
    @StringRes onTextResId: Int,
    @StringRes offTextResId: Int,
): PermissionCapabilityRowPreviewCase = PermissionCapabilityRowPreviewCase(
    nameResId = nameResId,
    summaryResId = summaryResId,
    onTextResId = onTextResId,
    offTextResId = offTextResId,
    granted = false,
)

/**
 * 能力状态行浅色与深色预览。
 *
 * @param case 能力名称、说明、状态文案与授权结果
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun PermissionCapabilityRowPreview(
    // 既有五项能力各自的已授权与未授权两种状态。
    @PreviewParameter(PermissionCapabilityRowPreviewParameterProvider::class)
    case: PermissionCapabilityRowPreviewCase,
) {
    AppTheme {
        AppCard {
            PermissionCapabilityRow(
                iconRes = CoreRes.drawable.ic_tabler_accessible,
                nameResId = case.nameResId,
                summaryResId = case.summaryResId,
                granted = case.granted,
                onTextResId = case.onTextResId,
                offTextResId = case.offTextResId,
                onClick = {},
            )
        }
    }
}
