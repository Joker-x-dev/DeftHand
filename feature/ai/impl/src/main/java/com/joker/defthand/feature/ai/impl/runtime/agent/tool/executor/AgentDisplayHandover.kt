package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.impl.runtime.display.AiDisplaySession
import kotlinx.coroutines.flow.first

/**
 * 虚拟屏小窗的会话状态与移交能力。
 *
 * [PresentToUserToolHandler] 需要知道当前是否已有小窗会话、会话里跑的是哪个应用，
 * 以及移交完成后是否需要关闭小窗。把这些操作收敛为接口后，移交流程可以在 JVM 单元测试中验证，
 * 不需要建立真实虚拟屏。
 *
 * @author Joker.X
 */
internal interface AgentDisplayHandover {

    /**
     * 当前是否存在已建屏的小窗会话。
     *
     * @return 已建屏时为 true
     * @author Joker.X
     */
    fun isSessionActive(): Boolean

    /**
     * 小窗会话当前承载的目标应用包名。
     *
     * @return 包名，会话未启动应用时为 null
     * @author Joker.X
     */
    suspend fun targetPackage(): String?

    /**
     * 关闭小窗会话并释放虚拟屏。
     *
     * @author Joker.X
     */
    suspend fun releaseSession()
}

/**
 * 基于 [AiDisplaySession] 的移交实现。
 *
 * @author Joker.X
 */
internal class AiDisplaySessionHandover : AgentDisplayHandover {

    /**
     * 读取小窗会话状态。
     *
     * @return 已建屏时为 true
     * @author Joker.X
     */
    override fun isSessionActive(): Boolean = AiDisplaySession.active

    /**
     * 读取小窗目标应用。
     *
     * @return 包名，未启动应用时为 null
     * @author Joker.X
     */
    override suspend fun targetPackage(): String? = AiDisplaySession.targetPackage.first()

    /**
     * 释放小窗会话。
     *
     * @author Joker.X
     */
    override suspend fun releaseSession() {
        AiDisplaySession.release()
    }
}
