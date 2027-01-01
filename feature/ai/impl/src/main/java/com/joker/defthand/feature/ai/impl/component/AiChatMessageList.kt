package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.feature.ai.impl.model.AiAssistantPhase
import androidx.compose.runtime.produceState
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.feature.ai.impl.runtime.convert.TraceOffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.joker.defthand.feature.ai.impl.R as ImplRes
import com.joker.defthand.feature.ai.impl.markdown.StreamingMarkdownRegion
import com.joker.defthand.feature.ai.impl.markdown.StreamingMarkdownStateCache
import com.joker.defthand.feature.ai.impl.markdown.streamingMarkdownCacheKey
import com.joker.defthand.feature.ai.impl.model.AiChatEntry
import com.joker.defthand.feature.ai.impl.model.AiReplySuggestions
import com.joker.defthand.feature.ai.impl.preview.AiChatPreviewData
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentPendingApproval
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase
import com.joker.defthand.feature.ai.impl.runtime.local.AiLocalModelState
import com.joker.defthand.feature.ai.impl.runtime.local.LocalModelInitStatus

/**
 * 对话消息列表区。
 *
 * 渲染历史与当前轮次的消息气泡、等待首字动画、转存建议、工具审批与回到底部入口。
 * 列表内边距由页面按输入框高度计算后传入，本区域不感知页面骨架。
 *
 * @param entries 消息列表
 * @param runPhase 当前运行阶段
 * @param pendingApprovals 待审批工具请求
 * @param tts 朗读渲染状态
 * @param scroll 滚动与贴底状态
 * @param insets 列表与回到底部按钮的让位尺寸
 * @param actions 消息操作回调
 * @param suggestions 最后一次运行的推荐回复
 * @param compaction 上下文压缩状态
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
internal fun AiChatMessageList(
    entries: List<AiChatEntry>,
    runPhase: AgentRunPhase,
    pendingApprovals: List<AgentPendingApproval>,
    tts: AiChatListTts,
    scroll: AiChatListScroll,
    insets: AiChatListInsets,
    actions: AiChatListActions,
    suggestions: AiReplySuggestions = AiReplySuggestions(),
    compaction: AiChatListCompaction = AiChatListCompaction(),
    modifier: Modifier = Modifier,
) {
    // 端侧引擎初始化状态：等待首个 token 时区分模型加载与普通生成。
    val localModelStatus by AiLocalModelState.status.collectAsStateWithLifecycle()
    // 子智能体时间线卡片与详情弹层的交互入口，从消息列表统一提供。
    val subagentUiActions = remember(actions.onStopSubagent, actions.loadSubagentSnapshot) {
        SubagentUiActions(
            onOpen = { snapshot ->
                SubagentDetailSheet.show(
                    initial = snapshot,
                    loadFull = actions.loadSubagentSnapshot,
                    onStop = actions.onStopSubagent,
                )
            },
            onStop = actions.onStopSubagent,
            loadFull = actions.loadSubagentSnapshot,
        )
    }
    // 会话累计轮数与步数：一轮为一次用户输入，一步为一次模型请求（每轮首次请求与每次工具调用后的请求）。
    val (sessionTurns, sessionSteps) = remember(entries) {
        val turns = entries.count { it is AiChatEntry.User }
        turns to (turns + entries.sumOf { (it as? AiChatEntry.Assistant)?.tools?.size ?: 0 })
    }
    // 全局弹层位于导航宿主外，截图缩略图沿用消息页的转场作用域。
    val pageContext = currentCompositionLocalContext
    // 流式状态按消息标识与内容区域跨条目挂载保留。
    val streamingStates = remember { StreamingMarkdownStateCache() }
    LaunchedEffect(entries) {
        // 正文与思考各自独立保留，任一仍在输出时都不能回收对应状态。
        streamingStates.discardUnused(streamingStateKeys(entries))
    }
    Box(modifier = modifier.fillMaxSize()) {
        // 关闭 COUI 的列表回弹：条目高度动画（思考块展开/收起）与回弹节点叠加时会
        // 触发 measure on a deactivated node，聊天列表改用无回弹的标准 LazyColumn。
        CompositionLocalProvider(
            LocalOverscrollFactory provides null,
            LocalSubagentUiActions provides subagentUiActions,
        ) {
            LazyColumn(
                state = scroll.listState,
                // 双向保留邻近气泡，快速反向滚动时复用文本布局与操作栏。
                cacheWindow = remember {
                    LazyLayoutCacheWindow(
                        aheadFraction = 1f,
                        behindFraction = 1.5f,
                        // 会话切换先完成首屏测量，滚动期间再预取相邻消息。
                        isNonScrollCachingEnabled = false,
                    )
                },
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = insets.top,
                bottom = insets.bottom,
            ),
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall),
        ) {
            itemsIndexed(
                items = entries,
                key = { _, entry -> entry.key },
                // 用户与助手条目分开复用组合，滚动时命中各自的内容类型缓存。
                contentType = { _, entry -> if (entry is AiChatEntry.User) "user" else "assistant" },
            ) { _, entry ->
                // 入场动画判定只做一次：避免在组合过程中反复读写记录，滚动复用也不会重播。
                val animateAppear = remember(entry.key) { scroll.animationTracker.shouldAnimate(entry.key) }
                MessageAppear(
                    isUser = entry is AiChatEntry.User,
                    enabled = animateAppear,
                    awaitVisible = {
                        scroll.animationTracker.awaitEntrance(entry.key) {
                            scroll.listState.layoutInfo.visibleItemsInfo.any { it.key == entry.key }
                        }
                    },
                ) {
                    when (entry) {
                        is AiChatEntry.User -> ChatBubble(
                            entry = entry,
                            onRewind = actions.onRewind,
                        )

                        is AiChatEntry.Assistant -> ChatBubble(
                            entry = entry,
                            streamingState = if (entry.body.streaming) {
                                streamingStates.getOrCreate(entry.key)
                            } else {
                                // 刚结束流式输出的消息复用同一会话里的终态文档，历史消息保持 null。
                                streamingStates.get(entry.key)
                            },
                            sessionTurns = sessionTurns,
                            sessionSteps = sessionSteps,
                            tts = AiBubbleTts(
                                enabled = tts.enabled,
                                speaking = tts.activeId == entry.key,
                                spokenText = if (tts.activeId == entry.key) tts.spokenText else null,
                                onSpeak = {
                                    if (tts.activeId == entry.key) {
                                        tts.controller?.stop()
                                    } else {
                                        tts.controller?.play(entry.key, entry.body.text)
                                    }
                                },
                            ),
                            onOpenDetails = { assistant ->
                                AiChatProcessAdapter.show(
                                    pageContext = pageContext,
                                    entry = assistant,
                                    resolveImage = actions.onResolveImage,
                                    onPreviewImage = actions.onPreviewImage,
                                )
                            },
                            onRegenerate = actions.onRegenerate,
                            onDelete = actions.onDelete,
                            onBranch = actions.onBranch,
                            onSaveGeneratedImages = actions.onSaveGeneratedImages,
                            onShareGeneratedImage = actions.onShareGeneratedImage,
                            onEditGeneratedImage = actions.onEditGeneratedImage,
                        )
                    }
                }
                // 按消息保留转存入口，历史会话与实时回复使用相同的操作轨迹。
                if (entry is AiChatEntry.Assistant && entry.status.phase == AiAssistantPhase.COMPLETED &&
                    !entry.body.failed && !runPhase.isActive
                ) {
                    // 选择器验证可能遍历节点树，避免占用主线程。
                    val offer by produceState<TraceOffer?>(null, entry.tools) {
                        value = withContext(Dispatchers.Default) { TraceOffer.from(entry.tools) }
                    }
                    offer?.let { prompt ->
                        AppText(
                            text = prompt.message,
                            level = AppTextLevel.CAPTION,
                            modifier = Modifier.padding(horizontal = SpaceHorizontalLarge),
                        )
                        if (prompt.actions.isNotEmpty()) {
                            AiReplySuggestionBar(
                                suggestions = AiReplySuggestions(actions = prompt.actions),
                                onConversationClick = {},
                                onActionClick = { actions.onConvertTrace(entry.key, it) },
                            )
                        }
                    }
                }
            }
            // 上下文压缩是维护事件而不是一轮对话：作为时间线尾部的一项参与滚动。
            if (compaction.running || compaction.text != null) {
                item(key = "compaction") {
                    AiCompactionMarker(running = compaction.running, text = compaction.text)
                }
            }
            // 消息刚发出、快照尚未建立助手条目时先给「发送中」；助手条目出现后由思考状态行接管。
            val waitingForFirstOutput = entries.lastOrNull() is AiChatEntry.User && runPhase.isActive
            if (waitingForFirstOutput) {
                item(key = "thinking") {
                    val initializing = localModelStatus is LocalModelInitStatus.Initializing
                    AiThinkingBubble(
                        text = stringResource(
                            when {
                                pendingApprovals.firstOrNull()?.authorization != null ->
                                    ImplRes.string.impl_chat_wait_authorization
                                pendingApprovals.isNotEmpty() -> ImplRes.string.impl_chat_wait_confirmation
                                initializing -> ImplRes.string.ai_chat_model_initializing
                                else -> ImplRes.string.ai_chat_trace_sending
                            },
                        ),
                    )
                }
            }
            // 对话建议独立展示，异步返回时不移动转存按钮。
            if (runPhase.isTerminal && !compaction.compactRun && suggestions.conversation.isNotEmpty()) {
                item(key = "reply-suggestions") {
                    AiReplySuggestionBar(
                        suggestions = suggestions.copy(actions = emptyList()),
                        onConversationClick = actions.onPrefillSuggestion,
                        onActionClick = {},
                    )
                }
            }
            // 待审批工具请求：允许或拒绝后继续运行。
            val approval = pendingApprovals.firstOrNull()
            if (approval != null) {
                item(key = "approval-" + approval.toolCallId) {
                    AiApprovalActionRow(
                        approval = approval,
                        onApprove = { actions.onApprove(approval.toolCallId) },
                        onReject = { actions.onReject(approval.toolCallId) },
                    )
                }
            }
        }
        }
        // 手动上滑后不再强行跟随，用一个回到底部的按钮把控制权还给用户。
        JumpToBottomButton(
            visible = !scroll.atBottom && entries.isNotEmpty(),
            onClick = scroll.onJumpToBottom,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    end = SpaceHorizontalLarge,
                    bottom = insets.jumpButtonBottom,
                ),
        )
    }
}

/**
 * 收集仍需保留的流式状态键。
 *
 * 正文与思考分别判定：任一区域仍在流式输出时，对应状态必须跨条目挂载保留。
 *
 * @param entries 消息列表
 * @return 组合键集合
 * @author Joker.X
 */
private fun streamingStateKeys(entries: List<AiChatEntry>): Set<String> = buildSet {
    entries.forEach { entry ->
        if (entry !is AiChatEntry.Assistant) return@forEach
        if (entry.body.streaming) {
            add(streamingMarkdownCacheKey(entry.key, StreamingMarkdownRegion.Body))
        }
        if (entry.thinking?.streaming == true) {
            add(streamingMarkdownCacheKey(entry.key, StreamingMarkdownRegion.Thinking))
        }
    }
}

/**
 * 对话消息列表完成态浅色/深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiChatMessageListPreview() {
    AppTheme {
        AiChatMessageListPreviewContent(
            entries = AiChatPreviewData.entries,
            runPhase = AgentRunPhase.IDLE,
        )
    }
}

/**
 * 对话消息列表运行态浅色/深色预览。
 *
 * 覆盖思考进行中的流式消息与运行阶段的状态行。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiChatMessageListRunningPreview() {
    AppTheme {
        AiChatMessageListPreviewContent(
            entries = PreviewRunningEntries,
            runPhase = AgentRunPhase.RUNNING,
        )
    }
}

/**
 * 消息列表预览内容。
 *
 * 列表内边距、朗读入口与图片解析全部使用静态值，不触发运行时数据。
 *
 * @param entries 预览消息列表
 * @param runPhase 预览运行阶段
 * @author Joker.X
 */
@Composable
private fun AiChatMessageListPreviewContent(
    entries: List<AiChatEntry>,
    runPhase: AgentRunPhase,
) {
    AiChatMessageList(
        entries = entries,
        runPhase = runPhase,
        pendingApprovals = emptyList(),
        tts = AiChatListTts(
            enabled = true,
            activeId = null,
            spokenText = null,
            controller = null,
        ),
        scroll = AiChatListScroll(
            listState = rememberLazyListState(),
            atBottom = true,
            animationTracker = remember { AiMessageAnimationTracker() },
            onJumpToBottom = {},
        ),
        insets = AiChatListInsets(top = 0.dp, bottom = 0.dp, jumpButtonBottom = 0.dp),
        actions = AiChatListActions(
            onRewind = {},
            onRegenerate = {},
            onDelete = {},
            onBranch = {},
            onResolveImage = { null },
            onPreviewImage = {},
            onConvertTrace = { _, _ -> },
            onPrefillSuggestion = {},
            onApprove = {},
            onReject = {},
        ),
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.background),
    )
}

/** 运行态预览消息列表。 */
private val PreviewRunningEntries: List<AiChatEntry> = listOf(
    AiChatPreviewData.user,
    AiChatPreviewData.thinkingRunning,
)
