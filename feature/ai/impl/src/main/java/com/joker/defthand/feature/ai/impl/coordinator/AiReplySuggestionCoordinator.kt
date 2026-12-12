package com.joker.defthand.feature.ai.impl.coordinator

import com.joker.defthand.feature.ai.impl.model.AiChatEntry
import com.joker.defthand.feature.ai.impl.model.AiReplySuggestionPolicy
import com.joker.defthand.feature.ai.impl.model.AiReplySuggestions
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase
import com.joker.defthand.feature.ai.impl.runtime.chat.AiReplySuggestionGenerator
import com.joker.defthand.feature.ai.impl.state.AiReplySuggestionSettingsState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * AI 推荐回复协调器。
 *
 * 每次运行进入终态时生成两类建议：动作建议由本轮工具活动与运行结果同步判定，
 * 对话建议由轻量请求异步生成。生成结果只在运行序号未变化时写回，关闭开关时立即清空，
 * 避免旧建议覆盖新一轮对话。
 *
 * @param scope 视图模型协程作用域
 * @param session 对话会话协调器，提供本轮消息与运行序号
 * @param chatController 对话运行接入层，提供本轮运行配置
 * @param generator 推荐回复生成器
 * @param settings 推荐回复开关状态
 * @author Joker.X
 */
internal class AiReplySuggestionCoordinator(
    private val scope: CoroutineScope,
    private val session: AiChatSessionCoordinator,
    private val chatController: AiAgentChatController,
    private val generator: AiReplySuggestionGenerator,
    private val settings: AiReplySuggestionSettingsState,
) {

    /** 最后一次运行的推荐回复：对话建议由轻量请求生成，动作建议由本轮工具活动判定。 */
    private val suggestionsInternal = MutableStateFlow(AiReplySuggestions())

    /** 推荐回复只读状态流，页面收集后展示在列表尾部。 */
    val replySuggestions: StateFlow<AiReplySuggestions> = suggestionsInternal.asStateFlow()

    /** 推荐生成任务，新一轮运行或会话切换时取消，避免旧结果覆盖新对话。 */
    private var suggestionJob: Job? = null

    /**
     * 刷新最后一次运行的推荐回复。
     *
     * 动作建议由本轮工具活动与运行结果同步判定；对话建议为轻量模型请求，失败或超时时保持为空，
     * 页面据此只展示动作入口或不展示任何入口。
     *
     * @param phase 本次运行终态
     * @author Joker.X
     */
    fun refresh(phase: AgentRunPhase) {
        // 关闭推荐回复后连动作入口一并收起，保持「关闭即无推荐」的一致语义。
        if (!settings.enabled.value) return
        val assistant = session.currentEntriesSnapshot.filterIsInstance<AiChatEntry.Assistant>().lastOrNull()
        val actions = AiReplySuggestionPolicy.actions(phase, assistant?.tools.orEmpty())
        suggestionsInternal.update { current -> current.copy(actions = actions) }
        scheduleConversationSuggestions()
    }

    /**
     * 调度一次对话建议生成。
     *
     * 请求使用本轮运行的模型配置与独立会话，不写入主对话上下文；关闭推荐开关、缺少正文或缺少
     * 运行配置时不发起请求。生成结果只在本轮运行序号未变化时写回，避免旧结果覆盖新一轮对话。
     *
     * @author Joker.X
     */
    private fun scheduleConversationSuggestions() {
        if (!settings.enabled.value) return
        val entries = session.currentEntriesSnapshot
        val userText = entries.filterIsInstance<AiChatEntry.User>()
            .lastOrNull()?.text.orEmpty()
        val assistantText = entries.filterIsInstance<AiChatEntry.Assistant>()
            .lastOrNull()?.body?.text.orEmpty()
        if (userText.isBlank() && assistantText.isBlank()) return
        val runConfig = chatController.lastRunConfig ?: return
        val token = session.currentRunToken
        suggestionJob?.cancel()
        suggestionJob = scope.launch {
            val suggestions = generator.generate(
                config = runConfig,
                userText = userText,
                assistantText = assistantText,
            )
            if (token != session.currentRunToken || !settings.enabled.value) return@launch
            suggestionsInternal.update { current -> current.copy(conversation = suggestions) }
        }
    }

    /**
     * 清空推荐回复并取消进行中的生成任务。
     *
     * @author Joker.X
     */
    fun clear() {
        suggestionJob?.cancel()
        suggestionJob = null
        suggestionsInternal.value = AiReplySuggestions()
    }
}
