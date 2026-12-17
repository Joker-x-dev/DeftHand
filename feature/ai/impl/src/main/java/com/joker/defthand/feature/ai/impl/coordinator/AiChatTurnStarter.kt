package com.joker.defthand.feature.ai.impl.coordinator

import com.joker.defthand.feature.ai.api.repository.AiConversationRepository
import com.joker.defthand.feature.ai.api.state.AiConversationState
import com.joker.defthand.feature.ai.impl.model.AiComposerAttachment
import com.joker.defthand.feature.ai.impl.runtime.chat.AiChatTranscriptRecorder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 对话运行启动结果。
 */
internal enum class AiChatTurnStartResult {
    /** 运行入口已受理。 */
    STARTED,

    /** 运行入口未受理。 */
    REJECTED,

    /** 读取历史期间当前会话发生切换，本次提交放弃。 */
    CONVERSATION_CHANGED,
}

/**
 * 对话轮次启动器。
 *
 * 统一主对话页与悬浮球的“读取历史并启动运行”流程；主对话页负责草稿与会话状态，
 * 悬浮球按需补齐当前会话，两者共用会话初始化与历史装载。
 *
 * @param chatController 对话运行接入层
 * @param transcriptRecorder 对话消息落库器
 * @param conversationRepository 会话仓库，用于当前会话缺失时兜底创建
 * @author Joker.X
 */
@Singleton
internal class AiChatTurnStarter @Inject constructor(
    private val chatController: AiAgentChatController,
    private val transcriptRecorder: AiChatTranscriptRecorder,
    private val conversationRepository: AiConversationRepository,
) {

    /**
     * 读取会话历史并启动一次运行。
     *
     * @param text 本轮用户输入
     * @param attachments 待发送附件
     * @param ensureConversation 当前会话为空时是否创建并选中会话
     * @return 启动结果
     */
    suspend fun start(
        text: String,
        attachments: List<AiComposerAttachment>,
        ensureConversation: Boolean = false,
    ): AiChatTurnStartResult {
        val initialId = AiConversationState.currentConversationId.value
        val conversationId = initialId ?: if (ensureConversation) {
            conversationRepository.ensureConversation().also { id ->
                AiConversationState.selectConversation(id)
            }
        } else {
            null
        }
        val expectedId = conversationId ?: initialId
        val history = transcriptRecorder.loadContextHistory(conversationId, text)
        // 读库期间切换了会话：放弃本次提交，避免把内容写进另一个会话。
        if (AiConversationState.currentConversationId.value != expectedId) {
            return AiChatTurnStartResult.CONVERSATION_CHANGED
        }
        return if (chatController.start(text, conversationId, history, attachments)) {
            AiChatTurnStartResult.STARTED
        } else {
            AiChatTurnStartResult.REJECTED
        }
    }
}
