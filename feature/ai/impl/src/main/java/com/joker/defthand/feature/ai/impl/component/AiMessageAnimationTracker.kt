package com.joker.defthand.feature.ai.impl.component

/**
 * 消息进场动画的播放记录。
 *
 * 动画只应在新消息出现时播一次，但 LazyColumn 的条目滑出屏幕会被回收，
 * 条目内的 `remember` 随之丢失，滚动回来就重播。这里把「播过没有」提到屏幕级，
 * 按消息 key 去重；会话切换时整体重建，保证首次进入会话仍会播放。
 *
 * @param limit 最多记忆的 key 数量，超出后按插入顺序淘汰，避免长会话无界增长
 * @author Joker.X
 */
class AiMessageAnimationTracker(private val limit: Int = DEFAULT_LIMIT) {

    /** 已播放过的消息 key，保持插入顺序便于淘汰。 */
    private val played = LinkedHashSet<String>()

    /**
     * 判断这条消息是否还需要播放入场动画。
     *
     * 首次调用返回 true 并记录；再次调用返回 false，滚动复用不会重播。
     *
     * @param key 消息 key
     * @return 需要播放时为 true
     * @author Joker.X
     */
    fun shouldAnimate(key: String): Boolean {
        if (played.contains(key)) return false
        played.add(key)
        if (played.size > limit) {
            val iterator = played.iterator()
            if (iterator.hasNext()) {
                iterator.next()
                iterator.remove()
            }
        }
        return true
    }

    private companion object {
        /** 默认记忆条数。 */
        const val DEFAULT_LIMIT = 300
    }
}
