package com.joker.defthand.feature.rule.impl

/**
 * 快照采集入口注册表。
 *
 * 快照仓库由 Hilt 提供并在 [com.joker.defthand.Application] 中注册；无障碍服务、事件服务与
 * 悬浮窗服务运行在进程级单例中，需要在不依赖仓库类型的前提下触发采集，因此以函数引用注册。
 *
 * @author Joker.X
 */
object RuleSnapshotCapture {

    /** 当前注册的采集入口，未注册时为空。 */
    var capture: (suspend () -> Boolean)? = null
        private set

    /**
     * 注册采集入口，重复注册时覆盖。
     *
     * @param block 采集入口，返回是否采集成功
     * @author Joker.X
     */
    fun register(block: suspend () -> Boolean) {
        capture = block
    }
}
