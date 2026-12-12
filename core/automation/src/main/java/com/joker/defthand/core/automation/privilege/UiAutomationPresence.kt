package com.joker.defthand.core.automation.privilege

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 自动化通道运行态。
 *
 * 自动化通道实例由规则引擎持有，本对象只对外暴露是否已绑定，
 * 供不感知规则引擎实现的模块读取通道可用性。
 *
 * @author Joker.X
 */
object UiAutomationPresence {

    private val _connected = MutableStateFlow(false)

    /** 自动化通道实例是否已绑定。 */
    val connected: StateFlow<Boolean> = _connected

    /**
     * 更新自动化通道绑定状态。
     *
     * @param connected 是否已绑定
     * @author Joker.X
     */
    fun update(connected: Boolean) {
        _connected.value = connected
    }
}
