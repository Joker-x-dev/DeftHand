package com.joker.defthand.feature.ai.impl.state

/**
 * 技能列表页阶段。
 *
 * 只表达页面处于读取中、就绪、空列表还是读取失败；技能条目、启停开关与弹窗状态是独立业务数据，
 * 由 ViewModel 的独立状态流暴露。
 *
 * @author Joker.X
 */
internal sealed interface AiSkillsUiState {

    /** 正在读取技能目录。 */
    data object Loading : AiSkillsUiState

    /** 技能目录已就绪且至少有一个技能。 */
    data object Success : AiSkillsUiState

    /** 技能目录已就绪但没有技能。 */
    data object Empty : AiSkillsUiState

    /** 技能目录读取失败。 */
    data object Error : AiSkillsUiState
}
