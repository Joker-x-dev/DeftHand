package com.joker.defthand.feature.ai.impl.view

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.tts.AiTtsState
import com.joker.defthand.feature.ai.api.model.subagent.SubagentActivitySnapshot
import com.joker.defthand.feature.ai.api.preview.AiScreenPreviewData
import com.joker.defthand.feature.ai.impl.component.AiChatListScroll
import com.joker.defthand.feature.ai.impl.component.AiComposerContent
import com.joker.defthand.feature.ai.impl.component.AiComposerInputActions
import com.joker.defthand.feature.ai.impl.component.AiComposerInputState
import com.joker.defthand.feature.ai.impl.component.AiMessageAnimationTracker
import com.joker.defthand.feature.ai.impl.component.AiRunControls
import com.joker.defthand.feature.ai.impl.component.PREVIEW_SCHEME
import com.joker.defthand.feature.ai.impl.contract.AiComposerContract
import com.joker.defthand.feature.ai.impl.model.AiAssistantBody
import com.joker.defthand.feature.ai.impl.model.AiAssistantPhase
import com.joker.defthand.feature.ai.impl.model.AiAssistantStatus
import com.joker.defthand.feature.ai.impl.model.AiChatEntry
import com.joker.defthand.feature.ai.impl.model.AiThinkingBlock
import com.joker.defthand.feature.ai.impl.model.AiThinkingEntry
import com.joker.defthand.feature.ai.impl.model.AiReplySuggestionAction
import com.joker.defthand.feature.ai.impl.model.AiReplySuggestions
import com.joker.defthand.feature.ai.impl.model.AiToolActivity
import com.joker.defthand.feature.ai.impl.model.AiToolState
import com.joker.defthand.feature.ai.impl.preview.AiChatPreviewComposerContract
import com.joker.defthand.feature.ai.impl.preview.AiChatPreviewData
import com.joker.defthand.feature.ai.impl.preview.AiChatPreviewScreenContract
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunCompaction
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunUsage
import com.joker.defthand.feature.ai.impl.runtime.imagegen.GeneratedImageActivityPayload
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenToolCatalog
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentToolNames
import com.joker.defthand.feature.ai.impl.state.AiUiState

/**
 * AI 页面预览宿主。
 *
 * 直接组合页面内容并注入无状态输入区宿主，保持与生产页面相同的列表、输入区叠层和间距上报，
 * 不经过 Hilt，也不触发导航或运行时请求。
 *
 * @param state 页面阶段
 * @param entries 消息列表
 * @param runPhase 运行阶段
 * @param runUsage 运行用量
 * @param contextWindow 上下文窗口
 * @param compaction 上下文压缩状态
 * @param replySuggestions 最后一次运行的推荐回复
 * @param dark 是否深色主题
 * @param keyboardVisible 模拟输入区在键盘展开时的形态
 * @param composerDraft 输入区预览草稿，为空时使用默认收起态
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
    composerDraft: String? = null,
    keyboardVisible: Boolean = false,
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
    // 输入区初始草稿：空会话沿用欢迎示例，有消息时保持收起单行形态。
    val initialTask = composerDraft ?: if (entries.isEmpty()) AiScreenPreviewData.TASK else ""
    // 预览用输入胶囊契约：静态模型与草稿。
    val composerContract = remember(entries, initialTask) {
        AiChatPreviewComposerContract(taskDraft = initialTask)
    }
    // 输入区实测高度：与生产页面相同，换算成消息列表底部让位。
    var composerHeight by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val composerReserve = with(density) { composerHeight.toDp() }
    // 消息列表滚动状态：静态位于底部。
    val listState = rememberLazyListState()
    // 预览中的运行控制入口跟随阶段，仅用于绘制输入区动作槽。
    val runControls = remember(runPhase) { AiRunControls(phase = runPhase) }
    // 预览中的朗读状态：不显示控制条。
    val tts = AiTtsPlayback(
        available = false,
        activeId = null,
        state = AiTtsState.IDLE,
        spokenText = null,
    )
    // 预览消息列表滚动模型：静态贴底，动作全部为空。
    val scroll = AiChatScroll(
        listState = listState,
        atBottom = true,
        animationTracker = remember { AiMessageAnimationTracker() },
    )
    AppTheme(darkTheme = dark) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(AppColors.background),
        ) {
            AiScreenContent(
                entries = entries,
                contract = contract,
                composerContract = composerContract,
                viewport = AiChatViewport(
                    topInset = 0.dp,
                    contentTopPadding = 0.dp,
                    imeTargetVisible = keyboardVisible,
                    composerReserve = composerReserve,
                    imeEnabled = false,
                ),
                scroll = scroll,
                tts = tts,
                onSend = { false },
                onComposerHeightChange = { composerHeight = it },
                onJumpToBottom = {},
                onLocateTtsMessage = {},
                composerSlot = { imeTargetVisible, controls, _ ->
                    AiComposerPreviewHost(
                        contract = composerContract,
                        initialTask = initialTask,
                        imeTargetVisible = imeTargetVisible,
                        runControls = controls,
                    )
                },
            )
        }
    }
}

/**
 * 预览用输入区宿主：使用与生产相同的无状态输入内容与静态契约。
 *
 * @param contract 预览输入契约
 * @param initialTask 初始草稿
 * @param imeTargetVisible 键盘目标是否可见
 * @param runControls 运行控制入口
 * @author Joker.X
 */
@Composable
private fun AiComposerPreviewHost(
    contract: AiComposerContract,
    initialTask: String,
    imeTargetVisible: Boolean,
    runControls: AiRunControls,
) {
    // 预览草稿仅保存在组合内，输入操作不触及真实会话。
    var task by remember(contract) { mutableStateOf(initialTask) }
    // 预览模型菜单展开状态。
    var modelMenuExpanded by remember { mutableStateOf(false) }
    AiComposerContent(
        contract = contract,
        inputState = AiComposerInputState(
            task = task,
            active = imeTargetVisible || task.isNotBlank() || modelMenuExpanded,
            recording = false,
            voiceEnabled = true,
            recognitionText = "",
            attachments = emptyList(),
            modelMenuExpanded = modelMenuExpanded,
        ),
        inputActions = AiComposerInputActions(
            onTaskChange = { task = it },
            onSend = {},
            onRemoveAttachment = {},
            onStartRecord = {},
            onCancelRecord = {},
            onStopRecord = {},
            onAddMenuAction = {},
            onModelMenuExpandedChange = { modelMenuExpanded = it },
        ),
        runControls = runControls,
    )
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

/** 键盘展开后的可用内容高度，覆盖中文推荐任务和展开输入框。 */
@Preview(name = "New chat with keyboard", widthDp = 384, heightDp = 410, locale = "zh-rCN", showBackground = true)
@Composable
private fun AiScreenIdleKeyboardPreview() {
    AiScreenPreviewContent(state = AiUiState.Empty, composerDraft = "", keyboardVisible = true)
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

/** 生图对话浅色预览：图片卡片位于助手正文前，输入区保持展开后的真实叠层。 */
@ScreenPreview
@Composable
private fun AiScreenImageResultPreview() {
    AiScreenPreviewContent(
        state = AiUiState.Success,
        entries = previewImageEntries(),
        runPhase = AgentRunPhase.COMPLETED,
    )
}

/** 生图对话深色预览。 */
@ScreenPreviewDark
@Composable
private fun AiScreenImageResultDarkPreview() {
    AiScreenPreviewContent(
        state = AiUiState.Success,
        entries = previewImageEntries(),
        runPhase = AgentRunPhase.COMPLETED,
        dark = true,
    )
}

/** 子智能体执行过程浅色预览：运行中默认展开过程条并显示紧凑停止入口。 */
@ScreenPreview
@Composable
private fun AiScreenSubagentRunningPreview() {
    AiScreenPreviewContent(
        state = AiUiState.Success,
        entries = previewSubagentEntries(),
        runPhase = AgentRunPhase.RUNNING,
    )
}

/** 子智能体执行过程深色预览。 */
@ScreenPreviewDark
@Composable
private fun AiScreenSubagentRunningDarkPreview() {
    AiScreenPreviewContent(
        state = AiUiState.Success,
        entries = previewSubagentEntries(),
        runPhase = AgentRunPhase.RUNNING,
        dark = true,
    )
}

/**
 * 构造生图结果对话的静态消息。
 *
 * @return 用户请求与带单张生成图的助手消息
 */
private fun previewImageEntries(
    imageCount: Int = 1,
    prompt: String = "A cute minimal flat illustration of an orange cat wearing a blue scarf",
): List<AiChatEntry> {
    val samples = listOf("blue", "violet", "orange", "blue")
    val payload = GeneratedImageActivityPayload(
        prompt = prompt,
        aspectRatio = "16:9",
        resolution = "1K",
        model = "gpt-image-2.6-flare",
        requestedCount = imageCount,
        images = (0 until imageCount).map { index ->
            GeneratedImageActivityPayload.GeneratedImageItem(
                id = "img_preview_$index",
                filePath = PREVIEW_SCHEME + samples[index % samples.size],
                width = 1600,
                height = 1200,
            )
        },
    )
    val imageTool = AiToolActivity(
        key = "preview-image-tool",
        toolName = ImageGenToolCatalog.TOOL_NAME,
        summary = "",
        state = AiToolState.SUCCEEDED,
        command = payload.encode(),
    )
    return listOf(
        AiChatEntry.User(
            key = "preview-image-user",
            text = "画一只戴着蓝色围巾的橘猫",
        ),
        AiChatEntry.Assistant(
            key = "preview-image-assistant",
            body = AiAssistantBody(
                text = "已按描述生成插画。可以保存、分享，也可以告诉我想修改的地方。",
                streaming = false,
                failed = false,
            ),
            thinking = null,
            tools = listOf(imageTool),
            toolSummary = null,
            status = AiAssistantStatus(phase = AiAssistantPhase.COMPLETED),
        ),
    )
}

/**
 * 构造子智能体运行过程的静态消息。
 *
 * @return 用户请求与带运行中子智能体步骤的助手消息
 */
private fun previewSubagentEntries(): List<AiChatEntry> {
    val snapshot = SubagentActivitySnapshot(
        subagentId = "preview-agent",
        description = "检索崩溃日志并定位构建依赖",
        status = SubagentActivitySnapshot.STATUS_RUNNING,
        currentAction = "正在读取构建配置并梳理依赖…",
        readonly = true,
    )
    val subagentTool = AiToolActivity(
        key = "preview-subagent-tool",
        toolName = SubagentToolNames.SUBAGENT,
        summary = "",
        state = AiToolState.RUNNING,
        command = snapshot.encode(),
    )
    return listOf(
        AiChatEntry.User(
            key = "preview-subagent-user",
            text = "帮我排查构建失败的原因",
        ),
        AiChatEntry.Assistant(
            key = "preview-subagent-assistant",
            body = AiAssistantBody(text = "", streaming = false, failed = false),
            thinking = AiThinkingBlock(
                key = "preview-subagent-thinking",
                streaming = false,
                count = 1,
            ),
            thinkingEntries = listOf(
                AiThinkingEntry(
                    key = "preview-subagent-thinking-0",
                    index = 0,
                    text = "先分配一个子智能体读取构建日志，再汇总失败依赖。",
                    streaming = false,
                    elapsedMs = 1_800L,
                ),
            ),
            tools = listOf(subagentTool),
            toolSummary = null,
            status = AiAssistantStatus(
                phase = AiAssistantPhase.WORKING,
                toolCount = 1,
                runningToolCount = 1,
            ),
        ),
    )
}

/**
 * 窄屏多图结果浅色预览。
 *
 * 320dp 宽度校验多图网格、操作区换行与输入区叠层不重叠。
 *
 * @author Joker.X
 */
@Preview(name = "Narrow Image", widthDp = 320, heightDp = 780, showBackground = true)
@Composable
private fun AiScreenImageNarrowPreview() {
    AiScreenPreviewContent(
        state = AiUiState.Success,
        entries = previewImageEntries(
            imageCount = 3,
            prompt = "雨夜里的霓虹咖啡店，窗边坐着一只橘猫，灯光温暖，电影感构图",
        ),
        runPhase = AgentRunPhase.COMPLETED,
    )
}

/**
 * 窄屏多图结果深色预览。
 *
 * @author Joker.X
 */
@Preview(
    name = "Narrow Image Dark",
    widthDp = 320,
    heightDp = 780,
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun AiScreenImageNarrowDarkPreview() {
    AiScreenPreviewContent(
        state = AiUiState.Success,
        entries = previewImageEntries(
            imageCount = 3,
            prompt = "雨夜里的霓虹咖啡店，窗边坐着一只橘猫，灯光温暖，电影感构图",
        ),
        runPhase = AgentRunPhase.COMPLETED,
        dark = true,
    )
}

/**
 * 窄屏子智能体过程浅色预览。
 *
 * 320dp 宽度校验长过程文案、停止入口与输入区模型栏的排列。
 *
 * @author Joker.X
 */
@Preview(name = "Narrow Subagent", widthDp = 320, heightDp = 780, showBackground = true)
@Composable
private fun AiScreenSubagentNarrowPreview() {
    AiScreenPreviewContent(
        state = AiUiState.Success,
        entries = previewSubagentEntries(),
        runPhase = AgentRunPhase.RUNNING,
    )
}

/**
 * 窄屏子智能体过程深色预览。
 *
 * @author Joker.X
 */
@Preview(
    name = "Narrow Subagent Dark",
    widthDp = 320,
    heightDp = 780,
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun AiScreenSubagentNarrowDarkPreview() {
    AiScreenPreviewContent(
        state = AiUiState.Success,
        entries = previewSubagentEntries(),
        runPhase = AgentRunPhase.RUNNING,
        dark = true,
    )
}

/**
 * 窄屏展开输入区浅色预览。
 *
 * 输入较长草稿时校验上下文入口、模型选择与两侧动作槽的间距，同时确认列表底部让位随输入区高度增长。
 *
 * @author Joker.X
 */
@Preview(name = "Narrow Draft", widthDp = 320, heightDp = 780, showBackground = true)
@Composable
private fun AiScreenDraftNarrowPreview() {
    AiScreenPreviewContent(
        state = AiUiState.Success,
        entries = previewImageEntries(),
        runPhase = AgentRunPhase.COMPLETED,
        composerDraft = "把这张图改成水彩风格，保留橘猫和蓝色围巾，并在右下角加一行手写签名",
    )
}
