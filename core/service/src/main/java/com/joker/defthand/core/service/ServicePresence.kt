package com.joker.defthand.core.service

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * 把服务存活状态同步到对外暴露的状态流。
 *
 * 页面与服务控制器通过该状态流判断前台服务是否正在运行，
 * 避免直接持有服务实例造成泄漏。
 *
 * @param stateFlow 服务存活状态流
 * @author Joker.X
 */
fun BaseService.usePresence(stateFlow: MutableStateFlow<Boolean>) {
    onCreated { stateFlow.value = true }
    onDestroyed { stateFlow.value = false }
}
