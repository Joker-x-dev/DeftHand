package com.joker.defthand.feature.system.impl.viewmodel

import com.joker.defthand.core.base.viewmodel.BaseViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 开启高级权限页 ViewModel。
 *
 * 只承载「无线调试 / 电脑 ADB / Root」三个子标签的选中与切换，
 * 各子标签的连接状态与操作由对应子标签 ViewModel 独立管理。
 *
 * @author Joker.X
 */
@HiltViewModel
class PrivilegeServiceViewModel @Inject constructor() : BaseViewModel() {

    /** 当前选中的子标签索引。 */
    private val _currentTab = MutableStateFlow(0)

    /** 对外暴露的当前子标签索引。 */
    val currentTab: StateFlow<Int> = _currentTab.asStateFlow()

    /**
     * 处理标签栏点击。
     *
     * @param index 目标子标签索引
     * @author Joker.X
     */
    fun onTabSelected(index: Int) {
        updateTab(index)
    }

    /**
     * 处理 Pager 手势完成后的标签同步。
     *
     * @param index Pager 当前页索引
     * @author Joker.X
     */
    fun onPageSettled(index: Int) {
        updateTab(index)
    }

    /**
     * 更新合法子标签索引。
     *
     * @param index 目标子标签索引
     * @author Joker.X
     */
    private fun updateTab(index: Int) {
        if (index in SUB_TAB_INDICES) {
            _currentTab.value = index
        }
    }

    private companion object {
        /** 合法子标签索引范围：无线调试 / 电脑 ADB / Root。 */
        val SUB_TAB_INDICES = 0..2
    }
}
