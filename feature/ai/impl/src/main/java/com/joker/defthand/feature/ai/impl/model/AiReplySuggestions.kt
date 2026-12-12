package com.joker.defthand.feature.ai.impl.model

import androidx.compose.runtime.Immutable

/**
 * 动作型推荐。
 *
 * 动作型推荐点击后直接执行，对应转存对话操作到既有能力的入口；对话型推荐只预填输入框，
 * 由用户编辑后自行发送。
 *
 * @author Joker.X
 */
internal enum class AiReplySuggestionAction {

    /** 把本轮操作转存为录制。 */
    CONVERT_TO_MACRO,

    /** 把本轮节点点击转换为规则。 */
    CONVERT_TO_RULE,
}

/**
 * 一次运行结束后展示在列表尾部的推荐回复。
 *
 * 对话建议来自轻量模型请求，动作建议由本轮工具活动与运行结果确定；两者都为空时不展示任何入口。
 *
 * @param conversation 对话建议文案，按展示顺序排列
 * @param actions 动作建议，按展示顺序排列
 * @author Joker.X
 */
@Immutable
internal data class AiReplySuggestions(
    val conversation: List<String> = emptyList(),
    val actions: List<AiReplySuggestionAction> = emptyList(),
) {

    /** 是否存在可展示的推荐入口。 */
    val hasContent: Boolean
        get() = conversation.isNotEmpty() || actions.isNotEmpty()
}
