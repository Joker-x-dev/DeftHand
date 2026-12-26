package com.joker.defthand.feature.ai.impl.component

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import com.joker.defthand.feature.ai.impl.model.AiChatEntry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 管理会话切换首屏与实时新增消息的一次性入场动画。
 *
 * @param entries 当前列表
 * @param switching 切换到目标会话后是否等待首屏定位
 * @param previousSize 上次完成组合的消息数量
 */
internal class AiMessageAnimationTracker(
    entries: List<AiChatEntry> = emptyList(),
    previousSize: Int = entries.size,
    val switching: Boolean = false,
) {
    /** 首屏定位前为空值，定位后只保留首屏消息键，滚动不扩展集合。 */
    private val firstViewport = mutableStateOf<Set<Any>?>(null)

    /** 只记录本次追加的实时消息，历史回填不分配逐条记录。 */
    private val pending = mutableSetOf<String>()

    /** 预取条目可等待本次自动滚动结束，过期后直接显示终态。 */
    private val expired = mutableStateOf(false)

    /** 新发送的问题需要定位到列表末尾。 */
    val sentQuestion: Boolean

    /** 即使条目已被预取，也需等待实际布局。 */
    private val hasNewMessages: Boolean

    init {
        var sent = false
        for (index in previousSize.coerceAtLeast(0) until entries.size) {
            val entry = entries[index]
            if (entry.fromHistory) continue
            pending.add(entry.key)
            if (entry is AiChatEntry.User) sent = true
        }
        hasNewMessages = pending.isNotEmpty()
        sentQuestion = sent
    }

    /**
     * 首屏布局完成前允许候选条目等待定位，实时消息按键消费一次。
     *
     * @param key 消息稳定键
     * @return 是否需要等待可见性判定
     */
    fun shouldAnimate(key: String): Boolean =
        if (switching) firstViewport.value == null else pending.remove(key)

    /**
     * 锁定切换后的首屏，后续翻阅或预取不能追加动画。
     * @param keys 初始定位完成时视口内的项目键
     */
    fun captureViewport(keys: Set<Any>) {
        if (firstViewport.value == null) firstViewport.value = keys
    }

    /**
     * 等待初始定位，排除预取项和已移出视口的消息。
     * @param key 消息键
     * @param visible 当前可见性
     * @return 是否播放入场动画
     */
    suspend fun awaitEntrance(key: String, visible: () -> Boolean): Boolean {
        if (!switching) return awaitVisible(visible)
        val keys = snapshotFlow { firstViewport.value }.first { it != null }
        return keys?.contains(key) == true && visible()
    }

    /**
     * 等待列表实际展示新增末项，首帧尚未测量时保留动画资格。
     * @param tailVisible 末项可见性
     */
    suspend fun awaitPlacement(tailVisible: () -> Boolean) {
        if (!hasNewMessages) return
        try {
            // 列表未挂载或自动滚动被中断时，限制等待时间。
            withTimeoutOrNull(PLACEMENT_TIMEOUT_MS) {
                snapshotFlow(tailVisible).first { it }
            }
        } finally {
            expire()
        }
    }

    /**
     * 等待预取条目进入视口，屏外条目在自动定位结束后直接显示终态。
     * @param visible 条目是否在视口内
     * @return 是否应播放入场动画
     */
    suspend fun awaitVisible(visible: () -> Boolean): Boolean {
        snapshotFlow { visible() || expired.value }.first { it }
        return visible()
    }

    /** 结束本批消息的动画等待，丢弃尚未组合的屏外条目。 */
    fun expire() {
        pending.clear()
        expired.value = true
    }

    private companion object {
        /** 等待自动定位的最长时间，单位为毫秒。 */
        const val PLACEMENT_TIMEOUT_MS = 600L
    }
}
