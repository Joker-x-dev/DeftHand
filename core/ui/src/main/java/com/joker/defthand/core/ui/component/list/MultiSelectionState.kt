package com.joker.defthand.core.ui.component.list

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * 列表多选状态。
 *
 * 承载长按进入选择模式、点选切换、全选与反选等交互，供需要批量操作的规则列表页面复用。
 * 选择集合只保存键，页面按当前可见键集合做交集，避免订阅或配置变化后留下失效选中项。
 *
 * @param K 列表项键类型
 * @author Joker.X
 */
@Stable
class MultiSelectionState<K> {

    /** 选择模式与选中键的完整状态。 */
    private data class Selection<K>(
        val active: Boolean = false,
        val keys: Set<K> = emptySet(),
    )

    private var selection by mutableStateOf(Selection<K>())

    /** 已选中的键集合。 */
    val selectedKeys: Set<K>
        get() = selection.keys

    /** 是否处于选择模式。 */
    val active: Boolean
        get() = selection.active

    /**
     * 选中单个键并进入选择模式。
     *
     * @param key 列表项键
     * @author Joker.X
     */
    fun select(key: K) {
        selection = Selection(active = true, keys = selectedKeys + key)
    }

    /**
     * 批量选中。
     *
     * @param keys 列表项键集合
     * @author Joker.X
     */
    fun selectMany(keys: Iterable<K>) {
        selection = Selection(active = true, keys = selectedKeys + keys)
    }

    /**
     * 批量取消选中。
     *
     * @param keys 列表项键集合
     * @author Joker.X
     */
    fun deselectMany(keys: Iterable<K>) {
        selection = selection.copy(keys = selectedKeys - keys.toSet())
    }

    /**
     * 切换单个键的选中状态。
     *
     * @param key 列表项键
     * @author Joker.X
     */
    fun toggle(key: K) {
        val keys = if (key in selectedKeys) selectedKeys - key else selectedKeys + key
        selection = Selection(active = true, keys = keys)
    }

    /**
     * 全选给定键。
     *
     * @param keys 列表项键集合
     * @author Joker.X
     */
    fun selectAll(keys: Iterable<K>) {
        selection = Selection(active = true, keys = keys.toSet())
    }

    /**
     * 反选给定键。
     *
     * @param keys 列表项键集合
     * @author Joker.X
     */
    fun invert(keys: Iterable<K>) {
        selection = Selection(active = true, keys = keys.toSet() - selectedKeys)
    }

    /**
     * 按最新可选项收敛选中集合。
     *
     * 可选项为空时退出选择模式；否则只保留仍然存在的选中项，避免数据变化后残留无效选中。
     *
     * @param keys 当前可选的键集合
     * @author Joker.X
     */
    fun retain(keys: Set<K>) {
        if (keys.isEmpty()) {
            clear()
        } else {
            selection = selection.copy(keys = selectedKeys intersect keys)
        }
    }

    /** 退出选择模式并清空选中。 */
    fun clear() {
        selection = Selection()
    }
}

/**
 * 记住一个 [MultiSelectionState]。
 *
 * @param K 列表项键类型
 * @return 多选状态
 * @author Joker.X
 */
@Composable
fun <K> rememberMultiSelectionState(): MultiSelectionState<K> = remember { MultiSelectionState() }
