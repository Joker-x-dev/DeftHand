package com.joker.defthand.feature.demo.impl.viewmodel

import com.joker.defthand.core.base.viewmodel.BaseViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.joker.defthand.feature.demo.api.R as DemoRes

/**
 * 基础行可组合的开关参数，声明顺序即面板顺序。
 * @param label 参数名称资源
 * @param slot COUI 参数名
 * @param initial 初始开关值
 */
internal enum class RowOption(val label: Int, val slot: String?, val initial: Boolean = false) {
    SUMMARY(DemoRes.string.guide_show_summary, "summary", true),
    LONG(DemoRes.string.guide_long, null),
    START(DemoRes.string.guide_start, "startAction", true),
    END(DemoRes.string.guide_end, "endActions", true),
    ICON(DemoRes.string.guide_icon, "endIcon"),
    DOT(DemoRes.string.guide_dot, "startBadge"),
    CLICK(DemoRes.string.guide_click, "onClick", true),
    SELECT(DemoRes.string.guide_select, "selected"),
    ENABLE(DemoRes.string.guide_enable, "enabled", true),
}

/** 列表行示例的交互参数。 */
@HiltViewModel
internal class ListGuideViewModel @Inject constructor() : BaseViewModel() {
    /** 默认启用的参数 */
    private val defaults = RowOption.entries.filter { it.initial }.toSet()
    /** 当前启用的参数 */
    private val active = MutableStateFlow(defaults)
    /** 预览行开关集合 */
    val options = active.asStateFlow()
    /** 尾部徽标索引 */
    private val badgeIndex = MutableStateFlow(0)
    /** 面板徽标选项 */
    val badge = badgeIndex.asStateFlow()

    /**
     * 切换预览参数。
     * @param option 目标参数
     * @param checked 是否启用
     */
    fun toggle(option: RowOption, checked: Boolean) {
        active.value = if (checked) active.value + option else active.value - option
    }

    /**
     * 选择徽标样式。
     * @param index 菜单索引
     */
    fun selectBadge(index: Int) {
        badgeIndex.value = index
    }

    /** 恢复默认展示。 */
    fun reset() {
        active.value = defaults
        badgeIndex.value = 0
    }
}
