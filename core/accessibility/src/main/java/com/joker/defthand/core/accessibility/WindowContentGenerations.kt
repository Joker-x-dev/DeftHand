package com.joker.defthand.core.accessibility

/**
 * 窗口内容代际。
 *
 * 窗口内容每次变化都会推进对应窗口的代际；代际取自全局单调序列，而不是按窗口自增，
 * 因此窗口被移除、被容量淘汰或系统复用同一窗口标识后，旧快照的代际不会再次命中。
 *
 * @param capacity 保留代际的窗口数量上限，超出后淘汰最早写入的窗口
 * @author Joker.X
 */
class WindowContentGenerations(private val capacity: Int = DEFAULT_CAPACITY) {

    /** 窗口标识到内容代际的映射，按写入顺序淘汰。 */
    private val generations = linkedMapOf<Int, Long>()

    /** 全局单调序列，保证不同窗口与不同生命周期之间的代际不会重复。 */
    private var sequence = 0L

    init {
        require(capacity > 0) { "窗口代际容量必须大于 0" }
    }

    /**
     * 读取窗口当前的内容代际。
     *
     * 首次读取的窗口会分配新的代际并占用一个容量位置。
     *
     * @param windowId 窗口标识
     * @return 内容代际
     * @author Joker.X
     */
    @Synchronized
    fun current(windowId: Int): Long = generations[windowId] ?: advance(windowId)

    /**
     * 推进窗口的内容代际。
     *
     * @param windowId 窗口标识
     * @return 推进后的内容代际
     * @author Joker.X
     */
    @Synchronized
    fun advance(windowId: Int): Long {
        val generation = ++sequence
        generations.remove(windowId)
        generations[windowId] = generation
        while (generations.size > capacity) {
            generations.remove(generations.keys.first())
        }
        return generation
    }

    /**
     * 移除窗口的代际记录。
     *
     * 记录移除后再次读取会分配新代际，旧快照无法继续命中。
     *
     * @param windowId 窗口标识
     * @author Joker.X
     */
    @Synchronized
    fun remove(windowId: Int) {
        generations.remove(windowId)
    }

    /**
     * 清空全部窗口的代际记录。
     *
     * 单调序列不回退，清空后的任何窗口都会分配新代际。
     *
     * @author Joker.X
     */
    @Synchronized
    fun clear() {
        generations.clear()
    }

    companion object {

        /** 默认保留的窗口数量。 */
        const val DEFAULT_CAPACITY = 256
    }
}
