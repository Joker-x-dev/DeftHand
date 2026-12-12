package com.joker.defthand.feature.ai.impl.runtime.display

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 小窗界面状态。
 *
 * 控制条的展开状态需要同时被窗口内容与窗口服务读写：点击标题区域由窗口服务接收，
 * 展开后的按钮由内容渲染。状态放在进程级对象里，避免两边各自持有一份。
 *
 * @author Joker.X
 */
object AiPipUiState {

    private val _barExpanded = MutableStateFlow(false)

    /** 控制条是否展开。 */
    val barExpanded: StateFlow<Boolean> = _barExpanded.asStateFlow()

    /**
     * 切换控制条展开状态。
     *
     * @author Joker.X
     */
    fun toggleBar() {
        _barExpanded.value = !_barExpanded.value
    }

    /**
     * 收起控制条。
     *
     * @author Joker.X
     */
    fun collapseBar() {
        _barExpanded.value = false
    }
}
