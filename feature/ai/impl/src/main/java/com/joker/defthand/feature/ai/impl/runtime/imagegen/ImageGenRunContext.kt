package com.joker.defthand.feature.ai.impl.runtime.imagegen

import javax.inject.Inject
import javax.inject.Singleton

/**
 * 当前生图工具调用的运行上下文。
 *
 * @param conversationId 当前对话标识，无对话时为 null
 * @param sessionKey 无对话标识入口使用的会话键
 * @param currentTurnUserImages 本轮用户主动附带图片的 data URL
 * @param isCancelled 运行是否已取消
 * @author Joker.X
 */
internal data class ImageGenRunContext(
    val conversationId: String? = null,
    val sessionKey: String = "",
    val currentTurnUserImages: List<String> = emptyList(),
    val isCancelled: () -> Boolean = { false },
)

/**
 * 运行上下文持有者。
 *
 * 对话运行受理时发布当前对话、本轮用户图片与取消状态，生图工具在触发时读取，
 * 用于解析会话历史中的参考图并响应取消。
 *
 * @author Joker.X
 */
@Singleton
internal class ImageGenRunContextHolder @Inject constructor() {
    @Volatile
    private var active: ImageGenRunContext? = null

    /**
     * 发布本次运行的上下文。
     *
     * @param context 运行上下文
     * @author Joker.X
     */
    fun publish(context: ImageGenRunContext) {
        active = context
    }

    /**
     * 读取当前运行上下文。
     *
     * @return 当前上下文，无运行时为 null
     * @author Joker.X
     */
    fun current(): ImageGenRunContext? = active

    /** 清空运行上下文。 */
    fun clear() {
        active = null
    }
}
