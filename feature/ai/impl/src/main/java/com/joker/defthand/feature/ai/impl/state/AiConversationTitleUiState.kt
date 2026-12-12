package com.joker.defthand.feature.ai.impl.state

/**
 * 会话标题设置页阶段。
 *
 * 只表达设置读取中、就绪或读取失败；标题设置与供应商选项由独立状态流暴露。
 *
 * @author Joker.X
 */
internal sealed interface AiConversationTitleUiState {

    /** 正在读取持久化设置与供应商配置。 */
    data object Loading : AiConversationTitleUiState

    /** 设置已就绪。 */
    data object Success : AiConversationTitleUiState

    /** 设置读取失败。 */
    data object Error : AiConversationTitleUiState
}
