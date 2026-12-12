package com.joker.defthand.feature.ai.impl.view

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.feature.ai.api.preview.AiScreenPreviewData
import com.joker.defthand.feature.ai.impl.model.AiChatEntry
import com.joker.defthand.feature.ai.impl.model.AiReplySuggestionAction
import com.joker.defthand.feature.ai.impl.model.AiReplySuggestions
import com.joker.defthand.feature.ai.impl.preview.AiChatPreviewData
import com.joker.defthand.feature.ai.impl.preview.AiChatPreviewScreenContract
import com.joker.defthand.feature.ai.impl.preview.AiChatPreviewComposerContract
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunCompaction
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunUsage
import com.joker.defthand.feature.ai.impl.state.AiUiState

/**
 * AI 页面预览容器。
 *
 * @param state 页面阶段
 * @param entries 消息列表
 * @param runPhase 运行阶段
 * @param runUsage 运行用量
 * @param contextWindow 上下文窗口
 * @param compaction 上下文压缩状态
 * @param replySuggestions 最后一次运行的推荐回复
 * @param dark 是否深色主题
 * @author Joker.X
 */
@Composable
private fun AiScreenPreviewContent(
    state: AiUiState,
    entries: List<AiChatEntry> = emptyList(),
    runPhase: AgentRunPhase = AgentRunPhase.IDLE,
    runUsage: AgentRunUsage = AgentRunUsage(),
    contextWindow: Int? = null,
    compaction: AgentRunCompaction? = null,
    replySuggestions: AiReplySuggestions = AiReplySuggestions(),
    dark: Boolean = false,
) {
    // 预览用页面契约：静态状态与空动作。
    val contract = remember(state, entries, runPhase, runUsage, contextWindow, compaction, replySuggestions) {
        AiChatPreviewScreenContract(
            uiState = state,
            messages = entries,
            runPhase = runPhase,
            runUsage = runUsage,
            contextWindow = contextWindow,
            compaction = compaction,
            replySuggestions = replySuggestions,
        )
    }
    // 预览用输入胶囊契约：静态模型与草稿。
    val composerContract = remember(entries) {
        AiChatPreviewComposerContract(
            taskDraft = if (entries.isEmpty()) AiScreenPreviewData.TASK else "",
        )
    }
    AppTheme(darkTheme = dark) {
        AiScreen(
            contract = contract,
            composerContract = composerContract,
            topInset = 0.dp,
        )
    }
}

/** 预览用的推荐回复：对话建议与动作建议各两条，覆盖差异化配色。 */
private val PREVIEW_SUGGESTIONS = AiReplySuggestions(
    conversation = listOf("再举一个例子", "换成更短的版本"),
    actions = listOf(
        AiReplySuggestionAction.CONVERT_TO_MACRO,
        AiReplySuggestionAction.CONVERT_TO_RULE,
    ),
)

/**
 * 空会话浅色预览。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun AiScreenIdlePreview() {
    AiScreenPreviewContent(state = AiUiState.Empty)
}

/**
 * 空会话深色预览。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun AiScreenIdleDarkPreview() {
    AiScreenPreviewContent(state = AiUiState.Empty, dark = true)
}

/**
 * 对话成功浅色预览。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun AiScreenConversationPreview() {
    AiScreenPreviewContent(
        state = AiUiState.Success,
        entries = AiChatPreviewData.entries,
        runPhase = AgentRunPhase.COMPLETED,
        runUsage = AgentRunUsage(contextTokens = 24_600, inputTokens = 18_400L, outputTokens = 680L),
        contextWindow = 128_000,
        replySuggestions = PREVIEW_SUGGESTIONS,
    )
}

/**
 * 对话成功深色预览。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun AiScreenConversationDarkPreview() {
    AiScreenPreviewContent(
        state = AiUiState.Success,
        entries = AiChatPreviewData.entries,
        runPhase = AgentRunPhase.COMPLETED,
        runUsage = AgentRunUsage(contextTokens = 24_600, inputTokens = 18_400L, outputTokens = 680L),
        contextWindow = 128_000,
        replySuggestions = PREVIEW_SUGGESTIONS,
        dark = true,
    )
}

/**
 * 失败浅色预览。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun AiScreenFailurePreview() {
    AiScreenPreviewContent(
        state = AiUiState.Error("页面结构发生变化，未能找到搜索入口。"),
        entries = AiChatPreviewData.failedEntries,
        runPhase = AgentRunPhase.FAILED,
    )
}

/**
 * 失败深色预览。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun AiScreenFailureDarkPreview() {
    AiScreenPreviewContent(
        state = AiUiState.Error("页面结构发生变化，未能找到搜索入口。"),
        entries = AiChatPreviewData.failedEntries,
        runPhase = AgentRunPhase.FAILED,
        dark = true,
    )
}
