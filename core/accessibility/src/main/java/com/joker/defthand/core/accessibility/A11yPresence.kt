package com.joker.defthand.core.accessibility

import android.content.ComponentName
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 无障碍服务运行态。
 *
 * 无障碍服务由系统创建，无法通过 Hilt 注入；应用内其他模块只读取本对象的运行状态，
 * 不直接依赖具体服务实现。服务组件与停用实现由持有服务类的业务域注册。
 *
 * @author Joker.X
 */
object A11yPresence {

    private val _running = MutableStateFlow(false)

    /** 无障碍服务实例是否已连接。 */
    val running: StateFlow<Boolean> = _running

    /** 本应用无障碍服务组件名，未注册时为空。 */
    @Volatile
    var serviceComponent: ComponentName? = null
        private set

    /** 停用无障碍服务的实现，由持有服务实例的模块注册。 */
    @Volatile
    private var stopRequest: (() -> Unit)? = null

    /**
     * 注册无障碍服务组件与停用实现。
     *
     * @param component 无障碍服务组件名
     * @param stop 停用实现
     * @author Joker.X
     */
    fun register(component: ComponentName, stop: () -> Unit) {
        serviceComponent = component
        stopRequest = stop
    }

    /**
     * 更新服务连接状态。
     *
     * @param running 是否已连接
     * @author Joker.X
     */
    fun update(running: Boolean) {
        _running.value = running
    }

    /**
     * 请求停用无障碍服务。
     *
     * @author Joker.X
     */
    fun requestStop() {
        stopRequest?.invoke()
    }
}
