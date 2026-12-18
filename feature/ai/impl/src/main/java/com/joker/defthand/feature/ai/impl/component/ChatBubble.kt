package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.joker.defthand.core.designsystem.annotation.ComponentPreview
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.feature.ai.impl.markdown.StreamingMarkdownState
import com.joker.defthand.feature.ai.impl.model.AiChatEntry
import com.joker.defthand.feature.ai.impl.preview.AiChatPreviewData
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 对话消息气泡入口。
 *
 * 用户消息与助手回复分别由 [UserBubble] 与 [AssistantBubble] 绘制；助手回复的思考状态行内嵌
 * 展开，工具步骤与正文属于同一条消息，完整过程仍由弹层承载。
 *
 * @param entry 消息模型
 * @param streamingState 列表按消息身份保留的正文流式会话
 * @param sessionTurns 会话累计轮数
 * @param sessionSteps 会话累计步数
 * @param tts 朗读渲染状态
 * @param onRewind 用户消息回退回调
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
internal fun ChatBubble(
    entry: AiChatEntry,
    streamingState: StreamingMarkdownState? = null,
    sessionTurns: Int = 0,
    sessionSteps: Int = 0,
    tts: AiBubbleTts = AiBubbleTts(),
    onRewind: (AiChatEntry.User) -> Unit = {},
    onOpenDetails: (AiChatEntry.Assistant) -> Unit = {},
    onRegenerate: (AiChatEntry.Assistant) -> Unit = {},
    onDelete: (AiChatEntry.Assistant) -> Unit = {},
    onBranch: (AiChatEntry.Assistant) -> Unit = {},
    onSaveGeneratedImages: (List<String>) -> Unit = {},
    onShareGeneratedImage: (String) -> Unit = {},
    onEditGeneratedImage: (String) -> Unit = {},
) {
    when (entry) {
        is AiChatEntry.User -> UserBubble(
            text = entry.text,
            images = entry.images,
            // 同一条消息的图片共用一个前缀，按图片下标与查看页匹配共享元素。
            imageSharedElementKeyPrefix = AiChatImageSharedElementPrefix + entry.key,
            onRewind = { onRewind(entry) },
        )

        is AiChatEntry.Assistant -> AssistantBubble(
            entry = entry,
            streamingState = streamingState,
            sessionTurns = sessionTurns,
            sessionSteps = sessionSteps,
            tts = tts,
            onOpenDetails = { onOpenDetails(entry) },
            onRegenerate = { onRegenerate(entry) },
            onDelete = { onDelete(entry) },
            onBranch = { onBranch(entry) },
            onSaveGeneratedImages = onSaveGeneratedImages,
            onShareGeneratedImage = onShareGeneratedImage,
            onEditGeneratedImage = onEditGeneratedImage,
        )
    }
}

/**
 * 组件浅色预览。
 *
 * 覆盖仅有正文、有思考无工具、有工具、思考中与失败五种状态。
 *
 * @author Joker.X
 */
@ComponentPreview
@Composable
private fun ChatBubblePreview() {
    AppTheme {
        ChatBubblePreviewColumn()
    }
}

/**
 * 组件深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun ChatBubbleDarkPreview() {
    AppTheme(darkTheme = true) {
        ChatBubblePreviewColumn()
    }
}

/**
 * 气泡预览列。
 *
 * @author Joker.X
 */
@Composable
private fun ChatBubblePreviewColumn() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppColors.background)
            .padding(vertical = SpaceVerticalMedium),
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
    ) {
        ChatBubble(entry = AiChatPreviewData.user)
        AiChatPreviewData.componentEntries.forEach { entry ->
            ChatBubble(entry = entry)
        }
    }
}