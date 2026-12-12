package com.joker.defthand.feature.ai.api.model

/**
 * 浏览器会话键规则。
 *
 * 浏览器会话按对话隔离：同一对话内 Agent 的多次网页操作复用同一页面，不同对话互不可见；
 * 用户从侧边栏或设置页手动打开浏览器时使用 [MANUAL]，不与任何 Agent 运行共享页面。
 *
 * @author Joker.X
 */
object AiBrowserSessionKeys {

    /** 手动浏览会话键。 */
    const val MANUAL = "browser:manual"

    /**
     * 解析对话对应的浏览器会话键。
     *
     * 会话标识为空表示还没有落库的对话，此时回落到 [MANUAL]，避免所有未落库对话挤在同一个键上
     * 又无法被浏览器页面按对话打开。
     *
     * @param conversationId 对话标识，可为空
     * @return 浏览器会话键
     * @author Joker.X
     */
    fun ofConversation(conversationId: String?): String =
        conversationId?.trim()?.takeIf { value -> value.isNotEmpty() } ?: MANUAL
}
