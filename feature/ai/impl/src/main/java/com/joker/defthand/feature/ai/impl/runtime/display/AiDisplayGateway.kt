package com.joker.defthand.feature.ai.impl.runtime.display

import com.joker.defthand.feature.ai.impl.service.AiPipWindowService

/**
 * 小窗虚拟屏的建屏通道。
 *
 * 运行期屏幕会话只依赖本接口完成建屏、可操作性切换与释放，具体实现由 [AndroidAiDisplayGateway]
 * 转发到 [AiDisplaySession] 与 [AiPipWindowService]。接口化后，目标解析规则可以在 JVM 单元测试中
 * 用假实现验证，不需要真实虚拟屏与悬浮窗服务。
 *
 * @author Joker.X
 */
interface AiDisplayGateway {

    /** 当前是否已有虚拟屏会话。 */
    val active: Boolean

    /** 当前虚拟屏屏号，未建屏时为无效屏号。 */
    val displayId: Int

    /**
     * 建立虚拟屏会话。
     *
     * @return 建屏成功时为 true
     * @author Joker.X
     */
    suspend fun acquire(): Boolean

    /**
     * 设置小窗是否允许用户直接操作。
     *
     * @param operable 是否允许用户直接操作
     * @author Joker.X
     */
    fun setOperable(operable: Boolean)

    /**
     * 释放虚拟屏会话。
     *
     * @author Joker.X
     */
    suspend fun release()

    /** 拉起小窗悬浮服务。 */
    fun startPip()

    /** 关闭小窗悬浮服务。 */
    fun stopPip()
}

/**
 * 基于真实虚拟屏与悬浮窗服务的建屏通道。
 *
 * 建屏走特权进程创建的虚拟屏，可操作性由小窗会话状态表达，悬浮窗服务随会话建立与关闭。
 *
 * @author Joker.X
 */
internal object AndroidAiDisplayGateway : AiDisplayGateway {

    /** 是否已有虚拟屏会话。 */
    override val active: Boolean get() = AiDisplaySession.active

    /** 当前虚拟屏屏号。 */
    override val displayId: Int get() = AiDisplaySession.currentDisplayId

    /**
     * 建立虚拟屏会话。
     *
     * @return 建屏成功时为 true
     * @author Joker.X
     */
    override suspend fun acquire(): Boolean = AiDisplaySession.acquire()

    /**
     * 设置小窗是否允许用户直接操作。
     *
     * @param operable 是否允许用户直接操作
     * @author Joker.X
     */
    override fun setOperable(operable: Boolean) = AiDisplaySession.setOperable(operable)

    /**
     * 释放虚拟屏会话。
     *
     * @author Joker.X
     */
    override suspend fun release() = AiDisplaySession.release()

    /** 拉起小窗悬浮服务。 */
    override fun startPip() = AiPipWindowService.start()

    /** 关闭小窗悬浮服务。 */
    override fun stopPip() = AiPipWindowService.stop()
}
