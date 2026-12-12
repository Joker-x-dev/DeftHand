package com.joker.defthand.feature.ai.impl.coordinator

import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.api.state.AiConversationState
import com.joker.defthand.feature.ai.impl.R as ImplRes
import com.joker.defthand.feature.ai.impl.model.AiChatEntry
import com.joker.defthand.feature.ai.impl.model.AiChatMessageActions
import com.joker.defthand.feature.ai.impl.model.AiComposerAttachment
import com.joker.defthand.feature.ai.impl.model.toComposerImages
import com.joker.defthand.feature.ai.impl.runtime.chat.AiChatTranscriptRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * AI 对话轮次协调器。
 *
 * 承担一次提问从提交到落库的全部入口：发送、建议任务、重新生成、回退、删除与分支。
 * 会话状态由 [AiChatSessionCoordinator] 持有，本类只负责运行启动、二次确认和消息表同步，
 * 不直接暴露状态流。
 *
 * @param scope 视图模型协程作用域
 * @param session 对话会话协调器
 * @param chatController 对话运行接入层
 * @param transcriptRecorder 对话消息落库器
 * @author Joker.X
 */
internal class AiChatTurnCoordinator(
    private val scope: CoroutineScope,
    private val session: AiChatSessionCoordinator,
    private val chatController: AiAgentChatController,
    private val transcriptRecorder: AiChatTranscriptRecorder,
) {

    /**
     * 提交任务并启动一次 Agent 运行。
     *
     * 返回值只表示本次提交已被页面受理：历史读取在视图模型协程中完成后才真正启动运行。
     *
     * @param attachments 待发送附件
     * @return 提交或补充指令被受理时为 true
     * @author Joker.X
     */
    fun send(attachments: List<AiComposerAttachment> = emptyList()): Boolean {
        val text = session.draft.value.trim()
        if (text.isEmpty() && attachments.isEmpty()) return false
        if (chatController.isActive()) {
            // 运行中提交文本视为补充指令，在下一个轮次边界注入上下文。
            if (attachments.isEmpty() && text.isNotEmpty() && chatController.steer(text)) {
                session.updateDraft("")
                return true
            }
            AppSnackbar.show(AiRes.string.ai_busy_hint)
            return false
        }
        if (session.sending) return false
        session.updateDraft("")
        submitRun(text = text, attachments = attachments, restoreDraftOnReject = true)
        return true
    }

    /**
     * 启动一条建议任务。
     *
     * @param text 建议任务正文
     * @author Joker.X
     */
    fun sendSuggestion(text: String) {
        if (text.isBlank()) return
        if (chatController.isActive()) {
            AppSnackbar.show(AiRes.string.ai_busy_hint)
            return
        }
        if (session.sending) return
        submitRun(text = text, attachments = emptyList(), restoreDraftOnReject = false)
    }

    /**
     * 回退到指定用户消息。
     *
     * 撤回这条消息及其后的问答，并把原文放回输入框。
     *
     * @param entry 要回退到的用户消息
     * @author Joker.X
     */
    fun onRewindTo(entry: AiChatEntry.User) {
        if (chatController.isActive()) {
            AppSnackbar.show(AiRes.string.ai_busy_hint)
            return
        }
        AppDialogState.confirm(
            title = AppDialogState.resolveString(AiRes.string.ai_chat_edit_confirm_title),
            summary = AppDialogState.resolveString(AiRes.string.ai_chat_edit_confirm_summary),
            confirmText = AppDialogState.resolveString(AiRes.string.ai_chat_edit_confirm_action),
            cancelText = AppDialogState.resolveString(AiRes.string.ai_chat_edit_cancel),
            onConfirm = { session.rewindTo(entry) },
        )
    }

    /**
     * 重新生成本轮回复。
     *
     * 撤回该轮提问及其后的问答，再把同一句提问重新提交给运行入口；运行中不提供该操作。
     *
     * @param entry 本轮助手回复
     * @author Joker.X
     */
    fun onRegenerateMessage(entry: AiChatEntry.Assistant) {
        if (chatController.isActive()) {
            AppSnackbar.show(AiRes.string.ai_busy_hint)
            return
        }
        val user = AiChatMessageActions.userOfTurn(session.messages.value, entry.turnIndex) ?: return
        val text = user.text
        scope.launch {
            val conversationId = AiConversationState.currentConversationId.value
            if (!transcriptRecorder.rewindTo(conversationId, entry.turnIndex)) return@launch
            // 界面先跟随数据库撤回该轮，再由提交入口重新读取历史并启动运行。
            session.reloadHistory(conversationId)
            session.clearCurrentEntries()
            submitRun(
                text = text,
                attachments = user.images.toComposerImages("regen-" + entry.turnIndex),
                restoreDraftOnReject = false,
            )
        }
    }

    /**
     * 删除本轮问答。
     *
     * 删除前二次确认；删除范围覆盖该轮的用户输入、助手正文、思考与工具记录。
     *
     * @param entry 本轮助手回复
     * @author Joker.X
     */
    fun onDeleteMessage(entry: AiChatEntry.Assistant) {
        if (chatController.isActive()) {
            AppSnackbar.show(AiRes.string.ai_busy_hint)
            return
        }
        AppDialogState.confirm(
            title = AppDialogState.resolveString(ImplRes.string.ai_chat_delete_title),
            summary = AppDialogState.resolveString(ImplRes.string.ai_chat_delete_summary),
            confirmText = AppDialogState.resolveString(ImplRes.string.ai_chat_delete_action),
            cancelText = AppDialogState.resolveString(ImplRes.string.ai_chat_delete_cancel),
            onConfirm = { session.deleteTurn(entry.turnIndex) },
        )
    }

    /**
     * 以本轮为终点创建分支会话并切换过去。
     *
     * @param entry 本轮助手回复
     * @author Joker.X
     */
    fun onBranchMessage(entry: AiChatEntry.Assistant) {
        if (chatController.isActive()) {
            AppSnackbar.show(AiRes.string.ai_busy_hint)
            return
        }
        session.branchFromTurn(entry.turnIndex)
    }

    /**
     * 读取会话历史并启动一次运行。
     *
     * 历史读取是挂起操作，放在视图模型协程中执行：主线程只做同步校验与状态更新，
     * 读库完成后再把历史随运行请求下发，因此既不会阻塞界面线程，也不会漏掉上一轮内容。
     *
     * @param text 本轮用户输入
     * @param attachments 待发送附件
     * @param restoreDraftOnReject 未受理时是否把输入还回输入框
     * @author Joker.X
     */
    private fun submitRun(
        text: String,
        attachments: List<AiComposerAttachment>,
        restoreDraftOnReject: Boolean,
    ) {
        session.sending = true
        val conversationId = AiConversationState.currentConversationId.value
        scope.launch {
            try {
                val history = transcriptRecorder.loadContextHistory(conversationId, text)
                // 读库期间切换了会话：放弃本次提交，避免把内容写进另一个会话。
                if (AiConversationState.currentConversationId.value != conversationId) {
                    if (restoreDraftOnReject && session.draft.value.isBlank()) {
                        session.updateDraft(text)
                    }
                    return@launch
                }
                // 图片随运行快照进入气泡；未受理时清空，避免沿用到下一次运行。
                session.runUserImages = attachments.filterIsInstance<AiComposerAttachment.Image>()
                    .map { image -> image.dataUrl }
                if (chatController.start(text, conversationId, history, attachments)) return@launch
                session.runUserImages = emptyList()
                // 未受理时把输入还给用户，避免内容随一次失败提交丢失。
                if (restoreDraftOnReject && session.draft.value.isBlank()) {
                    session.updateDraft(text)
                }
                AppSnackbar.show(AiRes.string.ai_busy_hint)
            } finally {
                session.sending = false
            }
        }
    }
}
