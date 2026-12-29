package com.joker.defthand.feature.ai.impl.component

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.RadiusExtraLarge
import com.joker.defthand.core.designsystem.theme.RadiusLarge
import com.joker.defthand.core.designsystem.theme.RadiusMedium
import com.joker.defthand.core.designsystem.theme.ShapeCircle
import com.joker.defthand.core.designsystem.theme.SizeIconAction
import com.joker.defthand.core.designsystem.theme.SizeIconBadge
import com.joker.defthand.core.designsystem.theme.SizeIconCompact
import com.joker.defthand.core.designsystem.theme.SizeIconEntry
import com.joker.defthand.core.designsystem.theme.SizeIconPage
import com.joker.defthand.core.designsystem.theme.SizeTopBarControl
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.designsystem.theme.SpacePaddingSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.theme.squircleShape
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.service.window.windowAccent
import com.joker.defthand.core.ui.component.floating.floatingShadow
import com.joker.defthand.core.ui.component.floating.floatingSurfaceColor
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.api.model.AiRunOutcome
import com.joker.defthand.feature.ai.api.model.AiRunSnapshot
import com.joker.defthand.feature.ai.api.model.PendingConfirm
import com.joker.defthand.feature.ai.api.runtime.AiFloatingBallCardState
import com.joker.defthand.feature.ai.api.runtime.AiFloatingBallImage
import com.joker.defthand.feature.ai.api.runtime.AiFloatingBallMode
import com.joker.defthand.feature.ai.api.runtime.AiFloatingBallVoiceState
import kotlin.math.roundToInt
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
data class AiFloatingBallCardActions(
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
 * @param onVoiceVisibilityChanged 同步语音蒙版的触摸状态
 * @param proxyPressed 外部触摸代理的按压状态
 * @param onCompactBounds 紧凑态触摸代理矩形
 * @param bounds 球的屏幕矩形
 * @param uiState 语音面板状态
 * @param cancelArmed 手指是否上滑到取消区
 * @param running 是否有 Agent 任务正在运行
 * @param cardState 卡片展开状态
 * @param runSnapshot 当前任务快照
 * @param actions 卡片回调
 * @param onCompactBounds 同步收起态触摸区域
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
    onVoiceVisibilityChanged: (Boolean) -> Unit = {},
    proxyPressed: Boolean = false,
    onCompactBounds: ((IntRect) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val cardExpanded = cardState.expanded
    if (bounds.size <= 0) return
    AssistantStage(
        expanded = cardExpanded,
        busy = running || runSnapshot.paused || runSnapshot.pendingConfirm != null,
        paused = runSnapshot.paused,
        confirming = runSnapshot.pendingConfirm != null,
        attached = cardState.pendingImage != null,
        cancelArmed = cancelArmed,
        onExpand = {},
        modifier = modifier.fillMaxSize(),
        onCollapse = actions.onCollapse,
        voice = uiState,
        anchorCenter = Offset(bounds.centerX, bounds.centerY),
        proxyPressed = proxyPressed,
        onVoiceVisibilityChanged = onVoiceVisibilityChanged,
        onCompactBounds = onCompactBounds,
    ) {
        FloatingBallCard(
            cardState, runSnapshot,
            uiState.message.takeIf { uiState.mode == AiFloatingBallMode.NOTICE },
            actions, Modifier.fillMaxWidth(),
        )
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
internal fun AnchoredOverlay(
    bounds: IntRect,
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
        val x = (bounds.center.x - placeable.width / 2f).roundToInt()
            .coerceIn(margin, (screenWidth - placeable.width - margin).coerceAtLeast(margin))
        val above = bounds.top - gap - placeable.height
        val y = if (bounds.center.y >= screenHeight / 2 && above >= margin) {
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
fun VoicePanel(uiState: AiFloatingBallVoiceState, cancelArmed: Boolean) {
    val error = AppColors.error
    val radius by animateDpAsState(
        if (uiState.mode == AiFloatingBallMode.FINISHING) RadiusLarge else RadiusExtraLarge,
        tween(240), label = "voiceRadius",
    )
    val shape = squircleShape(radius)
    val accent = if (cancelArmed) error else windowAccent()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .floatingShadow(shape)
            .clip(shape)
            .background(floatingSurfaceColor())
            .border(
                width = 1.5.dp,
                color = if (cancelArmed) error else AppColors.outline,
                shape = shape,
            )
            .animateContentSize(tween(240))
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
                color = if (cancelArmed) error else AppColors.onSurfaceSecondary,
                modifier = Modifier.weight(1f),
            )
        }
        if (uiState.mode == AiFloatingBallMode.FINISHING) {
            AppText(
                text = uiState.partial.ifBlank { stringResource(AiRes.string.ai_floating_ball_finishing) },
                level = AppTextLevel.BODY,
                color = AppColors.onSurface,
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
                    color = AppColors.onSurfaceSecondary,
                )
            }
        } else {
            AppText(
                text = uiState.partial.ifBlank { stringResource(AiRes.string.ai_floating_ball_speak_hint) },
                level = AppTextLevel.BODY,
                color = if (uiState.partial.isBlank() || cancelArmed) {
                    AppColors.onSurfaceSecondary
                } else {
                    AppColors.onSurface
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
                color = if (cancelArmed) error else AppColors.onSurfaceSecondary,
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
internal fun NoticePill(message: String) {
    val shape = squircleShape(RadiusLarge)
    Box(
        modifier = Modifier
            .floatingShadow(shape)
            .clip(shape)
            .background(floatingSurfaceColor())
            .border(1.dp, AppColors.outline, shape)
            .padding(horizontal = SpacePaddingLarge, vertical = SpaceVerticalSmall),
    ) {
        AppText(
            text = message,
            level = AppTextLevel.CAPTION,
            color = AppColors.onSurface,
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
    val pendingConfirm = runSnapshot.pendingConfirm
    val statusTitle: String
    val detail: String
    when {
        pendingConfirm != null -> {
            statusTitle = stringResource(AiRes.string.ai_floating_ball_card_waiting)
            detail = runSnapshot.task
        }
        runSnapshot.paused -> {
            statusTitle = stringResource(AiRes.string.ai_floating_ball_card_paused)
            detail = runSnapshot.task.ifBlank { runSnapshot.message.orEmpty() }
        }
        runSnapshot.running -> {
            statusTitle = runSnapshot.message?.takeIf { it.isNotBlank() }
                ?: stringResource(AiRes.string.ai_floating_ball_card_running)
            detail = runSnapshot.task.ifBlank { runSnapshot.lastToolSummary.orEmpty() }
        }
        runSnapshot.outcome == AiRunOutcome.SUCCESS -> {
            statusTitle = stringResource(AiRes.string.ai_floating_ball_card_done)
            detail = runSnapshot.task.ifBlank { runSnapshot.message.orEmpty() }
        }
        runSnapshot.outcome == AiRunOutcome.FAILURE -> {
            statusTitle = stringResource(AiRes.string.ai_floating_ball_card_failed)
            detail = runSnapshot.task.ifBlank { runSnapshot.message.orEmpty() }
        }
        else -> {
            statusTitle = stringResource(AiRes.string.ai_floating_ball_card_title)
            detail = stringResource(AiRes.string.ai_floating_ball_card_idle_hint)
        }
    }
    val image = cardState.pendingImage
    AssistantPanel(
        prompt = if (runSnapshot.task.isBlank()) "" else detail,
        status = listOfNotNull(
            pendingConfirm?.description ?: if (runSnapshot.task.isBlank()) detail.ifBlank { statusTitle } else statusTitle,
            notice?.takeIf { it.isNotBlank() },
        ).joinToString("\n"),
        busy = runSnapshot.running || runSnapshot.paused || pendingConfirm != null,
        paused = runSnapshot.paused,
        confirming = pendingConfirm != null,
        attached = image != null,
        actions = actions,
        modifier = modifier,
        submitting = cardState.submitting,
        capturing = cardState.capturing,
        attachment = image,
    )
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
            .background(if (pressed) AppColors.onSurface.copy(alpha = 0.16f) else Color.Transparent)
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
            tint = AppColors.onSurface,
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
internal fun ScreenshotPreview(image: AiFloatingBallImage?, onRemove: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(squircleShape(RadiusLarge))
            .background(AppColors.onSurface.copy(alpha = 0.08f))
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
                color = AppColors.onSurface,
            )
            AppText(
                text = image?.displayName ?: stringResource(com.joker.defthand.feature.ai.impl.R.string.ai_window_image),
                level = AppTextLevel.LABEL,
                color = AppColors.onSurfaceSecondary,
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
private fun ScreenshotThumbnail(image: AiFloatingBallImage?, modifier: Modifier = Modifier) {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, image?.dataUrl) {
        if (image == null) return@produceState
        value = withContext(Dispatchers.Default) { decodeImageBitmap(image.dataUrl) }
    }
    Box(
        modifier = modifier
            .clip(squircleShape(RadiusMedium))
            .background(AppColors.surface),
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
                tint = AppColors.onSurfaceSecondary,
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
                .background(AppColors.surface),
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
 * 悬浮球空闲态预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiFloatingBallIdlePreview() {
    FloatingBallPreviewFrame(uiState = AiFloatingBallVoiceState())
}

/**
 * 悬浮球监听态预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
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
 * 悬浮球取消区预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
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
 * 悬浮球识别中预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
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
 * 悬浮球提示预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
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
 * 悬浮球卡片空闲态预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiFloatingBallCardIdlePreview() {
    FloatingBallPreviewFrame(
        cardState = AiFloatingBallCardState(expanded = true),
        height = 620.dp,
    )
}

/**
 * 悬浮球卡片执行态预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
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
 * 悬浮球卡片确认态预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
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

/** 暂停任务时的收起胶囊。 */
@ComponentPreviewLightAndDark
@Composable
private fun AiFloatingBallPausedPreview() {
    FloatingBallPreviewFrame(runSnapshot = AiRunSnapshot(paused = true))
}
