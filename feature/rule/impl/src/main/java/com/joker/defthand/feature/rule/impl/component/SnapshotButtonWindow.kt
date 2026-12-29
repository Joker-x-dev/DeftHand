package com.joker.defthand.feature.rule.impl.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.service.window.LocalWindowGesture
import com.joker.defthand.core.ui.component.floating.AppFloatingStage
import com.joker.defthand.core.ui.component.floating.FloatingBallSize
import com.joker.defthand.feature.rule.api.R as RuleRes
import com.joker.defthand.feature.rule.impl.service.RuleAccessibilityService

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
    SnapshotStage(running, {}, LocalWindowGesture.current, systemWindow = true)
}

/**
 * 抓取按钮的统一舞台，采集前立即隐藏，防止截图包含过渡帧。
 * @param running 通道是否可用
 * @param onCapture 点击采集
 * @param gesture 拖动与长按手势
 * @param systemWindow 是否由系统窗口定位
 * @param hidden 是否正在采集
 */
@Composable
fun SnapshotStage(
    running: Boolean,
    onCapture: () -> Unit,
    gesture: Modifier,
    systemWindow: Boolean = false,
    hidden: Boolean = false,
) {
    AppFloatingStage(
        false, onCapture, systemWindow = systemWindow,
        dimWhenIdle = true, tuckWhenIdle = true,
        modifier = Modifier.drawWithContent { if (!hidden) drawContent() },
        compact = { SnapshotButtonCard(running, gesture) },
    ) {}
}

/**
 * 快照按钮卡片。
 *
 * @param running 无障碍通道是否已连接
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
fun SnapshotButtonCard(
    running: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(modifier.size(FloatingBallSize), contentAlignment = Alignment.Center) {
        CommonIcon(
            CoreRes.drawable.ic_tabler_focus_centered, stringResource(RuleRes.string.rule_snapshot_button),
            tint = if (running) AppColors.primary else AppColors.onSurfaceSecondary,
        )
    }
}

/**
 * 快照按钮预览，展示通道已连接状态。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun SnapshotButtonConnectedPreview() {
    AppTheme {
        SnapshotStage(true, {}, Modifier, systemWindow = true)
    }
}

/**
 * 快照按钮预览，展示通道未连接状态。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun SnapshotButtonDisconnectedPreview() {
    AppTheme {
        SnapshotStage(false, {}, Modifier, systemWindow = true)
    }
}
