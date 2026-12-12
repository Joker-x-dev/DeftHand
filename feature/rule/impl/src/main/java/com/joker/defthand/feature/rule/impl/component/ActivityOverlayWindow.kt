package com.joker.defthand.feature.rule.impl.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.RadiusSmall
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingSmall
import com.joker.defthand.core.service.window.WindowPalette
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 界面服务悬浮窗内容。
 *
 * 展示当前顶层应用的包名与界面名，并支持逐行复制；无权限时不展示具体信息。
 *
 * @param hasAuth 是否具备读取界面信息的权限
 * @param appId 当前顶层应用包名
 * @param shortActivityId 去掉包名前缀的界面名
 * @param title 标题文本
 * @param titleSlot 标题栏内容槽，由服务提供以复用关闭标题栏
 * @author Joker.X
 */
@Composable
fun ActivityOverlayWindow(
    hasAuth: Boolean,
    appId: String,
    shortActivityId: String?,
    title: String,
    titleSlot: @Composable (String) -> Unit,
) {
    // Card 使用 colors 自定义视觉，保留 COUI Card 以保持现有观感。
    Card(
        cornerRadius = RadiusSmall,
        insideMargin = PaddingValues(SpacePaddingSmall),
        colors = CardDefaults.defaultColors(color = WindowPalette.surface),
    ) {
        Column(modifier = Modifier.width(IntrinsicSize.Max)) {
            titleSlot(title)
            if (hasAuth) {
                CopyableRow(text = appId.ifBlank { "null" })
                CopyableRow(
                    text = shortActivityId ?: "null",
                    color = WindowPalette.onSurfaceSecondary,
                )
            }
        }
    }
}

/**
 * 可复制的文本行。
 *
 * @param text 文本内容
 * @param color 文本颜色
 * @author Joker.X
 */
@Composable
private fun CopyableRow(text: String, color: Color = Color.Unspecified) {
    val clipboard = LocalClipboardManager.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        AppText(
            text = text,
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(start = SpaceHorizontalXSmall),
            level = AppTextLevel.LABEL,
            color = color,
        )
        Spacer(modifier = Modifier.width(SpaceHorizontalXSmall))
        CommonIcon(
            painter = painterResource(CoreRes.drawable.ic_tabler_copy),
            contentDescription = stringResource(RuleRes.string.rule_overlay_copy),
            modifier = Modifier
                .clickable { clipboard.setText(AnnotatedString(text)) }
                .size(16.dp),
            tint = WindowPalette.onSurfaceSecondary,
        )
    }
}

/**
 * 界面服务浅色预览，展示具备权限时的包名与界面名。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun ActivityServicePermissionPreviewDark() {
    AppTheme(darkTheme = true) {
        ActivityOverlayWindow(
            hasAuth = true,
            appId = "com.example.demo",
            shortActivityId = ".MainActivity",
            title = stringResource(RuleRes.string.rule_activity_service),
            titleSlot = { AppText(text = it, level = AppTextLevel.LABEL) },
        )
    }
}

/**
 * 界面服务浅色预览，展示无权限时的提示状态。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun ActivityServiceNoPermissionPreviewDark() {
    AppTheme(darkTheme = true) {
        ActivityOverlayWindow(
            hasAuth = false,
            appId = "",
            shortActivityId = null,
            title = stringResource(RuleRes.string.rule_activity_service_no_permission),
            titleSlot = { AppText(text = it, level = AppTextLevel.LABEL) },
        )
    }
}
