package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.SpaceHorizontalSmall as HS
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconCompact
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.RadiusMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.feature.ai.api.model.AiChatKind
import com.joker.defthand.feature.ai.api.model.AiChatRole
import com.joker.defthand.feature.ai.api.model.AiRunOutcome
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.api.model.AiMessage
import io.github.suqi8.coui.kmp.squircle.squircleSurface

/**
 * 一轮任务的过程摘要行。
 *
 * 参考 Kimi 的对话排版：主界面只保留一行「执行了几步、用了多久」，完整时间线
 * 由 [AiProcessSheet] 承载，避免多步任务把对话流撑满。
 *
 * @param messages 本轮的过程消息（思考与步骤）
 * @param running 是否仍在执行
 * @param outcome 本轮运行终态，未结束时为空
 * @param onOpenDetail 打开详情回调
 * @author Joker.X
 */
@Composable
fun AiProcessCard(
    messages: List<AiMessage>,
    running: Boolean,
    outcome: AiRunOutcome? = null,
    onOpenDetail: () -> Unit,
) {
    val steps = messages.filter { it.kind == AiChatKind.STEP }
    // 单步失败不代表任务失败：模型会继续调整策略。
    // 有运行终态时以终态为准，历史轮次按是否写入过错误消息判断。
    val failed = when (outcome) {
        AiRunOutcome.FAILURE -> true
        AiRunOutcome.SUCCESS -> false
        null -> messages.any { it.kind == AiChatKind.ERROR }
    }
    val summary = when {
        running && steps.isEmpty() -> stringResource(AiRes.string.ai_process_preparing)
        running -> stringResource(AiRes.string.ai_process_running, steps.size)
        failed -> stringResource(AiRes.string.ai_process_failed, steps.size)
        else -> stringResource(AiRes.string.ai_process_done, steps.size, formatSeconds(steps))
    }
    val tint = when {
        failed -> AppColors.error
        running -> AppColors.primary
        else -> AppColors.onSurfaceVariantSummary
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SpaceHorizontalLarge, vertical = SpaceVerticalXSmall)
            // 与计划卡片同一种容器色，读者能看出二者属于同一轮任务。
            // 平滑圆角填充：关闭平滑圆角时自动回退为圆弧圆角。
            .squircleSurface(color = AppColors.surfaceContainer, cornerRadius = RadiusMedium)
            .clickable(onClick = onOpenDetail)
            .padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalMedium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CommonIcon(
            painter = painterResource(
                when {
                    failed -> AiRes.drawable.ic_tabler_exclamation_mark
                    running -> CoreRes.drawable.ic_tabler_circle_dot
                    else -> CoreRes.drawable.ic_tabler_check
                },
            ),
            size = SizeIconCompact,
            tint = tint,
        )
        HS()
        AppText(
            text = summary,
            level = AppTextLevel.CAPTION,
            color = tint,
            modifier = Modifier.weight(1f),
        )
        // 执行中与结束后都允许展开回看，统一用右箭头。
        CommonIcon(
            painter = painterResource(CoreRes.drawable.ic_tabler_chevron_right),
            size = SizeIconCompact,
            tint = AppColors.onSurfaceVariantSummary,
        )
    }
}

/**
 * 过程耗时汇总，保留一位小数。
 *
 * @param steps 步骤消息
 * @return 秒数文本
 * @author Joker.X
 */
private fun formatSeconds(steps: List<AiMessage>): String {
    val total = steps.sumOf { it.durationMs }
    return "%.1f".format(total / 1000.0)
}

/**
 * 过程摘要行的浅色与深色预览。
 *
 * 覆盖执行中、已完成、失败三种状态，便于核对状态色与文案。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiProcessCardPreview() {
    AppTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppColors.background)
                .padding(vertical = SpaceVerticalMedium),
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall),
        ) {
            AiProcessCard(
                messages = listOf(
                    previewStep("s1", 1, 300L, true),
                    previewStep("s2", 2, 500L, true),
                    previewStep("s3", 3, 400L, true),
                ),
                running = false,
                onOpenDetail = {},
            )
            AiProcessCard(
                messages = listOf(previewStep("s4", 1, 300L, true)),
                running = true,
                onOpenDetail = {},
            )
            AiProcessCard(
                messages = listOf(previewStep("s5", 1, 300L, false)),
                running = false,
                onOpenDetail = {},
            )
        }
    }
}

/**
 * 构造一条预览用步骤消息。
 *
 * @param id 消息标识
 * @param stepIndex 步骤序号
 * @param durationMs 耗时
 * @param success 是否成功
 * @return 步骤消息
 * @author Joker.X
 */
private fun previewStep(id: String, stepIndex: Int, durationMs: Long, success: Boolean): AiMessage = AiMessage(
    id = id,
    conversationId = "preview",
    seq = stepIndex,
    role = AiChatRole.ASSISTANT,
    kind = AiChatKind.STEP,
    content = "点击数字键",
    action = "点击数字键 $stepIndex",
    result = if (success) "已执行" else "未找到目标",
    success = success,
    stepIndex = stepIndex,
    durationMs = durationMs,
)
