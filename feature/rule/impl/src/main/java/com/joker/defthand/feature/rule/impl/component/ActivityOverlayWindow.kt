package com.joker.defthand.feature.rule.impl.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.RadiusExtraLarge
import com.joker.defthand.core.designsystem.theme.RadiusLarge
import com.joker.defthand.core.designsystem.theme.ShapeMedium
import com.joker.defthand.core.designsystem.theme.SizeIconAction
import com.joker.defthand.core.designsystem.theme.SizeIconButton
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingSmall
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.service.window.LocalWindowGesture
import com.joker.defthand.core.service.window.WindowScrim
import com.joker.defthand.core.ui.component.floating.AppFloatingAction
import com.joker.defthand.core.ui.component.floating.AppFloatingPanel
import com.joker.defthand.core.ui.component.floating.AppFloatingStage
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.rule.api.R as RuleRes
import com.joker.defthand.feature.rule.impl.R as WindowRes

/**
 * 界面服务悬浮窗内容。
 *
 * 展示当前顶层应用的包名与界面名，并支持逐行复制；无权限时不展示具体信息。
 *
 * @param minimized 仅显示当前界面名
 * @param hasAuth 是否具备读取界面信息的权限
 * @param appId 当前顶层应用包名
 * @param shortActivityId 去掉包名前缀的界面名
 * @param onMinimize 最小化
 * @param onClose 关闭
 * @param onExpand 展开
 * @param systemWindow 是否由系统负责窗口定位
 */
@Composable
fun ActivityOverlayWindow(
    minimized: Boolean = false,
    hasAuth: Boolean,
    appId: String,
    shortActivityId: String?,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
    onExpand: () -> Unit = {},
    systemWindow: Boolean = true,
) {
    val activity = shortActivityId ?: appId.ifBlank { stringResource(WindowRes.string.impl_rule_window_empty) }
    val icon = CoreRes.drawable.ic_tabler_device_desktop
    val title = stringResource(
        if (hasAuth) RuleRes.string.rule_activity_service else RuleRes.string.rule_activity_service_no_permission,
    )
    WindowScrim(!minimized, inspecting = true, onDismiss = onMinimize)
    AppFloatingStage(
        !minimized, onExpand, systemWindow = systemWindow,
        panelRadius = if (hasAuth) RadiusLarge else RadiusExtraLarge,
        dimWhenIdle = true, compactWidth = 154.dp,
        compact = {
            RuleBadge(icon, if (hasAuth) activity else stringResource(WindowRes.string.impl_rule_window_no_permission))
        },
    ) {
        AppFloatingPanel(
            title, icon, stringResource(com.joker.defthand.core.service.R.string.service_rule_overlay_minimize),
            onCollapse = onMinimize, onClose = onClose, contentKey = hasAuth to activity,
            headerModifier = LocalWindowGesture.current, modifier = Modifier.width(340.dp),
        ) {
            if (hasAuth && appId.isBlank()) {
                AppText(stringResource(WindowRes.string.impl_rule_window_empty), color = AppColors.onSurfaceSecondary)
            } else if (hasAuth) {
                CopyRow(stringResource(WindowRes.string.impl_rule_window_package_name), appId)
                CopyRow("Activity", activity)
            } else {
                AppText(stringResource(WindowRes.string.impl_rule_window_need_permission), color = AppColors.onSurface)
            }
        }
    }
}

/**
 * 规则信息与事件窗口的精简态。
 * @param icon 场景图标
 * @param text 当前页面或事件数
 */
@Composable
internal fun RuleBadge(icon: Int, text: String) {
    Row(
        Modifier.fillMaxWidth().height(SizeIconButton).then(LocalWindowGesture.current)
            .padding(horizontal = SpaceHorizontalSmall),
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CommonIcon(icon, size = SizeIconAction, tint = AppColors.onSurface)
        AppText(text, level = AppTextLevel.SECONDARY, color = AppColors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * 将页面信息复制到剪贴板。
 * @param label 字段名
 * @param value 当前值
 */
@Suppress("DEPRECATION")
@Composable
private fun CopyRow(label: String, value: String) {
    val clipboard = LocalClipboardManager.current
    Row(
        modifier = Modifier.fillMaxWidth().background(AppColors.surface, ShapeMedium).padding(SpacePaddingSmall),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            AppText(label, level = AppTextLevel.SECONDARY, color = AppColors.onSurfaceSecondary)
            AppText(value, color = AppColors.onSurface)
        }
        AppFloatingAction(CoreRes.drawable.ic_tabler_copy, stringResource(RuleRes.string.rule_overlay_copy) + label) { clipboard.setText(AnnotatedString(value)) }
    }
}

/**
 * 界面服务预览，展示具备权限时的包名与界面名。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun ActivityServicePermissionPreview() {
    AppTheme {
        ActivityOverlayWindow(
            hasAuth = true,
            appId = "com.example.demo",
            shortActivityId = ".MainActivity",
            onMinimize = {}, onClose = {},
        )
    }
}

/**
 * 界面服务预览，展示无权限时的提示状态。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun ActivityServiceNoPermissionPreview() {
    AppTheme {
        ActivityOverlayWindow(
            hasAuth = false,
            appId = "",
            shortActivityId = null,
            onMinimize = {}, onClose = {},
        )
    }
}
