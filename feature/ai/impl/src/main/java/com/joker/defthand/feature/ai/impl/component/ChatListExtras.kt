package com.joker.defthand.feature.ai.impl.component

import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import com.joker.defthand.core.permission.CapabilityState
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.model.AiToolDisplay
import com.joker.defthand.core.permission.PermissionGate
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.ShapeCircle
import com.joker.defthand.core.designsystem.theme.SizeIconEntry
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.animation.AppCrossfade
import com.joker.defthand.core.ui.component.button.CircleIconButton
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentPendingApproval

/**
 * 工具审批入口。
 *
 * @param approval 待审批请求
 * @param onApprove 允许回调
 * @param onReject 拒绝回调
 * @author Joker.X
 */
@Composable
internal fun AiApprovalActionRow(
    approval: AgentPendingApproval,
    onApprove: () -> Unit,
    onReject: () -> Unit,
) {
    val request = approval.authorization
    if (request != null) {
        // 只显示当前建议路径中尚未满足的必需项。
        val grants by remember(request) { CapabilityState.observe(request.observed) }
            .collectAsState(initial = remember(request) { CapabilityState.snapshot(request.observed) })
        val missing = request.suggested(grants).filterNot { grants[it] }
        AppCard(modifier = Modifier.fillMaxWidth().padding(horizontal = SpaceHorizontalLarge)) {
            Column(modifier = Modifier.padding(SpaceHorizontalLarge), verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
                AppText(text = AiToolDisplay.name(approval.toolName))
                if (approval.enableTool) {
                    AppText(text = stringResource(AiImplRes.string.impl_chat_enable_notice))
                }
                missing.forEach { capability ->
                    AppText(
                        text = stringResource(capability.nameResId) + " · " + stringResource(capability.summaryResId),
                        level = AppTextLevel.CAPTION,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall)) {
                    AiChatActionButton(stringResource(AiRes.string.ai_confirm_reject), false, onClick = onReject)
                    AiChatActionButton(
                        label = stringResource(
                            if (approval.enableTool) AiImplRes.string.impl_chat_enable_continue
                            else if (missing.isEmpty()) AiImplRes.string.impl_tools_continue
                            else AiImplRes.string.ai_tools_manage_permissions,
                        ),
                        primary = true,
                        onClick = {
                            PermissionGate.ensure(request) { granted ->
                                if (granted) onApprove() else onReject()
                            }
                        },
                    )
                }
            }
        }
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SpaceHorizontalLarge, vertical = SpaceVerticalXSmall),
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppText(
            text = AiToolDisplay.name(approval.toolName),
            level = AppTextLevel.CAPTION,
            color = AppColors.onSurfaceVariantSummary,
            modifier = Modifier.weight(1f),
        )
        AiChatActionButton(
            label = stringResource(AiRes.string.ai_confirm_reject),
            primary = false,
            onClick = onReject,
        )
        AiChatActionButton(
            label = stringResource(AiRes.string.ai_confirm_allow),
            primary = true,
            onClick = onApprove,
        )
    }
}

/**
 * 消息进入动画。
 *
 * @param isUser 是否用户消息
 * @param enabled 是否播放动画
 * @param awaitVisible 等待新增消息实际进入视口
 * @param content 消息内容
 * @author Joker.X
 */
@Composable
internal fun MessageAppear(
    isUser: Boolean,
    enabled: Boolean,
    awaitVisible: suspend () -> Boolean,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        content()
        return
    }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(progress) {
        // 预取阶段不启动动画，自动定位结束后仍在屏外的条目直接呈现终态。
        if (awaitVisible()) {
            progress.animateTo(1f, tween(MESSAGE_ANIM_MILLIS, easing = FastOutSlowInEasing))
        } else {
            progress.snapTo(1f)
        }
    }
    Box(
        modifier = Modifier.graphicsLayer {
            alpha = progress.value
            translationX = (1f - progress.value) * size.width * if (isUser) 0.25f else -0.25f
        },
    ) {
        content()
    }
}

/**
 * 回到底部按钮。
 *
 * @param visible 是否显示
 * @param onClick 点击回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
internal fun JumpToBottomButton(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 出现与消失使用逐帧混合的淡入缩放：默认的显隐过渡会把材质按钮放进离屏层，
    // 材质滤镜没有可混合的底色会发黑。
    AppCrossfade(
        targetState = visible,
        durationMillis = 200,
        animateSize = true,
        enterScale = 0.8f,
        contentAlignment = Alignment.Center,
        modifier = modifier,
    ) { shown ->
        if (shown) {
            // 回到底部入口与顶栏图标按钮同形同材质，由 COUI 绘制聚光、描边与按压反馈。
            CircleIconButton(
                painter = painterResource(CoreRes.drawable.ic_tabler_arrow_down),
                contentDescription = stringResource(AiRes.string.ai_chat_jump_bottom),
                onClick = onClick,
                iconSize = SizeIconEntry,
            )
        }
    }
}

/**
 * 对话内小按钮：主操作填主色，次操作描边。
 *
 * @param label 文案
 * @param primary 是否主操作
 * @param enabled 是否可用
 * @param onClick 点击回调
 * @author Joker.X
 */
@Composable
internal fun AiChatActionButton(
    label: String,
    primary: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val shape = ShapeCircle
    Box(
        modifier = Modifier
            .clip(shape)
            .then(
                if (primary) {
                    Modifier.background(if (enabled) AppColors.primary else AppColors.surfaceVariant)
                } else {
                    Modifier
                        .background(AppColors.surfaceContainer)
                        .border(width = 1.dp, color = AppColors.dividerLine, shape = shape)
                },
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = SpaceHorizontalLarge, vertical = SpaceVerticalSmall),
    ) {
        AppText(
            text = label,
            level = AppTextLevel.SECONDARY,
            color = when {
                !enabled -> AppColors.onSurfaceVariantSummary
                primary -> AppColors.onPrimary
                else -> AppColors.onSurface
            },
        )
    }
}

/** 消息进入动画时长（毫秒）。 */
private const val MESSAGE_ANIM_MILLIS = 300

/**
 * 列表附加行浅色/深色预览。
 *
 * 覆盖工具审批、胶囊按钮与回到底部入口三种附加元素。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun ChatListExtrasPreview() {
    AppTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppColors.background)
                .padding(vertical = SpaceVerticalSmall),
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
        ) {
            AiApprovalActionRow(
                approval = PreviewPendingApproval,
                onApprove = {},
                onReject = {},
            )
            Row(
                modifier = Modifier.padding(horizontal = SpaceHorizontalLarge),
                horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
            ) {
                AiChatActionButton(label = "复制", primary = false, onClick = {})
                AiChatActionButton(label = "重试", primary = true, onClick = {})
                AiChatActionButton(label = "删除", primary = false, enabled = false, onClick = {})
            }
            JumpToBottomButton(visible = true, onClick = {})
        }
    }
}

/** 工具审批预览数据。 */
private val PreviewPendingApproval = AgentPendingApproval(
    round = 1,
    toolCallId = "preview-tool-call",
    toolName = "tap_element",
    argsPreview = "text=\"搜索\"",
    requirement = LocalToolRequirement(rootRequirement = RootRequirement.REQUIRED),
)
