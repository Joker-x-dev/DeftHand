package com.joker.defthand.feature.demo.impl.viewmodel

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 列表规范调参面板的开关、徽标与重置行为。 */
class ListGuideViewModelTest {
    /** 初始状态只启用默认参数，徽标使用首个样式。 */
    @Test
    fun startsWithDefaultOptions() {
        val vm = ListGuideViewModel()
        assertEquals(RowOption.entries.filter { it.initial }.toSet(), vm.options.value)
        assertEquals(0, vm.badge.value)
    }

    /** 开关可重复切换，结果与面板状态一致。 */
    @Test
    fun togglesOptionBothWays() {
        val vm = ListGuideViewModel()
        assertFalse(RowOption.LONG in vm.options.value)
        vm.toggle(RowOption.LONG, true)
        assertTrue(RowOption.LONG in vm.options.value)
        vm.toggle(RowOption.SUMMARY, false)
        assertFalse(RowOption.SUMMARY in vm.options.value)
        vm.toggle(RowOption.LONG, false)
        assertFalse(RowOption.LONG in vm.options.value)
    }

    /** 徽标选择与重置恢复默认展示。 */
    @Test
    fun selectsBadgeAndResets() {
        val vm = ListGuideViewModel()
        vm.toggle(RowOption.LONG, true)
        vm.toggle(RowOption.START, false)
        vm.selectBadge(2)
        assertEquals(2, vm.badge.value)
        assertEquals(RowOption.entries.filter { it.initial }.toSet() - RowOption.START + RowOption.LONG, vm.options.value)
        vm.reset()
        assertEquals(RowOption.entries.filter { it.initial }.toSet(), vm.options.value)
        assertEquals(0, vm.badge.value)
    }
}
