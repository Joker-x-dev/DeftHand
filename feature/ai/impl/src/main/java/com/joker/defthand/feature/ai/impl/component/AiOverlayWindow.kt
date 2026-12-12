package com.joker.defthand.feature.ai.impl.component

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R
import com.joker.defthand.feature.ai.api.model.AiIslandCameraPosition
import com.joker.defthand.feature.ai.api.model.AiIslandConfig
import com.joker.defthand.feature.ai.api.model.AiIslandNotice
import com.joker.defthand.feature.ai.api.model.AiIslandNoticeTone
import com.joker.defthand.feature.ai.api.model.AiRunSnapshot
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewDark
import com.joker.defthand.core.designsystem.component.SpaceHorizontalSmall as HS
import com.joker.defthand.core.designsystem.component.SpaceVerticalSmall as VS
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.LogoIcon
import com.joker.defthand.core.designsystem.theme.RadiusMedium
import com.joker.defthand.core.designsystem.theme.ShapeCircle
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.service.window.WindowPalette
import com.joker.defthand.core.service.window.windowIslandAccent
import com.joker.defthand.core.service.window.windowIslandAccentContainer
import com.joker.defthand.core.service.window.windowOnIslandAccent
import com.joker.defthand.feature.ai.api.model.PendingConfirm
import com.joker.defthand.feature.ai.impl.model.AiToolDisplay
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.api.R as AiRes
import io.github.suqi8.coui.kmp.squircle.squircleClip
import io.github.suqi8.coui.kmp.squircle.squircleSurface
import io.github.suqi8.coui.kmp.theme.COUIRoundCorner

/** 岛视觉形态。确认/结果态携带自身数据，保证退场动画期间不依赖外部可变状态。 */
private sealed interface IslandVisual {
    /** 收起胶囊。 */
    object Collapsed : IslandVisual

    /** 展开卡片。 */
    object Expanded : IslandVisual

    /**
     * 危险确认卡片。
     *
     * @param confirm 待确认的敏感动作
     */
    data class Confirm(val confirm: PendingConfirm) : IslandVisual

    /**
     * 通用通知胶囊（任务完成/失败，或任意功能借用灵动岛展示的通知）。
     *
     * @param notice 通知
     */
    data class Notice(val notice: AiIslandNotice) : IslandVisual
}

/**
 * AI 灵动岛内容。
 *
 * 挂在屏幕顶部，三种形态共存于同一窗口并平滑形变：
 * - 收起：黑色胶囊，左侧当前步骤文本（超长跑马灯）、中间给挖孔让位、右侧进度；
 * - 展开：点击胶囊形变成卡片，展示执行计划、步骤状态与接管/结束；
 * - 确认：存在敏感动作时形变为确认卡片（拒绝 / 允许），不再占用底部。
 *
 * 形变由**唯一一条** [AI_ISLAND_MORPH_MS] 缓动统一驱动宽度、高度、圆角与内边距，
 * 保证各属性同步变化，避免尺寸与内边距不同步产生的抖动；内容用 [Crossfade] 交叉淡入淡出。
 *
 * 颜色取 [WindowPalette]（悬浮窗固定深色玻璃）、文字取 [AppTextStyles]、间距与圆角取设计系统令牌。
 *
 * @param snapshot 运行状态
 * @param config 灵动岛外观配置
 * @param cardWidth 展开/确认态卡片宽度
 * @param notice 待展示的灵动岛通知，无时为 null
 * @param visible 是否可见；由可见切为不可见时播放与出现对称的收回动画
 * @param expanded 展开状态
 * @param onToggleExpand 展开状态切换回调
 * @param onOpenApp 打开妙手回调
 * @param onResume 继续回调
 * @param onEnd 停止运行回调
 * @param onApproveConfirm 允许执行敏感动作回调
 * @param onRejectConfirm 拒绝执行敏感动作回调
 * @author Joker.X
 */
@Composable
fun AiOverlayWindow(
    snapshot: AiRunSnapshot,
    config: AiIslandConfig,
    cardWidth: Dp = AiIslandCardWidth,
    notice: AiIslandNotice? = null,
    visible: Boolean = true,
    expanded: Boolean,
    onToggleExpand: (Boolean) -> Unit,
    onOpenApp: () -> Unit,
    onResume: () -> Unit,
    onEnd: () -> Unit,
    onApproveConfirm: () -> Unit = {},
    onRejectConfirm: () -> Unit = {},
) {
    val confirm = snapshot.pendingConfirm
    val visual: IslandVisual = when {
        confirm != null -> IslandVisual.Confirm(confirm)
        notice != null -> IslandVisual.Notice(notice)
        expanded -> IslandVisual.Expanded
        else -> IslandVisual.Collapsed
    }
    // 出现：由中间小黑圆点弹性展开；关闭：反向收回圆点（与出现对称）。
    val appear = remember { Animatable(0f) }
    LaunchedEffect(visible) {
        if (visible) {
            appear.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 380f))
        } else {
            appear.animateTo(0f, tween(AI_ISLAND_MORPH_MS))
        }
    }
    val compact = visual is IslandVisual.Collapsed || visual is IslandVisual.Notice
    // 统一动画规格：宽度、高度、圆角、内边距全部同一条缓动，杜绝「抽搐」。
    val morph = tween<Dp>(AI_ISLAND_MORPH_MS)
    val morphWidth by animateDpAsState(
        targetValue = if (compact) config.widthDp.dp else cardWidth,
        animationSpec = morph,
        label = "island_width",
    )
    val morphHeight by animateDpAsState(
        targetValue = when (visual) {
            IslandVisual.Expanded -> aiIslandExpandedHeight(0)
            is IslandVisual.Confirm -> AiIslandConfirmHeight
            else -> config.heightDp.dp
        },
        animationSpec = morph,
        label = "island_height",
    )
    val morphRadius by animateDpAsState(
        targetValue = if (compact) config.cornerDp.dp else AiIslandCardCorner,
        animationSpec = morph,
        label = "island_radius",
    )
    val verticalPadding by animateDpAsState(
        targetValue = if (compact) 0.dp else AiIslandVerticalPadding,
        animationSpec = morph,
        label = "island_padding",
    )
    // 起始宽度 = 高度（圆点），随出现进度展开到目标宽度。
    val appearFraction = appear.value
    val width = morphHeight + (morphWidth - morphHeight) * appearFraction
    val radius = morphHeight / 2 + (morphRadius - morphHeight / 2) * appearFraction
    Box(
        modifier = Modifier
            .width(width)
            .height(morphHeight)
            .graphicsLayer { alpha = appearFraction }
            // 形变圆角自最小圆点展开：全圆形态按运行时尺寸走软胶囊权重，展开后转为卡片平滑圆角。
            .squircleClip(cornerRadius = radius, weight = COUIRoundCorner.UnspecifiedWeight)
            .background(WindowPalette.islandSurface)
            // 确认/通知态点击不切换形态；其余状态点击切换收起/展开。
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = visual !is IslandVisual.Confirm && visual !is IslandVisual.Notice,
            ) {
                onToggleExpand(visual is IslandVisual.Collapsed)
            }
            .padding(horizontal = AiIslandHorizontalPadding, vertical = verticalPadding),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(targetState = visual, animationSpec = tween(200), label = "island_content") { target ->
            when (target) {
                IslandVisual.Collapsed -> CollapsedPill(snapshot, config)
                IslandVisual.Expanded -> ExpandedCard(snapshot, config, onOpenApp, onResume, onEnd)
                is IslandVisual.Confirm -> ConfirmCard(
                    confirm = target.confirm,
                    onApprove = onApproveConfirm,
                    onReject = onRejectConfirm,
                )
                is IslandVisual.Notice -> NoticePill(target.notice, config)
            }
        }
    }
}

/**
 * 通用通知胶囊：沿用灵动岛的挖孔布局，左侧应用 Logo，右侧通知文字。
 * 语气决定文字颜色（普通白、成功绿、失败红）。
 *
 * @param notice 通知
 * @param config 灵动岛外观配置
 * @author Joker.X
 */
@Composable
private fun NoticePill(notice: AiIslandNotice, config: AiIslandConfig) {
    val color = when (notice.tone) {
        AiIslandNoticeTone.NORMAL -> WindowPalette.onSurface
        AiIslandNoticeTone.SUCCESS -> WindowPalette.success
        AiIslandNoticeTone.FAILURE -> WindowPalette.danger
    }
    Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        // 孔在左：先在岛最左让位。
        if (config.cameraPosition == AiIslandCameraPosition.LEFT) {
            Spacer(Modifier.width(config.cameraGapDp.dp))
        }
        // 左：应用 Logo。
        if (notice.showLogo) {
            LogoIcon(size = 18.dp)
        }
        when (config.cameraPosition) {
            // 孔在中：让位块因两侧等权而居中。
            AiIslandCameraPosition.CENTER -> {
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.width(config.cameraGapDp.dp))
                Spacer(Modifier.weight(1f))
            }

            else -> Spacer(Modifier.weight(1f))
        }
        // 右：通知文字。
        AppText(
            text = notice.text,
            level = AppTextLevel.CAPTION,
            color = color,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        // 孔在右：末尾让位。
        if (config.cameraPosition == AiIslandCameraPosition.RIGHT) {
            Spacer(Modifier.width(config.cameraGapDp.dp))
        }
    }
}

/**
 * 收起态胶囊。
 *
 * 左侧文本（超长跑马灯）｜ 中间给挖孔让位 ｜ 右侧进度，按摄像头位置调整排布。
 *
 * @param snapshot 运行状态
 * @param config 配置
 * @author Joker.X
 */
@Composable
private fun CollapsedPill(snapshot: AiRunSnapshot, config: AiIslandConfig) {
    val text = snapshot.message
        ?: snapshot.currentPlanText
        ?: snapshot.task.takeIf { it.isNotBlank() }
        ?: stringResource(AiRes.string.ai_overlay_waiting)
    val maxText = config.textMaxWidthDp().dp
    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 左侧放当前工具/品牌图标，右侧承载当前运行状态；挖孔位置决定图标与文字的排布侧。
        if (config.cameraPosition == AiIslandCameraPosition.LEFT) {
            Spacer(Modifier.width(config.cameraGapDp.dp))
        }
        val currentTool = snapshot.currentTool
        if (currentTool != null) {
            CommonIcon(
                resId = AiToolDisplay.icon(currentTool),
                size = 20.dp,
                tint = WindowPalette.onSurface,
            )
        } else {
            LogoIcon(size = 18.dp)
        }
        when (config.cameraPosition) {
            AiIslandCameraPosition.CENTER -> {
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.width(config.cameraGapDp.dp))
                Spacer(Modifier.weight(1f))
            }

            else -> Spacer(Modifier.width(SpaceHorizontalSmall))
        }
        MarqueeText(
            text = text,
            maxWidth = maxText,
            align = TextAlign.Start,
            modifier = if (config.cameraPosition == AiIslandCameraPosition.CENTER) {
                Modifier
            } else {
                Modifier.weight(1f)
            },
        )
        if (config.cameraPosition == AiIslandCameraPosition.RIGHT) {
            Spacer(Modifier.width(config.cameraGapDp.dp))
        }
    }
}

/**
 * 跑马灯文本：超长时滚动。
 *
 * @param text 文本
 * @param maxWidth 最大宽度
 * @param align 对齐
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
private fun MarqueeText(text: String, maxWidth: Dp, align: TextAlign, modifier: Modifier) {
    AppText(
        text = text,
        modifier = modifier
            .widthIn(max = maxWidth)
            .basicMarquee(),
        level = AppTextLevel.CAPTION,
        color = WindowPalette.onSurface,
        maxLines = 1,
        softWrap = false,
        textAlign = align,
    )
}

/**
 * 进度文本。
 *
 * @param text 文本
 * @param color 颜色
 * @author Joker.X
 */
@Composable
private fun StepText(text: String, color: Color) {
    AppText(
        text = text,
        level = AppTextLevel.CAPTION,
        color = color,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false,
    )
}

/**
 * 展开态卡片：通用运行状态与操作。
 *
 * @param snapshot 运行状态
 * @param config 配置
 * @param onOpenApp 打开妙手回调
 * @param onResume 继续回调
 * @param onEnd 停止运行回调
 * @author Joker.X
 */
@Composable
private fun ExpandedCard(
    snapshot: AiRunSnapshot,
    config: AiIslandConfig,
    onOpenApp: () -> Unit,
    onResume: () -> Unit,
    onEnd: () -> Unit,
) {
    val accent = windowIslandAccent()
    val status = snapshot.message ?: stringResource(AiRes.string.ai_overlay_waiting)
    val task = snapshot.task.ifBlank { stringResource(AiRes.string.ai_overlay_waiting) }
    Column(modifier = Modifier.fillMaxSize()) {
        // 顶部只保留品牌、标题与当前阶段，避免把灵动岛做成任务控制面板。
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalMedium),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .squircleSurface(color = windowIslandAccentContainer(), cornerRadius = RadiusMedium),
                contentAlignment = Alignment.Center,
            ) {
                val currentTool = snapshot.currentTool
                if (currentTool != null) {
                    CommonIcon(
                        resId = AiToolDisplay.icon(currentTool),
                        size = 22.dp,
                        tint = windowOnIslandAccent(),
                    )
                } else {
                    LogoIcon(size = 24.dp)
                }
            }
            AppText(
                text = stringResource(AiRes.string.ai_overlay_running_title),
                modifier = Modifier.weight(1f),
                style = AppTextStyles.title4,
                color = WindowPalette.onSurface,
                maxLines = 1,
            )
            RunningStatusBadge(snapshot, accent)
        }
        VS()
        // 用户请求单独放在一块低对比度面板里，作为「我在等什么」的唯一上下文。
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .squircleSurface(color = WindowPalette.card, cornerRadius = RadiusMedium)
                .padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalXSmall),
        ) {
            AppText(
                text = stringResource(AiRes.string.ai_overlay_current_task),
                level = AppTextLevel.CAPTION,
                color = WindowPalette.onSurfaceSecondary,
                maxLines = 1,
            )
            AppText(
                text = task,
                level = AppTextLevel.CAPTION,
                color = WindowPalette.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // 展示最近实际调用过的工具，让灵动岛承接工具系统的信息，而不是只显示一句泛化状态。
        if (snapshot.recentTools.size > 1) {
            VS()
            RecentToolChips(snapshot.recentTools)
        }
        Spacer(Modifier.weight(1f))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
        ) {
            ActivityBars(accent)
            AppText(
                text = status,
                modifier = Modifier.weight(1f),
                level = AppTextLevel.CAPTION,
                color = WindowPalette.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        VS()
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
        ) {
            IslandButton(
                text = if (snapshot.paused) {
                    stringResource(AiRes.string.ai_overlay_resume)
                } else {
                    stringResource(AiRes.string.ai_overlay_open_app)
                },
                textColor = WindowPalette.onSurface,
                background = WindowPalette.card,
                modifier = Modifier.weight(1f),
                onClick = { if (snapshot.paused) onResume() else onOpenApp() },
            )
            StopIconButton(onEnd)
        }
    }
}

/**
 * 最近工具标签行。
 *
 * @param tools 最近使用的工具名
 * @author Joker.X
 */
@Composable
private fun RecentToolChips(tools: List<String>) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
    ) {
        tools.forEach { tool ->
            Row(
                modifier = Modifier
                    .clip(ShapeCircle)
                    .background(WindowPalette.card)
                    .padding(horizontal = SpaceHorizontalSmall, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                CommonIcon(
                    resId = AiToolDisplay.icon(tool),
                    size = 13.dp,
                    tint = WindowPalette.onSurfaceSecondary,
                )
                AppText(
                    text = AiToolDisplay.name(tool),
                    level = AppTextLevel.CAPTION,
                    color = WindowPalette.onSurfaceSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * 顶部阶段徽标。
 *
 * @param snapshot 运行状态
 * @param accent 强调色
 * @author Joker.X
 */
@Composable
private fun RunningStatusBadge(snapshot: AiRunSnapshot, accent: Color) {
    val label = when {
        snapshot.paused -> stringResource(AiRes.string.ai_overlay_status_paused)
        snapshot.message?.contains("执行") == true -> stringResource(AiRes.string.ai_overlay_status_executing)
        snapshot.message?.contains("生成") == true -> stringResource(AiRes.string.ai_overlay_status_generating)
        snapshot.message?.contains("思考") == true -> stringResource(AiRes.string.ai_overlay_status_thinking)
        else -> stringResource(AiRes.string.ai_overlay_status_running)
    }
    Row(
        modifier = Modifier
            .clip(ShapeCircle)
            .background(WindowPalette.card)
            .padding(horizontal = SpaceHorizontalSmall, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(modifier = Modifier.size(6.dp).clip(ShapeCircle).background(accent))
        AppText(
            text = label,
            level = AppTextLevel.CAPTION,
            color = WindowPalette.onSurface,
            maxLines = 1,
        )
    }
}

/**
 * 运行中的三格活动指示。
 *
 * @param accent 强调色
 * @author Joker.X
 */
@Composable
private fun ActivityBars(accent: Color) {
    val transition = rememberInfiniteTransition(label = "island_activity")
    val first by transition.animateFloat(
        initialValue = 5f,
        targetValue = 14f,
        animationSpec = infiniteRepeatable(tween(520, delayMillis = 0), RepeatMode.Reverse),
        label = "activity_first",
    )
    val second by transition.animateFloat(
        initialValue = 12f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(tween(620, delayMillis = 80), RepeatMode.Reverse),
        label = "activity_second",
    )
    val third by transition.animateFloat(
        initialValue = 7f,
        targetValue = 13f,
        animationSpec = infiniteRepeatable(tween(560, delayMillis = 160), RepeatMode.Reverse),
        label = "activity_third",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        listOf(first, second, third).forEach { barHeight ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(barHeight.dp)
                    .clip(ShapeCircle)
                    .background(accent),
            )
        }
    }
}

/**
 * 停止运行按钮。
 *
 * @param onEnd 停止回调
 * @author Joker.X
 */
@Composable
private fun StopIconButton(onEnd: () -> Unit) {
    val stopLabel = stringResource(AiRes.string.ai_overlay_stop)
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(ShapeCircle)
            .background(WindowPalette.danger.copy(alpha = 0.16f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onEnd,
            )
            .semantics { contentDescription = stopLabel },
        contentAlignment = Alignment.Center,
    ) {
        CommonIcon(
            resId = com.joker.defthand.feature.ai.impl.R.drawable.ic_tabler_square_filled,
            size = 14.dp,
            tint = WindowPalette.danger,
        )
    }
}

/**
 * 危险确认卡片。
 *
 * @param confirm 待确认的敏感动作
 * @param onApprove 允许回调
 * @param onReject 拒绝回调
 * @author Joker.X
 */
@Composable
private fun ConfirmCard(
    confirm: PendingConfirm,
    onApprove: () -> Unit,
    onReject: () -> Unit,
) {
    // 警示圆点做轻微呼吸，提示需要用户确认。
    val accent = windowIslandAccent()
    val pulse = rememberInfiniteTransition(label = "island_confirm")
    val pulseAlpha by pulse.animateFloat(
        initialValue = 0.6f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearOutSlowInEasing), RepeatMode.Reverse),
        label = "confirm_pulse",
    )
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
        ) {
            Box(
                modifier = Modifier.size(22.dp).clip(ShapeCircle)
                    // 整圆由运行时尺寸决定半径，平滑圆角仅作用于圆角矩形，保留圆弧。
                    .background(WindowPalette.danger.copy(alpha = 0.2f * pulseAlpha)),
                contentAlignment = Alignment.Center,
            ) {
                AppText(
                    text = "!",
                    level = AppTextLevel.CAPTION,
                    color = WindowPalette.danger,
                    fontWeight = FontWeight.Bold,
                )
            }
            AppText(
                text = stringResource(AiRes.string.ai_confirm_title),
                style = AppTextStyles.title4,
                color = WindowPalette.onSurface,
            )
        }
        Spacer(Modifier.weight(1f))
        AppText(
            text = stringResource(AiRes.string.ai_confirm_sensitive, confirm.description),
            level = AppTextLevel.CAPTION,
            color = WindowPalette.onSurfaceSecondary,
        )
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall)) {
            IslandButton(
                text = stringResource(AiRes.string.ai_confirm_reject),
                textColor = WindowPalette.onSurface,
                background = WindowPalette.card,
                modifier = Modifier.weight(1f),
                onClick = onReject,
            )
            IslandButton(
                text = stringResource(AiRes.string.ai_confirm_allow),
                textColor = windowOnIslandAccent(),
                background = accent,
                modifier = Modifier.weight(1f),
                onClick = onApprove,
            )
        }
    }
}

/**
 * 岛内操作按钮。
 *
 * @param text 文本
 * @param textColor 文字色
 * @param background 背景色
 * @param modifier 修饰符
 * @param onClick 点击回调
 * @author Joker.X
 */
@Composable
private fun IslandButton(
    text: String,
    textColor: Color,
    background: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            // 平滑圆角填充：关闭平滑圆角时自动回退为圆弧圆角。
            .squircleSurface(color = background, cornerRadius = RadiusMedium)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = SpacePaddingSmall),
        contentAlignment = Alignment.Center,
    ) {
        AppText(
            text = text,
            style = AppTextStyles.button,
            color = textColor,
            maxLines = 1,
        )
    }
}

/**
 * 灵动岛预览（收起态）。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun AiIslandCollapsedPreview() {
    AppTheme(darkTheme = true) {
        AiOverlayWindow(
            snapshot = PreviewIslandSnapshot,
            config = AiIslandConfig(),
            expanded = false,
            onToggleExpand = {},
            onOpenApp = {},
            onResume = {},
            onEnd = {},
        )
    }
}

/**
 * 灵动岛预览（展开态）。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun AiIslandExpandedPreview() {
    AppTheme(darkTheme = true) {
        AiOverlayWindow(
            snapshot = PreviewIslandSnapshot,
            config = AiIslandConfig(),
            expanded = true,
            onToggleExpand = {},
            onOpenApp = {},
            onResume = {},
            onEnd = {},
        )
    }
}

/**
 * 灵动岛预览（危险确认态）。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun AiIslandConfirmPreview() {
    AppTheme(darkTheme = true) {
        AiOverlayWindow(
            snapshot = PreviewIslandSnapshot.copy(pendingConfirm = PendingConfirm(5, "向“张三”发送消息")),
            config = AiIslandConfig(),
            expanded = true,
            onToggleExpand = {},
            onOpenApp = {},
            onResume = {},
            onEnd = {},
        )
    }
}

/** 预览用运行状态。 */
private val PreviewIslandSnapshot = AiRunSnapshot(
    running = true,
    task = "打开日历，创建明天 9 点的会议提醒",
    plan = listOf("打开日历", "新建日程", "填写会议信息"),
    planIndex = 2,
)
