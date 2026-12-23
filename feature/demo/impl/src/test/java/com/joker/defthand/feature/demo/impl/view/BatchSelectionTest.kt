package com.joker.defthand.feature.demo.impl.view

import androidx.compose.runtime.mutableStateOf
import com.joker.defthand.core.ui.component.list.MultiSelectionState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 批量选择对可见范围、退出动画与恢复操作的约束。 */
class BatchSelectionTest {
    /** 选择模式和键集合。 */
    private val selection = MultiSelectionState<Int>()

    /** 三条独立示例。 */
    private val batch = BatchSelection(listOf(1, 2, 3), selection, mutableStateOf(emptyList()))

    /** 清除最后一项自动退出，空移除不产生恢复入口。 */
    @Test
    fun deselectLastExits() {
        batch.check(2, true)
        batch.check(2, false)
        batch.remove()
        assertFalse(selection.active)
        assertFalse(batch.canRestore)
        assertEquals(listOf(1, 2, 3), batch.visible)
    }

    /** 部分移除时拦截旧行事件，全选仅覆盖剩余行，恢复按原顺序排列。 */
    @Test
    fun removeSelectAndRestore() {
        batch.check(2, true)
        batch.remove()
        assertTrue(batch.canRestore)
        batch.check(2, true)
        assertTrue(batch.selected.isEmpty())
        batch.selectAll()
        assertEquals(setOf(1, 3), batch.selected)
        batch.clear()
        assertFalse(selection.active)
        assertEquals(listOf(1, 3), batch.visible)
        batch.restore()
        assertEquals(listOf(1, 2, 3), batch.visible)
        assertFalse(batch.canRestore)
    }

    /** 进入和退出各切换一次模式，中间增减勾选不改变模式。 */
    @Test
    fun modeChangesOnlyAtSelectionBoundaries() {
        assertTrue(batch.canOpen(1))
        batch.check(1, true)
        assertTrue(batch.selecting)
        assertFalse(batch.canOpen(2))
        batch.selectAll()
        batch.check(1, false)
        assertTrue(batch.selecting)
        assertFalse(batch.canOpen(1))
        batch.remove()
        assertFalse(batch.selecting)
        assertTrue(batch.canOpen(1))
        assertFalse(batch.canOpen(2))
    }

    /** 空列表不可全选，恢复不重建旧选择。 */
    @Test
    fun emptyListCannotEnterSelection() {
        batch.selectAll()
        batch.remove()
        batch.selectAll()
        assertFalse(selection.active)
        assertTrue(batch.visible.isEmpty())
        batch.restore()
        assertTrue(batch.selected.isEmpty())
        assertEquals(listOf(1, 2, 3), batch.visible)
    }
}
