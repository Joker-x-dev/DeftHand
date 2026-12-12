package com.joker.defthand.feature.ai.impl.runtime.display

/**
 * 单元测试用虚拟屏建屏通道。
 *
 * 记录建屏、可操作性与小窗服务的调用次数，使屏幕目标解析规则可以在 JVM 单元测试中验证，
 * 不依赖特权通道、虚拟屏与悬浮窗服务。
 *
 * @param acquireResult 建屏结果，false 用于模拟特权通道不可用
 * @author Joker.X
 */
internal class FakeAiDisplayGateway(
    var acquireResult: Boolean = true,
) : AiDisplayGateway {

    /** 建屏成功后的虚拟屏屏号。 */
    var virtualDisplayId: Int = TEST_DISPLAY_ID

    /** 建屏调用次数。 */
    var acquireCalls: Int = 0
        private set

    /** 释放调用次数。 */
    var releaseCalls: Int = 0
        private set

    /** 小窗拉起次数。 */
    var startPipCalls: Int = 0
        private set

    /** 小窗关闭次数。 */
    var stopPipCalls: Int = 0
        private set

    /** 最近一次设置的可操作性，未设置时为 null。 */
    var operable: Boolean? = null
        private set

    /** 会话是否已建屏。 */
    private var created: Boolean = false

    /** 是否已有虚拟屏会话。 */
    override val active: Boolean get() = created

    /** 当前虚拟屏屏号，未建屏时为主屏屏号。 */
    override val displayId: Int get() = if (created) virtualDisplayId else MAIN_DISPLAY_ID

    /**
     * 记录一次建屏。
     *
     * @return 建屏结果
     * @author Joker.X
     */
    override suspend fun acquire(): Boolean {
        acquireCalls++
        if (acquireResult) created = true
        return acquireResult
    }

    /**
     * 记录一次可操作性设置。
     *
     * @param operable 是否允许用户直接操作
     * @author Joker.X
     */
    override fun setOperable(operable: Boolean) {
        this.operable = operable
    }

    /**
     * 记录一次释放。
     *
     * @author Joker.X
     */
    override suspend fun release() {
        releaseCalls++
        created = false
    }

    /** 记录一次小窗拉起。 */
    override fun startPip() {
        startPipCalls++
    }

    /** 记录一次小窗关闭。 */
    override fun stopPip() {
        stopPipCalls++
    }

    /** 测试用屏号。 */
    internal companion object {

        /** 主屏屏号，与系统默认屏一致。 */
        const val MAIN_DISPLAY_ID = 0

        /** 虚拟屏屏号，只用于区分目标源。 */
        const val TEST_DISPLAY_ID = 7
    }
}
