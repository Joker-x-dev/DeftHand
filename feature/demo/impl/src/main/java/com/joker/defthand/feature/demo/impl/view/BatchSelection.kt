package com.joker.defthand.feature.demo.impl.view

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.joker.defthand.core.ui.component.list.MultiSelectionState

/**
 * 多选示例的可见范围与选择约束。移除记录可恢复，选择仅在当前页面有效。
 * @param items 全部示例键
 * @param selection 页面持有的选择状态
 * @param removedState 已移除的键
 */
internal class BatchSelection(
    private val items: List<Int>,
    private val selection: MultiSelectionState<Int>,
    removedState: MutableState<List<Int>>,
) {
    /** 保留移除顺序，恢复时按原列表排序。 */
    private var removed by removedState

    /** 可操作的行，排除正在退出的项。 */
    val visible get() = items.filterNot { it in removed }

    /** 当前选中的可见行。 */
    val selected get() = selection.selectedKeys

    /** 是否处于多选模式，单个勾选变化不改变模式。 */
    val selecting get() = selected.isNotEmpty()

    /**
     * 判断普通模式操作是否可执行。
     * @param id 行键
     * @return 普通模式下可见且未被移除时为真
     */
    fun canOpen(id: Int): Boolean = !selecting && id in visible

    /** 部分移除和全部移除都能恢复。 */
    val canRestore get() = removed.isNotEmpty()

    /**
     * 更新单行，取消最后一项时退出多选。
     * @param id 稳定的行键
     * @param checked 目标勾选状态
     */
    fun check(id: Int, checked: Boolean) {
        if (id !in visible) return
        if (checked) selection.select(id) else selection.deselectMany(listOf(id))
        if (selected.isEmpty()) clear()
    }

    /** 仅选择剩余行，空列表不能进入多选。 */
    fun selectAll() {
        if (visible.isNotEmpty()) selection.selectAll(visible)
    }

    /** 清空勾选并退出。 */
    fun clear() = selection.clear()

    /** 移除选中项并使退出中的回调失效。 */
    fun remove() {
        if (selected.isEmpty()) return
        removed = removed + selected
        clear()
    }

    /** 恢复全部行，不恢复历史勾选。 */
    fun restore() {
        clear()
        removed = emptyList()
    }
}
