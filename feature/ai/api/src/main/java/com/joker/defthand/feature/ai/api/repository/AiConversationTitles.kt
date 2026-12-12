package com.joker.defthand.feature.ai.api.repository

/**
 * 会话标题规则。
 *
 * 新建会话使用占位标题，首条用户消息到达后以首个非空行替换占位标题并截断到长度上限。
 * 规则由会话元信息仓库与消息转录仓库共用，保证两边生成的标题一致。
 *
 * @author Joker.X
 */
internal object AiConversationTitles {

    /** 未生成标题时的占位。 */
    const val DEFAULT = "新对话"

    /** 标题最大长度。 */
    const val MAX_LENGTH = 40

    /**
     * 用首条用户消息生成标题。
     *
     * @param text 用户输入
     * @return 截断后的标题，内容为空白时为占位标题
     * @author Joker.X
     */
    fun from(text: String): String {
        val line = text.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        return line.take(MAX_LENGTH).ifBlank { DEFAULT }
    }
}
