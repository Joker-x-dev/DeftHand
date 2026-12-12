package com.joker.defthand.feature.ai.impl.viewmodel

import com.joker.defthand.core.base.viewmodel.BaseViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 模型管理页 ViewModel。
 *
 * 承载「本地模型 / 云端模型」两个标签页的下标与切换：点击标签栏更新目标页，
 * Pager 手势完成后回写当前页；页面只负责渲染与转发事件。
 *
 * @author Joker.X
 */
@HiltViewModel
class ModelViewModel @Inject constructor() : BaseViewModel() {

    /** 当前标签页索引。 */
    private val _currentTab = MutableStateFlow(0)

    /** 对外暴露的当前标签页索引。 */
    val currentTab: StateFlow<Int> = _currentTab.asStateFlow()

    /**
     * 点击标签栏切换目标页。
     *
     * @param index 标签页索引
     * @author Joker.X
     */
    fun onTabSelected(index: Int) = updateTab(index)

    /**
     * Pager 手势完成后的页签同步。
     *
     * @param index Pager 当前页索引
     * @author Joker.X
     */
    fun onPageSettled(index: Int) = updateTab(index)

    /** 更新合法的标签页索引。 */
    private fun updateTab(index: Int) {
        if (index in MODEL_TAB_INDICES) {
            _currentTab.value = index
        }
    }

    private companion object {
        /** 合法标签页索引范围：本地模型 / 云端模型。 */
        val MODEL_TAB_INDICES = 0..1
    }
}
