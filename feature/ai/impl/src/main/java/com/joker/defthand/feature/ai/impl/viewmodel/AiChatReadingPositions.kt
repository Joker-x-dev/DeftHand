package com.joker.defthand.feature.ai.impl.viewmodel

/**
 * 在页面所属 ViewModel 存活期间按会话保留阅读位置，不持有组合、消息正文或布局对象。
 */
internal class AiChatReadingPositions {
    /** 首次实际展示消息后保持标记，返回页面时不重复播放启动动画。 */
    var hasPresentedMessages = false
        private set

    /** 记录当前页面生命周期内的首次消息展示。 */
    fun markPresented() {
        hasPresentedMessages = true
    }

    /** 最近离开的会话位置，按保存顺序淘汰。 */
    private val positions = linkedMapOf<String, Position>()

    /**
     * 列表阅读锚点。
     *
     * @property index 首个可见项索引
     * @property offset 项目滚出视口的像素量
     */
    data class Position(val index: Int, val offset: Int)

    /**
     * 读取有效位置，历史被删除后忽略越界索引。
     *
     * @param id 会话标识
     * @param size 消息数
     * @return 可恢复的锚点，空值表示贴底
     */
    fun restore(id: String?, size: Int): Position? = positions[id]?.takeIf { it.index in 0 until size }

    /**
     * 保存上翻位置，贴底会话重新进入时直接显示最新消息。
     *
     * @param id 会话标识
     * @param position 阅读锚点，空值表示贴底
     */
    fun save(id: String?, position: Position?) {
        if (id == null) return
        positions.remove(id)
        if (position == null) return
        positions[id] = position
        if (positions.size > MAX_POSITIONS) positions.remove(positions.keys.first())
    }

    private companion object {
        /** 单个页面保留的最近会话数量上限。 */
        const val MAX_POSITIONS = 32
    }
}
