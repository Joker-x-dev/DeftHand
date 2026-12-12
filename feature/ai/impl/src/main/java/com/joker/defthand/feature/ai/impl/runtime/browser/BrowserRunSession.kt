package com.joker.defthand.feature.ai.impl.runtime.browser

import com.joker.defthand.feature.ai.api.model.AiBrowserSessionKeys

/**
 * 当前 Agent 运行使用的浏览器会话键。
 *
 * 运行受理时发布当前对话标识，运行进入终态时复位为手动浏览会话。工具执行与浏览器页面拉起
 * 都读取该键，因此同一对话内的多次网页操作复用同一页面，不同对话之间互不干扰；
 * 同一进程同时只承载一次运行，进程级单值即可表达当前键。
 *
 * @author Joker.X
 */
internal object BrowserRunSession {

    /** 当前运行使用的会话键，空闲时指向手动浏览会话。 */
    @Volatile
    private var activeKey: String = AiBrowserSessionKeys.MANUAL

    /**
     * 记录本次运行的会话键。
     *
     * @param conversationId 当前对话标识，为空时回落到手动浏览会话
     * @author Joker.X
     */
    fun begin(conversationId: String?) {
        activeKey = AiBrowserSessionKeys.ofConversation(conversationId)
    }

    /**
     * 读取当前运行使用的会话键。
     *
     * @return 会话键，没有运行进行时为手动浏览会话
     * @author Joker.X
     */
    fun current(): String = activeKey

    /** 运行结束后复位为手动浏览会话。 */
    fun end() {
        activeKey = AiBrowserSessionKeys.MANUAL
    }
}
