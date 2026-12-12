package com.joker.defthand.feature.ai.impl.state
import com.joker.defthand.feature.ai.impl.component.message

/**
 * AI 对话页面阶段。
 *
 * 只表达页面当前处于加载、成功、空内容或失败阶段；消息列表、运行阶段、待审批请求与输入草稿
 * 由 ViewModel 的独立状态流提供。
 *
 * @author Joker.X
 */
internal sealed interface AiUiState {

    /** 页面数据准备中。 */
    data object Loading : AiUiState

    /** 页面内容已就绪。 */
    data object Success : AiUiState

    /** 当前会话没有可展示的消息。 */
    data object Empty : AiUiState

    /**
     * 页面级失败。
     *
     * @param message 失败说明
     * @author Joker.X
     */
    data class Error(
        val message: String,
    ) : AiUiState
}
