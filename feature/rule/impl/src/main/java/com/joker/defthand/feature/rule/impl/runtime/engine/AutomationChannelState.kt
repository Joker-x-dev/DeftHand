package com.joker.defthand.feature.rule.impl.runtime.engine

import com.joker.defthand.core.accessibility.A11yRuntime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 特权自动化通道状态。
 *
 * 通道实例由特权层在连接成功时写入、断开时置空；写入同时同步给无障碍运行时，
 * 使运行时能在无障碍服务与自动化服务之间选择当前生效的通道。
 *
 * @author Joker.X
 */
object AutomationChannelState {

    /** 自动化通道实例。 */
    val flow: MutableStateFlow<A11yCommonImpl?> = MutableStateFlow(null)

    /**
     * 更新自动化通道实例。
     *
     * @param service 自动化服务实例
     * @author Joker.X
     */
    fun update(service: A11yCommonImpl?) {
        flow.value = service
        A11yRuntime.updateAutomationChannel(service)
    }
}

/** 自动化通道实例。 */
val uiAutomationFlow: StateFlow<A11yCommonImpl?>
    get() = AutomationChannelState.flow
