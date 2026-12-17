package com.joker.defthand.feature.ai.impl.coordinator

import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsState
import com.joker.defthand.feature.ai.impl.tts.AiTtsPlayer
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * AI 语音朗读协调器。
 *
 * 在每轮运行完成时决定是否朗读最后一条助手回复：语音合成与聊天页自动朗读同时开启才执行，
 * 没有正文时跳过，不阻塞对话结束流程。朗读任务由注入的播放控制器统一编排。
 *
 * @param settingsState 语音设置状态
 * @param session 对话会话协调器，提供本轮最后的助手回复
 * @param ttsController 消息朗读控制器
 * @author Joker.X
 */
internal class AiSpeechCoordinator(
    private val settingsState: AiSpeechSettingsState,
    private val session: AiChatSessionCoordinator,
    private val ttsController: AiTtsPlayer,
) {

    /**
     * 自动朗读本轮最后一条助手回复。
     *
     * @author Joker.X
     */
    fun speakLatestReply() {
        val settings = settingsState.settings.value
        if (!settings.synthesisEnabled || !settings.chatAutoSpeak) return
        val reply = session.lastAssistant() ?: return
        val text = reply.body.text
        if (text.isBlank()) return
        ttsController.play(reply.key, text)
    }
}
