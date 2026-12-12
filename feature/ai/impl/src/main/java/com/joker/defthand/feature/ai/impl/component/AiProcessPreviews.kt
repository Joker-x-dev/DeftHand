package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.feature.ai.api.model.AiChatKind
import com.joker.defthand.feature.ai.api.model.AiChatRole
import com.joker.defthand.feature.ai.api.model.AiRunOutcome
import com.joker.defthand.feature.ai.api.model.AiRunSummary
import com.joker.defthand.feature.ai.api.model.AiMessage

/**
 * 执行过程时间线的浅色与深色预览。
 *
 * 用静态数据还原「汇总 → 思考 → 步骤」的排版，便于核对层级、占比条与折叠入口。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiProcessTimelinePreview() {
    AppTheme {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppColors.background)
                .padding(vertical = SpaceVerticalMedium),
        ) {
            // 预览没有真实截图，解析器返回空，截图入口按缺失处理。
            AiProcessTimeline(
                messages = previewTimelineMessages(),
                summary = previewRunSummary(),
                outcome = AiRunOutcome.SUCCESS,
            )
        }
    }
}

/**
 * 构造预览用的运行汇总。
 *
 * @return 含模型、操作与其他耗时的汇总
 * @author Joker.X
 */
private fun previewRunSummary(): AiRunSummary = AiRunSummary(
    totalMs = 62_400L,
    modelMs = 48_200L,
    actionMs = 9_600L,
    observeMs = 4_600L,
    stepCount = 4,
    modelCalls = 4,
    actionCalls = 3,
    inputTokens = 128_400,
    outputTokens = 1_820,
    reasoningTokens = 640,
    cachedTokens = 96_200,
)

/**
 * 构造预览用的过程时间线消息。
 *
 * @return 思考与步骤交替的消息列表
 * @author Joker.X
 */
private fun previewTimelineMessages(): List<AiMessage> = listOf(
    AiMessage(
        id = "t1",
        conversationId = "preview",
        seq = 1,
        role = AiChatRole.ASSISTANT,
        kind = AiChatKind.THINKING,
        content = "输入框里已有 \"515÷2\"，需要先点清除，再依次输入 1、0、0、8、6。",
        durationMs = 600L,
    ),
    AiMessage(
        id = "s1",
        conversationId = "preview",
        seq = 2,
        role = AiChatRole.ASSISTANT,
        kind = AiChatKind.STEP,
        content = "点击 [13] 清除",
        action = "点击 [13] 清除",
        result = "已执行",
        success = true,
        stepIndex = 1,
        durationMs = 300L,
        modelMs = 7_800L,
        actionMs = 16L,
    ),
    AiMessage(
        id = "s2",
        conversationId = "preview",
        seq = 3,
        role = AiChatRole.ASSISTANT,
        kind = AiChatKind.STEP,
        content = "依次输入 10086",
        action = "依次输入 10086",
        result = "号码已输入完成",
        success = true,
        stepIndex = 2,
        durationMs = 800L,
        modelMs = 4_800L,
        actionMs = 12L,
    ),
)
