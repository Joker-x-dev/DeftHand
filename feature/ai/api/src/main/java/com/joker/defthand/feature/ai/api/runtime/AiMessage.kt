package com.joker.defthand.feature.ai.api.runtime

/**
 * 对话角色。
 *
 * @param value 协议中的角色名
 * @author Joker.X
 */
enum class AiRole(val value: String) {
    /** 系统提示。 */
    System("system"),

    /** 用户输入与观察结果。 */
    User("user"),

    /** 模型输出。 */
    Assistant("assistant"),
}

/**
 * 一条对话消息。
 *
 * @param role 角色
 * @param content 文本内容
 * @author Joker.X
 */
data class AiMessage(
    val role: AiRole,
    val content: String,
)