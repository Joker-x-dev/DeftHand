package com.joker.defthand.feature.rule.impl.component

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.feature.rule.impl.service.RuleAccessibilityService
import com.joker.defthand.core.service.window.LocalWindowGesture
import com.joker.defthand.core.service.window.WindowPalette
import com.joker.defthand.core.service.window.windowAccent
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 快照按钮悬浮窗内容。
 *
 * 圆形按钮，颜色随无障碍通道连接状态变化；手势由基类注入的 [LocalWindowGesture] 处理，
 * 本组件只负责绘制状态。
 *
 * @author Joker.X
 */
@Composable
fun SnapshotButtonWindow() {
    // 无障碍通道是否已连接，决定按钮配色。
    val running by RuleAccessibilityService.isRunning.collectAsState()
    SnapshotButtonCard(running = running)
}

/**
 * 快照按钮卡片。
 *
 * @param running 无障碍通道是否已连接
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
private fun SnapshotButtonCard(
    running: Boolean,
    modifier: Modifier = Modifier,
) {
    // 通道已连接时用强调色图标提示可用，未连接时回落为次要文字色
    val containerColor = if (running) WindowPalette.surface else WindowPalette.surfaceDeep
    val contentColor = if (running) windowAccent() else WindowPalette.onSurfaceSecondary
    // Card 使用 colors 自定义视觉，保留 COUI Card 以保持现有观感。
    Card(
        modifier = modifier
            .size(44.dp)
            .then(LocalWindowGesture.current),
        cornerRadius = 22.dp,
        insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(color = containerColor, contentColor = contentColor),
    ) {
        CommonIcon(
            painter = painterResource(CoreRes.drawable.ic_tabler_focus_centered),
            contentDescription = stringResource(RuleRes.string.rule_snapshot_button),
            size = 22.dp,
            tint = contentColor,
        )
    }
}

/**
 * 快照按钮浅色预览，展示通道已连接状态。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun SnapshotButtonConnectedPreviewDark() {
    AppTheme(darkTheme = true) {
        SnapshotButtonCard(running = true)
    }
}

/**
 * 快照按钮浅色预览，展示通道未连接状态。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun SnapshotButtonDisconnectedPreviewDark() {
    AppTheme(darkTheme = true) {
        SnapshotButtonCard(running = false)
    }
}
