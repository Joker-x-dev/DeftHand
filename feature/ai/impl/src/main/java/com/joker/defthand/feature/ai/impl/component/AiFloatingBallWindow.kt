package com.joker.defthand.feature.ai.impl.component

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.RadiusExtraLarge
import com.joker.defthand.core.designsystem.theme.RadiusLarge
import com.joker.defthand.core.designsystem.theme.RadiusMedium
import com.joker.defthand.core.designsystem.theme.ShapeCircle
import com.joker.defthand.core.designsystem.theme.SizeIconBadge
import com.joker.defthand.core.designsystem.theme.SizeIconCompact
import com.joker.defthand.core.designsystem.theme.SizeIconAction
import com.joker.defthand.core.designsystem.theme.SizeIconEntry
import com.joker.defthand.core.designsystem.theme.SizeIconPage
import com.joker.defthand.core.designsystem.theme.SizeTopBarControl
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.designsystem.theme.SpacePaddingSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXXLarge
import com.joker.defthand.core.designsystem.theme.squircleShape
import com.joker.defthand.core.designsystem.theme.SquircleWeightCapsule
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.service.window.WindowPalette
import com.joker.defthand.core.service.window.windowAccent
import com.joker.defthand.core.service.window.windowOnAccent
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.api.runtime.AiFloatingBallCardState
import com.joker.defthand.feature.ai.api.runtime.AiFloatingBallImage
import com.joker.defthand.feature.ai.api.runtime.AiFloatingBallMode
import com.joker.defthand.feature.ai.api.runtime.AiFloatingBallVoiceState
import com.joker.defthand.feature.ai.api.model.AiRunOutcome
import com.joker.defthand.feature.ai.api.model.AiRunSnapshot
import com.joker.defthand.feature.ai.api.model.PendingConfirm
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 悬浮球卡片回调集合。
 *
 * 覆盖层把卡片事件转成对运行时、任务控制与打开应用的操作；预览场景使用默认空实现。
 *
 * @param onCollapse 收起卡片
 * @param onSubmit 提交输入文本
 * @param onCaptureScreen 截取当前屏幕
 * @param onClearImage 移除待发送截图
 * @param onOpenApp 打开妙手主界面
 * @param onHide 关闭并隐藏悬浮球
 * @param onStop 停止当前任务
 * @param onPause 暂停当前任务
 * @param onResume 继续当前任务
 * @param onApprove 允许当前待确认操作
 * @param onReject 拒绝当前待确认操作
 * @author Joker.X
 */
internal data class AiFloatingBallCardActions(
    val onCollapse: () -> Unit = {},
    val onSubmit: (String) -> Unit = {},
    val onCaptureScreen: () -> Unit = {},
    val onClearImage: () -> Unit = {},
    val onOpenApp: () -> Unit = {},
    val onHide: () -> Unit = {},
    val onStop: () -> Unit = {},
    val onPause: () -> Unit = {},
    val onResume: () -> Unit = {},
    val onApprove: () -> Unit = {},
    val onReject: () -> Unit = {},
)

/**
 * 悬浮球与语音面板的视觉舞台。
 *
 * 舞台铺满屏幕；收起时由独立的触控代理窗口处理手势，展开时舞台本身可触摸并显示输入卡片。
 * 球按像素坐标定位，语音面板贴近球体并在空间不足时自动换边，提示以气泡或卡片内提示显示。
 *
 * @param bounds 球的屏幕矩形
 * @param uiState 语音面板状态
 * @param cancelArmed 手指是否上滑到取消区
 * @param running 是否有 Agent 任务正在运行
 * @param cardState 卡片展开状态
 * @param runSnapshot 当前任务快照
 * @param actions 卡片回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
internal fun AiFloatingBallWindow(
    bounds: AiFloatingBallBounds,
    uiState: AiFloatingBallVoiceState,
    cancelArmed: Boolean,
    running: Boolean,
    cardState: AiFloatingBallCardState = AiFloatingBallCardState(),
    runSnapshot: AiRunSnapshot = AiRunSnapshot(),
    actions: AiFloatingBallCardActions = AiFloatingBallCardActions(),
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val sizeDp = with(density) { bounds.size.toDp() }
    val cardExpanded = cardState.expanded
    val showPanel = !cardExpanded && (
        uiState.mode == AiFloatingBallMode.LISTENING ||
            uiState.mode == AiFloatingBallMode.FINISHING
        )
    val showNotice = !cardExpanded && uiState.mode == AiFloatingBallMode.NOTICE
    Box(modifier.fillMaxSize()) {
        if (showPanel || cardExpanded) {
            // 收音与卡片展开期间轻微压暗背景，让注意力回到悬浮球界面。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(WindowPalette.scrim),
            )
        }
        if (cardExpanded) {
            val backgroundInteraction = remember { MutableInteractionSource() }
            // 点击卡片外部收起；卡片本身消费点击，避免事件穿透到背景。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = backgroundInteraction,
                        indication = null,
                        onClick = actions.onCollapse,
                    ),
            )
        }
        if (bounds.size > 0 && !cardExpanded) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(bounds.left, bounds.top) }
                    .size(sizeDp),
                contentAlignment = Alignment.Center,
            ) {
                AiFloatingBallVisual(
                    mode = uiState.mode,
                    cancelArmed = cancelArmed,
                    running = running,
                    level = uiState.level,
                )
            }
        }
        when {
            cardExpanded -> FloatingBallCardOverlay(
                cardState = cardState,
                runSnapshot = runSnapshot,
                notice = uiState.message.takeIf { uiState.mode == AiFloatingBallMode.NOTICE },
                actions = actions,
            )
            showPanel -> AnchoredOverlay(bounds = bounds, maxPanelWidthDp = 300f) {
                VoicePanel(uiState = uiState, cancelArmed = cancelArmed)
            }
            showNotice && uiState.message.isNotBlank() -> AnchoredOverlay(bounds = bounds, maxPanelWidthDp = 240f) {
                NoticePill(message = uiState.message)
            }
        }
    }
}

/**
 * 悬浮球本体。
 *
 * 圆形球体在监听与任务运行期间显示呼吸光晕，取消区激活时整体转为错误色。
 *
 * @param mode 语音阶段
 * @param cancelArmed 是否处于取消区
 * @param running 是否有 Agent 任务运行中
 * @param level 归一化音量
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
internal fun AiFloatingBallVisual(
    mode: AiFloatingBallMode,
    cancelArmed: Boolean,
    running: Boolean,
    level: Float,
    modifier: Modifier = Modifier,
) {
    // 悬浮球是覆盖在其他应用之上的固定深色玻璃，不跟随应用浅色/深色主题。
    val primary = windowAccent()
    val error = WindowPalette.danger
    val onPrimary = windowOnAccent()
    val surface = WindowPalette.surface
    val activeColor = if (cancelArmed) error else primary
    val listening = mode == AiFloatingBallMode.LISTENING || mode == AiFloatingBallMode.FINISHING
    // 光晕强度同样由真实感知音量驱动，静默时回到静止基线。
    val voice = rememberVoiceWaveLevel(if (mode == AiFloatingBallMode.LISTENING) level else 0f)
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            // 外圈光晕：任务运行保留状态呼吸；语音监听只随实际音量扩张，不设置常驻定时动画。
            if (running && !listening) {
                drawCircle(
                    color = activeColor.copy(alpha = 0.30f),
                    radius = radius * 0.88f,
                )
                drawCircle(
                    color = activeColor.copy(alpha = 0.14f),
                    radius = radius * 0.93f,
                )
            }
            // 球体底色与描边。
            drawCircle(color = surface, radius = radius * 0.84f)
            drawCircle(
                color = activeColor.copy(alpha = if (cancelArmed) 0.95f else 0.72f),
                radius = radius * 0.84f,
                style = Stroke(width = 2.dp.toPx()),
            )
            // 收音声波环的尺寸与透明度跟随实际输入音量，不叠加常驻位移动画。
            if (mode == AiFloatingBallMode.LISTENING) {
                drawCircle(
                    color = activeColor.copy(alpha = 0.16f + 0.26f * voice),
                    radius = radius * (0.86f + 0.10f * voice),
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }
        }
        // 收起态使用通用助手图标，只有按住说话或识别中才切换为麦克风。
        val iconRes = when {
            cancelArmed -> CoreRes.drawable.ic_tabler_x
            mode == AiFloatingBallMode.LISTENING || mode == AiFloatingBallMode.FINISHING ->
                AiRes.drawable.ic_tabler_microphone
            else -> AiImplRes.drawable.ic_tabler_ai_agent
        }
        Box(
            modifier = Modifier
                .fillMaxSize(0.54f)
                .clip(ShapeCircle)
                .background(activeColor),
            contentAlignment = Alignment.Center,
        ) {
            CommonIcon(
                resId = iconRes,
                contentDescription = stringResource(AiRes.string.ai_floating_ball),
                size = SizeIconPage,
                tint = onPrimary,
            )
        }
    }
}

/**
 * 跟随悬浮球位置的浮层容器。
 *
 * 面板优先放在球的上方，上方空间不足时改到下方；水平方向相对球居中并限制在屏幕边距内。
 *
 * @param bounds 球的屏幕矩形
 * @param maxPanelWidthDp 面板最大宽度（dp）
 * @param content 面板内容
 * @author Joker.X
 */
@Composable
private fun AnchoredOverlay(
    bounds: AiFloatingBallBounds,
    maxPanelWidthDp: Float,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    Layout(content = content, modifier = Modifier.fillMaxSize()) { measurables, constraints ->
        val margin = with(density) { SpaceHorizontalMedium.roundToPx() }
        val gap = with(density) { SpaceHorizontalSmall.roundToPx() }
        val maxWidth = minOf(
            (constraints.maxWidth - margin * 2).coerceAtLeast(0),
            with(density) { maxPanelWidthDp.dp.roundToPx() },
        )
        val placeable = measurables.first().measure(Constraints(maxWidth = maxWidth))
        val screenWidth = constraints.maxWidth
        val screenHeight = constraints.maxHeight
        val x = (bounds.centerX - placeable.width / 2f).roundToInt()
            .coerceIn(margin, (screenWidth - placeable.width - margin).coerceAtLeast(margin))
        val above = bounds.top - gap - placeable.height
        val y = if (above >= margin) {
            above
        } else {
            (bounds.bottom + gap).coerceAtMost((screenHeight - placeable.height - margin).coerceAtLeast(margin))
        }
        layout(screenWidth, screenHeight) {
            placeable.place(x, y)
        }
    }
}

/**
 * 悬浮球语音面板。
 *
 * 展示实时识别文本、音量波形与松手后的行为；取消区激活时边框与文字切换为错误色。
 *
 * @param uiState 语音状态
 * @param cancelArmed 是否处于取消区
 * @author Joker.X
 */
@Composable
private fun VoicePanel(uiState: AiFloatingBallVoiceState, cancelArmed: Boolean) {
    val error = WindowPalette.danger
    val shape = squircleShape(RadiusExtraLarge)
    val accent = if (cancelArmed) error else windowAccent()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(WindowPalette.surface)
            .border(
                width = 1.5.dp,
                color = if (cancelArmed) error else WindowPalette.border,
                shape = shape,
            )
            .padding(horizontal = SpacePaddingLarge, vertical = SpacePaddingMedium),
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
        ) {
            Box(
                modifier = Modifier
                    .size(SizeIconBadge)
                    .clip(ShapeCircle)
                    .background(accent),
            )
            AppText(
                text = when {
                    uiState.mode == AiFloatingBallMode.FINISHING -> stringResource(AiRes.string.ai_floating_ball_finishing)
                    cancelArmed -> stringResource(AiRes.string.ai_floating_ball_release_cancel_title)
                    else -> stringResource(AiRes.string.ai_floating_ball_listening)
                },
                level = AppTextLevel.CAPTION,
                color = if (cancelArmed) error else WindowPalette.onSurfaceSecondary,
                modifier = Modifier.weight(1f),
            )
        }
        if (uiState.mode == AiFloatingBallMode.FINISHING) {
            AppText(
                text = uiState.partial.ifBlank { stringResource(AiRes.string.ai_floating_ball_finishing) },
                level = AppTextLevel.BODY,
                color = WindowPalette.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
            ) {
                FloatingBallSpinner(modifier = Modifier.size(SizeIconCompact))
                AppText(
                    text = stringResource(AiRes.string.ai_floating_ball_finishing),
                    level = AppTextLevel.LABEL,
                    color = WindowPalette.onSurfaceSecondary,
                )
            }
        } else {
            AppText(
                text = uiState.partial.ifBlank { stringResource(AiRes.string.ai_floating_ball_speak_hint) },
                level = AppTextLevel.BODY,
                color = if (uiState.partial.isBlank() || cancelArmed) {
                    WindowPalette.onSurfaceSecondary
                } else {
                    WindowPalette.onSurface
                },
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            VoiceLevelBars(
                level = uiState.level,
                color = accent,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SizeIconPage),
            )
            AppText(
                text = stringResource(
                    if (cancelArmed) AiRes.string.ai_floating_ball_cancel_hint else AiRes.string.ai_floating_ball_send_hint,
                ),
                level = AppTextLevel.LABEL,
                color = if (cancelArmed) error else WindowPalette.onSurfaceSecondary,
            )
        }
    }
}

/**
 * 悬浮球提示气泡。
 *
 * @param message 提示文案
 * @author Joker.X
 */
@Composable
private fun NoticePill(message: String) {
    val shape = squircleShape(RadiusLarge)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(WindowPalette.surface)
            .border(1.dp, WindowPalette.border, shape)
            .padding(horizontal = SpacePaddingLarge, vertical = SpaceVerticalSmall),
    ) {
        AppText(
            text = message,
            level = AppTextLevel.CAPTION,
            color = WindowPalette.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 语音波形：柱条高度随归一化输入音量变化，静音时回落到低基线。
 *
 * @param level 归一化音量
 * @param color 柱条颜色
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
private fun VoiceLevelBars(
    level: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    // 感知音量带快起慢落包络，静音时只保留低柱基线。
    val voice = rememberVoiceWaveLevel(level)
    Canvas(modifier) {
        val barCount = 18
        val spacing = size.width / barCount
        val barWidth = (spacing * 0.45f).coerceAtLeast(1f)
        for (index in 0 until barCount) {
            val centered = (index - (barCount - 1) / 2f) / ((barCount - 1) / 2f)
            val profile = 1f - 0.55f * kotlin.math.abs(centered)
            val factor = 0.16f + 0.84f * voice * profile
            val barHeight = size.height * factor
            drawRoundRect(
                color = color.copy(alpha = 0.55f + 0.45f * voice * profile),
                topLeft = Offset(spacing * index + (spacing - barWidth) / 2f, (size.height - barHeight) / 2f),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}
/**
 * 识别中的旋转指示器。
 *
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
private fun FloatingBallSpinner(modifier: Modifier = Modifier) {
    val color = windowAccent()
    val transition = rememberInfiniteTransition(label = "aiFloatingBallSpinner")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "aiFloatingBallSpinnerAngle",
    )
    Canvas(modifier) {
        val stroke = 2.dp.toPx()
        drawArc(
            color = color.copy(alpha = 0.25f),
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawArc(
            color = color,
            startAngle = angle,
            sweepAngle = 110f,
            useCenter = false,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}

/**
 * 点击展开的悬浮球卡片浮层。
 *
 * 卡片位于屏幕上方居中区域，避开常见输入法区域；点击外部收起。
 *
 * @param cardState 卡片状态
 * @param runSnapshot 当前任务快照
 * @param notice 卡片内提示文案
 * @param actions 卡片回调
 * @author Joker.X
 */
@Composable
private fun FloatingBallCardOverlay(
    cardState: AiFloatingBallCardState,
    runSnapshot: AiRunSnapshot,
    notice: String?,
    actions: AiFloatingBallCardActions,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = SpacePaddingMedium).padding(top = SpaceVerticalXXLarge * 2),
        contentAlignment = Alignment.TopCenter,
    ) {
        FloatingBallCard(
            cardState = cardState,
            runSnapshot = runSnapshot,
            notice = notice,
            actions = actions,
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth(),
        )
    }
}

/**
 * 悬浮球展开卡片。
 *
 * 展示任务状态、待确认动作、任务控制、快捷动作、截图预览与文本输入。
 *
 * @param cardState 卡片状态
 * @param runSnapshot 当前任务快照
 * @param notice 卡片内提示文案
 * @param actions 卡片回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
private fun FloatingBallCard(
    cardState: AiFloatingBallCardState,
    runSnapshot: AiRunSnapshot,
    notice: String?,
    actions: AiFloatingBallCardActions,
    modifier: Modifier = Modifier,
) {
    val accent = windowAccent()
    val pendingConfirm = runSnapshot.pendingConfirm
    val statusTitle: String
    val detail: String
    val statusColor: Color
    when {
        pendingConfirm != null -> {
            statusTitle = stringResource(AiRes.string.ai_floating_ball_card_waiting)
            detail = runSnapshot.task
            statusColor = WindowPalette.danger
        }
        runSnapshot.paused -> {
            statusTitle = stringResource(AiRes.string.ai_floating_ball_card_paused)
            detail = runSnapshot.task.ifBlank { runSnapshot.message.orEmpty() }
            statusColor = WindowPalette.onSurfaceSecondary
        }
        runSnapshot.running -> {
            statusTitle = runSnapshot.message?.takeIf { it.isNotBlank() }
                ?: stringResource(AiRes.string.ai_floating_ball_card_running)
            detail = runSnapshot.task.ifBlank { runSnapshot.lastToolSummary.orEmpty() }
            statusColor = accent
        }
        runSnapshot.outcome == AiRunOutcome.SUCCESS -> {
            statusTitle = stringResource(AiRes.string.ai_floating_ball_card_done)
            detail = runSnapshot.task.ifBlank { runSnapshot.message.orEmpty() }
            statusColor = WindowPalette.success
        }
        runSnapshot.outcome == AiRunOutcome.FAILURE -> {
            statusTitle = stringResource(AiRes.string.ai_floating_ball_card_failed)
            detail = runSnapshot.task.ifBlank { runSnapshot.message.orEmpty() }
            statusColor = WindowPalette.danger
        }
        else -> {
            statusTitle = stringResource(AiRes.string.ai_floating_ball_card_title)
            detail = stringResource(AiRes.string.ai_floating_ball_card_idle_hint)
            statusColor = accent
        }
    }
    val shape = squircleShape(RadiusExtraLarge)
    val cardInteraction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .clip(shape)
            .background(WindowPalette.surface)
            .border(1.dp, WindowPalette.border, shape)
            .clickable(interactionSource = cardInteraction, indication = null, onClick = {})
            .padding(SpacePaddingLarge),
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
        ) {
            Box(
                modifier = Modifier
                    .size(SizeIconBadge)
                    .clip(ShapeCircle)
                    .background(statusColor),
            )
            AppText(
                text = statusTitle,
                level = AppTextLevel.CAPTION,
                color = WindowPalette.onSurfaceSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            CardIconButton(
                iconRes = CoreRes.drawable.ic_tabler_x,
                contentDescription = stringResource(AiRes.string.ai_floating_ball),
                onClick = actions.onCollapse,
            )
        }
        if (detail.isNotBlank()) {
            AppText(
                text = detail,
                level = AppTextLevel.BODY,
                color = WindowPalette.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!notice.isNullOrBlank()) {
            AppText(
                text = notice,
                level = AppTextLevel.LABEL,
                color = WindowPalette.danger,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (pendingConfirm != null) {
            ConfirmBox(description = pendingConfirm.description, onAllow = actions.onApprove, onReject = actions.onReject)
        }
        if (runSnapshot.running || runSnapshot.paused) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (runSnapshot.paused) {
                    CardActionChip(text = stringResource(AiRes.string.ai_floating_ball_card_resume), onClick = actions.onResume, accent = true)
                } else {
                    CardActionChip(text = stringResource(AiRes.string.ai_floating_ball_card_pause), onClick = actions.onPause)
                }
                CardActionChip(text = stringResource(AiRes.string.ai_floating_ball_card_stop), onClick = actions.onStop, danger = true)
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CardActionChip(
                text = stringResource(
                    if (cardState.capturing) {
                        AiRes.string.ai_floating_ball_card_capturing
                    } else {
                        AiRes.string.ai_floating_ball_card_ask_screen
                    },
                ),
                onClick = actions.onCaptureScreen,
                enabled = !cardState.capturing && !cardState.submitting,
            )
            CardActionChip(text = stringResource(AiRes.string.ai_floating_ball_card_open_app), onClick = actions.onOpenApp)
            CardActionChip(text = stringResource(AiRes.string.ai_floating_ball_card_hide), onClick = actions.onHide)
        }
        val image = cardState.pendingImage
        if (image != null) {
            ScreenshotPreview(image = image, onRemove = actions.onClearImage)
        }
        CardInputRow(
            steer = runSnapshot.running || runSnapshot.paused || pendingConfirm != null,
            submitting = cardState.submitting,
            hasImage = image != null,
            onSubmit = actions.onSubmit,
        )
    }
}

/**
 * 卡片圆形图标按钮。
 *
 * @param iconRes 图标资源
 * @param contentDescription 无障碍描述
 * @param onClick 点击回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
private fun CardIconButton(
    iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.92f else 1f, label = "cardIconScale")
    Box(
        modifier = modifier
            .size(SizeTopBarControl)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(ShapeCircle)
            .background(if (pressed) WindowPalette.card.copy(alpha = 0.28f) else Color.Transparent)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        CommonIcon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            size = SizeIconAction,
            tint = WindowPalette.onSurface,
        )
    }
}

/**
 * 敏感操作确认区。
 *
 * @param description 操作描述
 * @param onAllow 允许回调
 * @param onReject 拒绝回调
 * @author Joker.X
 */
@Composable
private fun ConfirmBox(description: String, onAllow: () -> Unit, onReject: () -> Unit) {
    val shape = squircleShape(RadiusLarge)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(WindowPalette.danger.copy(alpha = 0.12f))
            .border(1.dp, WindowPalette.danger.copy(alpha = 0.4f), shape)
            .padding(SpacePaddingMedium),
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
    ) {
        AppText(
            text = description,
            level = AppTextLevel.BODY,
            color = WindowPalette.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall)) {
            CardActionChip(text = stringResource(AiRes.string.ai_floating_ball_card_reject), onClick = onReject, danger = true)
            CardActionChip(text = stringResource(AiRes.string.ai_floating_ball_card_allow), onClick = onAllow, accent = true)
        }
    }
}

/**
 * 卡片操作按钮。
 *
 * @param text 按钮文案
 * @param onClick 点击回调
 * @param modifier 修饰符
 * @param accent 是否使用主题强调色
 * @param danger 是否使用危险色
 * @param enabled 是否可点击
 * @author Joker.X
 */
@Composable
private fun CardActionChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    danger: Boolean = false,
    enabled: Boolean = true,
) {
    val background = when {
        danger -> WindowPalette.danger.copy(alpha = 0.18f)
        accent -> windowAccent()
        else -> WindowPalette.card
    }
    val foreground = when {
        !enabled -> WindowPalette.onSurfaceSecondary
        danger -> WindowPalette.danger
        accent -> windowOnAccent()
        else -> WindowPalette.onSurface
    }
    val interaction = remember { MutableInteractionSource() }
    val shape = squircleShape(RadiusMedium)
    Box(
        modifier = modifier
            .clip(shape)
            .background(background)
            .border(1.dp, if (danger) WindowPalette.danger.copy(alpha = 0.35f) else WindowPalette.border, shape)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = SpacePaddingMedium, vertical = SpaceVerticalSmall),
        contentAlignment = Alignment.Center,
    ) {
        AppText(
            text = text,
            level = AppTextLevel.LABEL,
            color = foreground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 输入区待发送截图预览。
 *
 * @param image 截图附件
 * @param onRemove 移除回调
 * @author Joker.X
 */
@Composable
private fun ScreenshotPreview(image: AiFloatingBallImage, onRemove: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(squircleShape(RadiusLarge))
            .background(WindowPalette.card)
            .padding(SpacePaddingSmall),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
    ) {
        ScreenshotThumbnail(
            image = image,
            modifier = Modifier.size(width = 56.dp, height = 72.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall),
        ) {
            AppText(
                text = stringResource(AiRes.string.ai_floating_ball_card_screenshot_ready),
                level = AppTextLevel.LABEL,
                color = WindowPalette.onSurface,
            )
            AppText(
                text = image.displayName,
                level = AppTextLevel.LABEL,
                color = WindowPalette.onSurfaceSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        CardIconButton(
            iconRes = CoreRes.drawable.ic_tabler_x,
            contentDescription = stringResource(AiRes.string.ai_floating_ball_card_remove_screenshot),
            onClick = onRemove,
        )
    }
}

/**
 * 截图缩略图。
 *
 * @param image 截图附件
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
private fun ScreenshotThumbnail(image: AiFloatingBallImage, modifier: Modifier = Modifier) {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, image.dataUrl) {
        value = withContext(Dispatchers.Default) { decodeImageBitmap(image.dataUrl) }
    }
    Box(
        modifier = modifier
            .clip(squircleShape(RadiusMedium))
            .background(WindowPalette.surfaceDeep),
        contentAlignment = Alignment.Center,
    ) {
        val current = bitmap
        if (current != null) {
            Image(
                bitmap = current,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            CommonIcon(
                resId = AiRes.drawable.ic_tabler_photo,
                contentDescription = null,
                size = SizeIconEntry,
                tint = WindowPalette.onSurfaceSecondary,
            )
        }
    }
}

/**
 * 解码截图 data URL 为位图。
 *
 * @param dataUrl 图片 data URL
 * @return 解码后的图片，失败时为 null
 */
private fun decodeImageBitmap(dataUrl: String): ImageBitmap? {
    val comma = dataUrl.indexOf(',')
    if (comma < 0) return null
    return runCatching {
        val bytes = Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }.getOrNull()
}

/**
 * 卡片输入行。
 *
 * 支持文本输入、输入法发送动作与发送按钮；提交后由运行时决定是否收起卡片。
 *
 * @param steer 是否作为补充指令输入
 * @param submitting 是否正在提交
 * @param hasImage 是否有待发送截图
 * @param onSubmit 提交回调
 * @author Joker.X
 */
@Composable
private fun CardInputRow(
    steer: Boolean,
    submitting: Boolean,
    hasImage: Boolean,
    onSubmit: (String) -> Unit,
) {
    val textState = rememberTextFieldState()
    val text = textState.text.toString()
    val focusManager = LocalFocusManager.current
    val interaction = remember { MutableInteractionSource() }
    val accent = windowAccent()
    val textStyle = AppTextStyles.body2
    val placeholder = stringResource(
        if (steer) {
            AiRes.string.ai_floating_ball_card_steer_placeholder
        } else {
            AiRes.string.ai_floating_ball_card_placeholder
        },
    )
    val canSend = !submitting && (text.isNotBlank() || hasImage)
    val send = {
        if (canSend) {
            val value = textState.text.toString().trim()
            focusManager.clearFocus()
            onSubmit(value)
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
    ) {
        BasicTextField(
            state = textState,
            modifier = Modifier.weight(1f),
            textStyle = textStyle.copy(color = WindowPalette.onSurface),
            cursorBrush = SolidColor(accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            onKeyboardAction = KeyboardActionHandler { send() },
            lineLimits = TextFieldLineLimits.SingleLine,
            decorator = TextFieldDecorator { innerTextField ->
                val shape = squircleShape(RadiusLarge)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(WindowPalette.card)
                        .border(1.dp, WindowPalette.border, shape)
                        .padding(horizontal = SpacePaddingLarge, vertical = SpaceVerticalSmall),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (text.isEmpty()) {
                        AppText(
                            text = placeholder,
                            level = AppTextLevel.BODY,
                            color = WindowPalette.onSurfaceSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
            },
        )
        val sendShape = squircleShape(RadiusLarge, SquircleWeightCapsule)
        Box(
            modifier = Modifier
                .height(SizeTopBarControl)
                .clip(sendShape)
                .background(if (canSend) accent else WindowPalette.switchTrackOff)
                .clickable(interactionSource = interaction, indication = null, enabled = canSend, onClick = send)
                .padding(horizontal = SpacePaddingLarge),
            contentAlignment = Alignment.Center,
        ) {
            if (submitting) {
                FloatingBallSpinner(modifier = Modifier.size(SizeIconCompact))
            } else {
                AppText(
                    text = stringResource(AiRes.string.ai_floating_ball_card_send),
                    level = AppTextLevel.LABEL,
                    color = if (canSend) windowOnAccent() else WindowPalette.onSurfaceSecondary,
                )
            }
        }
    }
}

/**
 * 预览舞台：固定画布中把球放在右侧中上部。
 *
 * @param uiState 语音状态
 * @param cancelArmed 是否处于取消区
 * @param running 是否有任务运行中
 * @param cardState 卡片状态
 * @param runSnapshot 任务快照
 * @param height 预览画布高度
 * @author Joker.X
 */
@Composable
private fun FloatingBallPreviewFrame(
    uiState: AiFloatingBallVoiceState = AiFloatingBallVoiceState(),
    cancelArmed: Boolean = false,
    running: Boolean = false,
    cardState: AiFloatingBallCardState = AiFloatingBallCardState(),
    runSnapshot: AiRunSnapshot = AiRunSnapshot(),
    height: Dp = 360.dp,
) {
    AppTheme {
        val density = LocalDensity.current
        val bounds = with(density) {
            AiFloatingBallBounds(
                left = 272.dp.roundToPx(),
                top = 140.dp.roundToPx(),
                size = 64.dp.roundToPx(),
            )
        }
        Box(
            modifier = Modifier
                .size(width = 360.dp, height = height)
                .background(WindowPalette.surfaceDeep),
        ) {
            AiFloatingBallWindow(
                bounds = bounds,
                uiState = uiState,
                cancelArmed = cancelArmed,
                running = running,
                cardState = cardState,
                runSnapshot = runSnapshot,
            )
        }
    }
}

/**
 * 悬浮球空闲态深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun AiFloatingBallIdlePreview() {
    FloatingBallPreviewFrame(uiState = AiFloatingBallVoiceState())
}

/**
 * 悬浮球监听态深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun AiFloatingBallListeningPreview() {
    FloatingBallPreviewFrame(
        uiState = AiFloatingBallVoiceState(
            mode = AiFloatingBallMode.LISTENING,
            partial = "帮我打开设置，找到蓝牙并打开",
            level = 0.65f,
        ),
    )
}

/**
 * 悬浮球取消区深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun AiFloatingBallCancelPreview() {
    FloatingBallPreviewFrame(
        uiState = AiFloatingBallVoiceState(
            mode = AiFloatingBallMode.LISTENING,
            partial = "帮我打开设置，找到蓝牙并打开",
            level = 0.5f,
        ),
        cancelArmed = true,
    )
}

/**
 * 悬浮球识别中深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun AiFloatingBallFinishingPreview() {
    FloatingBallPreviewFrame(
        uiState = AiFloatingBallVoiceState(
            mode = AiFloatingBallMode.FINISHING,
            partial = "帮我打开设置",
        ),
    )
}

/**
 * 悬浮球提示深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun AiFloatingBallNoticePreview() {
    FloatingBallPreviewFrame(
        uiState = AiFloatingBallVoiceState(
            mode = AiFloatingBallMode.NOTICE,
            message = "已发送：帮我打开设置",
        ),
    )
}
/**
 * 悬浮球卡片空闲态深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun AiFloatingBallCardIdlePreview() {
    FloatingBallPreviewFrame(
        cardState = AiFloatingBallCardState(expanded = true),
        height = 620.dp,
    )
}

/**
 * 悬浮球卡片执行态深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun AiFloatingBallCardRunningPreview() {
    FloatingBallPreviewFrame(
        running = true,
        cardState = AiFloatingBallCardState(expanded = true),
        runSnapshot = AiRunSnapshot(
            running = true,
            task = "帮我打开设置并打开蓝牙",
            message = "正在执行：点击元素",
            currentTool = "tap_element",
            lastToolSummary = "已点击「搜索」",
        ),
        height = 620.dp,
    )
}

/**
 * 悬浮球卡片确认态深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun AiFloatingBallCardConfirmPreview() {
    FloatingBallPreviewFrame(
        running = true,
        cardState = AiFloatingBallCardState(expanded = true),
        runSnapshot = AiRunSnapshot(
            running = true,
            task = "给张三发消息",
            message = "等待你确认操作",
            pendingConfirm = PendingConfirm(5, "向“张三”发送消息"),
        ),
        height = 620.dp,
    )
}
