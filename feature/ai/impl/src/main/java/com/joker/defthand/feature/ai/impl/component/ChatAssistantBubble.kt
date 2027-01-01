package com.joker.defthand.feature.ai.impl.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.SpaceVerticalXSmall as VXS
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.markdown.MarkdownTone
import com.joker.defthand.feature.ai.impl.model.ToolAnswerLabels
import com.joker.defthand.feature.ai.impl.markdown.StaticMarkdown
import com.joker.defthand.feature.ai.impl.markdown.StreamingMarkdown
import com.joker.defthand.feature.ai.impl.markdown.StreamingMarkdownState
import com.joker.defthand.feature.ai.impl.model.AiChatEntry
import com.joker.defthand.feature.ai.impl.preview.AiChatPreviewData
import com.joker.defthand.feature.ai.impl.markdown.text

/** 操作行淡入与展开时长（毫秒）。 */
private const val ACTION_REVEAL_MILLIS = 160

/**
 * 助手气泡的朗读渲染状态。
 *
 * 朗读入口开关、播放中的消息与当前句子同属一份渲染数据，打包后避免气泡参数无限增长。
 *
 * @param enabled 是否显示朗读入口
 * @param speaking 是否正在朗读本条回复
 * @param spokenText 正在朗读的句子
 * @param onSpeak 朗读回调
 * @author Joker.X
 */
@Immutable
internal data class AiBubbleTts(
    val enabled: Boolean = false,
    val speaking: Boolean = false,
    val spokenText: String? = null,
    val onSpeak: () -> Unit = {},
)

/**
 * 助手回复气泡。
 *
 * 思考状态行、工具步骤与正文属于同一条消息的同一块区域：状态行在上且只有一层折叠，
 * 正文紧随其下，失败提示与操作行依次收尾。生成中不提供操作，避免复制到半截内容。
 *
 * @param entry 助手回复
 * @param streamingState 列表按消息身份保留的流式会话
 * @param sessionTurns 会话累计轮数
 * @param sessionSteps 会话累计步数
 * @param tts 朗读渲染状态
 * @param onOpenDetails 打开工具详情回调
 * @param onRegenerate 重新生成回调
 * @param onDelete 删除本轮回调
 * @param onBranch 创建分支回调
 * @param onSaveGeneratedImages 保存生成图片到系统相册回调
 * @param onShareGeneratedImage 分享生成图片回调
 * @param onEditGeneratedImage 把生成图片载入输入栏继续改图回调
 * @author Joker.X
 */
@Composable
internal fun AssistantBubble(
    entry: AiChatEntry.Assistant,
    streamingState: StreamingMarkdownState?,
    sessionTurns: Int,
    sessionSteps: Int,
    tts: AiBubbleTts,
    onOpenDetails: () -> Unit,
    onRegenerate: () -> Unit,
    onDelete: () -> Unit,
    onBranch: () -> Unit,
    onSaveGeneratedImages: (List<String>) -> Unit = {},
    onShareGeneratedImage: (String) -> Unit = {},
    onEditGeneratedImage: (String) -> Unit = {},
) {
    if (!entry.hasVisibleContent) return
    DisposableEffect(streamingState) {
        streamingState?.attachContent()
        onDispose { streamingState?.detachContent() }
    }
    // 本条消息是否经历过流式输出：一旦为 true 就沿用同一个解析会话，直到显现排空。
    val keepStreamingMarkdown = remember(entry.key) { entry.body.streaming }
    val activeStreamingState = if (keepStreamingMarkdown) {
        streamingState ?: remember(entry.key) { StreamingMarkdownState() }
    } else {
        null
    }
    var streamingRevealComplete by remember(entry.key) { mutableStateOf(!keepStreamingMarkdown) }
    // 流式解析和静态渲染共享展示文本，完成态缓存按同一文本命中。
    val displayBody = remember(entry.body.text) { ToolAnswerLabels.render(entry.body.text) }
    val completedDocument = (activeStreamingState ?: streamingState)
        ?.snapshot?.completedDocumentFor(displayBody)
    val revealComplete = streamingRevealComplete &&
        !entry.body.streaming &&
        (activeStreamingState == null || completedDocument != null)
    val hasBody = entry.body.text.isNotBlank()
    val hasTrace = entry.hasTrace
    val hasError = entry.body.failed || entry.error != null
    val generatedImages = entry.generatedImageTools
    AppColumn(
        modifier = Modifier.padding(horizontal = SpaceHorizontalLarge, vertical = SpaceVerticalSmall),
    ) {
        // 思考状态行与正文属于同一条消息，状态行在上、正文紧随其下，滚动时不分离。
        if (hasTrace) {
            ChatThinkingBlock(
                entries = entry.thinkingEntries,
                tools = entry.traceTools,
                status = entry.status,
                totalMs = entry.stats?.let { stats -> stats.llmMs + stats.toolMs },
                contentStarted = hasBody || generatedImages.isNotEmpty(),
                onOpenDetails = onOpenDetails,
            )
        }
        // 生图结果直接渲染在对话正文中，不折叠进过程时间线；失败卡片同样保留失败原因。
        generatedImages.forEach { activity ->
            GeneratedImageMessageCard(
                activity = activity,
                onSaveImages = onSaveGeneratedImages,
                onShareImage = onShareGeneratedImage,
                onEditImage = onEditGeneratedImage,
            )
        }
        if (hasBody) {
            when {
                activeStreamingState != null && !revealComplete -> StreamingMarkdown(
                    state = activeStreamingState,
                    content = displayBody,
                    isStreaming = entry.body.streaming,
                    tone = MarkdownTone.Answer,
                    onRevealCompleteChange = { streamingRevealComplete = it },
                )

                else -> StaticMarkdown(
                    content = displayBody,
                    tone = MarkdownTone.Answer,
                    parsed = completedDocument,
                    spokenText = if (tts.speaking) tts.spokenText else null,
                )
            }
        }
        if (hasError) {
            if (hasBody) VXS()
            AppText(
                text = entry.error ?: stringResource(AiRes.string.ai_chat_interrupted),
                level = AppTextLevel.LABEL,
                color = AppColors.error,
            )
        }
        // 历史气泡的操作栏始终处于终态，不创建逐项过渡与尺寸动画。
        val showActions = !entry.body.streaming && hasBody && revealComplete
        val actions: @Composable () -> Unit = {
            AppColumn {
                VXS()
                ChatAssistantActionRow(
                    ttsEnabled = tts.enabled,
                    ttsSpeaking = tts.speaking,
                    onSpeak = tts.onSpeak,
                    copyText = displayBody,
                    onRegenerate = onRegenerate,
                    onDelete = onDelete,
                    onBranch = onBranch,
                    stats = entry.stats,
                    sessionTurns = sessionTurns,
                    sessionSteps = sessionSteps,
                )
            }
        }
        if (entry.fromHistory) {
            if (showActions) actions()
        } else {
            AnimatedVisibility(
                visible = showActions,
                enter = fadeIn(tween(ACTION_REVEAL_MILLIS)) + expandVertically(tween(ACTION_REVEAL_MILLIS)),
                exit = fadeOut(tween(ACTION_REVEAL_MILLIS)) + shrinkVertically(tween(ACTION_REVEAL_MILLIS)),
            ) {
                actions()
            }
        }
    }
}

/**
 * 助手气泡浅色/深色预览。
 *
 * 覆盖仅有正文、有思考、有工具、思考中与失败五种状态。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AssistantBubblePreview() {
    AppTheme {
        AppColumn(
            modifier = Modifier
                .background(AppColors.background)
                .padding(vertical = SpaceVerticalSmall),
        ) {
            AiChatPreviewData.componentEntries.forEach { entry ->
                AssistantBubble(
                    entry = entry,
                    streamingState = null,
                    sessionTurns = 1,
                    sessionSteps = 2,
                    tts = AiBubbleTts(enabled = true),
                    onOpenDetails = {},
                    onRegenerate = {},
                    onDelete = {},
                    onBranch = {},
                )
            }
        }
    }
}