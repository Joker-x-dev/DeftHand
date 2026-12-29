package com.joker.defthand.feature.ai.impl.component

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.RadiusExtraLarge
import com.joker.defthand.core.designsystem.theme.RadiusLarge
import com.joker.defthand.core.designsystem.theme.ShapeMedium
import com.joker.defthand.core.designsystem.theme.SizeIconAction
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingSmall
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.service.window.WindowScrim
import com.joker.defthand.core.ui.component.floating.AppFloatingAction
import com.joker.defthand.core.ui.component.floating.AppFloatingButton
import com.joker.defthand.core.ui.component.floating.AppFloatingPanel
import com.joker.defthand.core.ui.component.floating.AppFloatingStage
import com.joker.defthand.core.ui.component.floating.FloatingBallSize
import com.joker.defthand.core.ui.component.floating.FloatingButtonTone
import com.joker.defthand.core.ui.component.input.AppTextField
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.runtime.AiFloatingBallImage
import com.joker.defthand.feature.ai.api.runtime.AiFloatingBallMode
import com.joker.defthand.feature.ai.api.runtime.AiFloatingBallVoiceState
import com.joker.defthand.feature.ai.impl.R

/**
 * 助手卡片。系统宿主和交互预览仅提供状态和操作。
 * @param prompt 任务内容
 * @param status 当前状态或待确认操作
 * @param busy 任务是否活动
 * @param paused 是否暂停
 * @param confirming 是否等待操作确认
 * @param attached 是否附带图片
 * @param actions 窗口与任务操作
 * @param modifier 宿主边界
 * @param submitting 是否正在提交
 * @param capturing 是否正在截图
 * @param attachment 真实图片预览
 */
@Composable
fun AssistantPanel(
    prompt: String,
    status: String,
    busy: Boolean,
    paused: Boolean,
    confirming: Boolean,
    attached: Boolean,
    actions: AiFloatingBallCardActions,
    modifier: Modifier = Modifier,
    submitting: Boolean = false,
    capturing: Boolean = false,
    attachment: AiFloatingBallImage? = null,
) {
    var draft by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val canSend = !submitting && !capturing && (draft.isNotBlank() || attached)
    val send = {
        if (canSend) {
            focus.clearFocus()
            actions.onSubmit(draft.trim())
            draft = ""
        }
    }
    AppFloatingPanel(
        stringResource(R.string.ai_window_ai), CoreRes.drawable.ic_tabler_sparkles, stringResource(R.string.ai_window_collapse),
        modifier = modifier.clickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {},
        ),
        contentKey = Triple(confirming, busy, attached),
        onCollapse = actions.onCollapse,
        onClose = actions.onHide,
    ) {
        if (prompt.isNotBlank()) AppText(prompt, color = AppColors.onSurface, fontWeight = FontWeight.Medium)
        AppText(
            status,
            Modifier.fillMaxWidth().background(AppColors.surface, ShapeMedium).padding(SpacePaddingSmall),
            level = AppTextLevel.SECONDARY,
            color = AppColors.onSurface,
        )
        if (confirming) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall)) {
                AppFloatingButton(
                    stringResource(R.string.ai_window_reject), actions.onReject,
                    Modifier.weight(1f), tone = FloatingButtonTone.Secondary,
                )
                AppFloatingButton(stringResource(R.string.ai_window_allow), actions.onApprove, Modifier.weight(1f))
            }
        } else {
            if (busy) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall)) {
                    AppFloatingButton(
                        stringResource(R.string.ai_window_stop), actions.onStop,
                        Modifier.weight(1f), tone = FloatingButtonTone.Danger,
                    )
                    AppFloatingButton(
                        if (paused) stringResource(R.string.ai_window_resume) else stringResource(R.string.ai_window_pause),
                        if (paused) actions.onResume else actions.onPause,
                        Modifier.weight(1f),
                    )
                }
            }
            if (attached) ScreenshotPreview(attachment, actions.onClearImage)
            AppTextField(
                draft, { draft = it }, Modifier.fillMaxWidth(),
                placeholder = stringResource(if (busy) R.string.ai_window_append else R.string.ai_window_input),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall)) {
                if (capturing) {
                    AppText(stringResource(R.string.ai_window_capture), level = AppTextLevel.SECONDARY)
                } else {
                    AppFloatingAction(CoreRes.drawable.ic_tabler_focus_centered, stringResource(R.string.ai_window_capture)) {
                        if (!submitting) actions.onCaptureScreen()
                    }
                }
                AppFloatingButton(
                    stringResource(R.string.ai_window_open_app), actions.onOpenApp,
                    Modifier.weight(1f), tone = FloatingButtonTone.Secondary,
                )
                AppFloatingButton(
                    stringResource(R.string.ai_window_send),
                    send,
                    modifier = Modifier.weight(1f),
                    enabled = canSend,
                )
            }
        }
        if (confirming) {
            AppFloatingButton(
                stringResource(R.string.ai_window_open_app), actions.onOpenApp,
                Modifier.fillMaxWidth(), tone = FloatingButtonTone.Secondary,
            )
        }
    }
}

/**
 * 助手的圆球、任务胶囊和展开面板。系统窗口通过独立触控代理传入球心。
 * @param expanded 是否展开
 * @param busy 是否显示任务胶囊
 * @param paused 任务暂停
 * @param confirming 等待确认
 * @param attached 已附加截图
 * @param cancelArmed 松开取消录音
 * @param onCollapse 点击蒙版收起面板
 * @param voice 收音、识别与短提示状态
 * @param onExpand 舞台点击展开
 * @param modifier 舞台边界
 * @param hold 预览的长按手势
 * @param anchorCenter 触控代理球心
 * @param onVoiceVisibilityChanged 同步语音蒙版的触摸状态
 * @param proxyPressed 外部触摸代理的按压状态
 * @param onCompactBounds 同步系统触摸区域
 * @param panel 面板正文
 */
@Composable
fun AssistantStage(
    expanded: Boolean,
    busy: Boolean,
    paused: Boolean,
    confirming: Boolean,
    attached: Boolean,
    cancelArmed: Boolean,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    voice: AiFloatingBallVoiceState,
    modifier: Modifier = Modifier,
    hold: Modifier = Modifier,
    anchorCenter: Offset? = null,
    onVoiceVisibilityChanged: (Boolean) -> Unit = {},
    proxyPressed: Boolean = false,
    onCompactBounds: ((IntRect) -> Unit)? = null,
    panel: @Composable () -> Unit,
) {
    var compactBounds by remember { mutableStateOf<IntRect?>(null) }
    val speaking = voice.mode == AiFloatingBallMode.LISTENING || voice.mode == AiFloatingBallMode.FINISHING
    var voiceMinimized by remember(speaking) { mutableStateOf(false) }
    val voiceVisible = speaking && !voiceMinimized && !expanded
    LaunchedEffect(voiceVisible) { onVoiceVisibilityChanged(voiceVisible) }
    Box(modifier) {
        WindowScrim(expanded || voiceVisible) {
            if (expanded) onCollapse() else voiceMinimized = true
        }
        AppFloatingStage(
            expanded, onExpand, Modifier.fillMaxSize().imePadding(),
            dimWhenIdle = true,
            panelRadius = if ((busy || attached) && !confirming) RadiusLarge else RadiusExtraLarge,
            compactWidth = if (busy) 100.dp else FloatingBallSize,
            anchorCenter = anchorCenter,
            proxyPressed = proxyPressed,
            onCompactBounds = { area ->
                compactBounds = area
                onCompactBounds?.invoke(area)
            },
            compact = {
                if (busy) {
                    val status = when {
                        confirming -> R.string.ai_window_confirm
                        paused -> R.string.ai_window_paused
                        else -> R.string.ai_window_running
                    }
                    Crossfade(status, label = "taskBadge") { state ->
                        val icon = when (state) {
                            R.string.ai_window_paused -> CoreRes.drawable.ic_tabler_player_pause
                            R.string.ai_window_confirm -> CoreRes.drawable.ic_tabler_info_circle
                            else -> CoreRes.drawable.ic_tabler_sparkles
                        }
                        Row(
                            Modifier.padding(horizontal = SpaceHorizontalSmall),
                            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CommonIcon(icon, tint = AppColors.onSurface, size = SizeIconAction)
                            AppText(
                                stringResource(state), level = AppTextLevel.SECONDARY, color = AppColors.onSurface,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                } else {
                    Box(Modifier.size(FloatingBallSize).then(hold), contentAlignment = Alignment.Center) {
                        CommonIcon(
                            CoreRes.drawable.ic_tabler_sparkles, stringResource(R.string.ai_window_ball),
                            tint = if (cancelArmed) AppColors.error else AppColors.primary,
                        )
                    }
                }
            },
            panel = panel,
        )
        val bounds = compactBounds
        if (!expanded && bounds != null) {
            when {
                voiceVisible -> AnchoredOverlay(bounds, 300f) {
                    Box(Modifier.clickable(remember { MutableInteractionSource() }, indication = null) {}) {
                        VoicePanel(voice, cancelArmed)
                    }
                }
                voice.mode == AiFloatingBallMode.NOTICE && voice.message.isNotBlank() ->
                    AnchoredOverlay(bounds, 240f) { NoticePill(voice.message) }
            }
        }
    }
}
