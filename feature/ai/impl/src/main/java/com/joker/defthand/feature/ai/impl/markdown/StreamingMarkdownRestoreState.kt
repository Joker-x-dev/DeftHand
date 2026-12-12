package com.joker.defthand.feature.ai.impl.markdown

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * 流式恢复动画的边界状态。
 *
 * 恢复边界由已排版的内容决定，旧页面的布局回调不能解除新一轮暂停。
 *
 * @author Joker.X
 */
internal class StreamingMarkdownRestoreState {

    /** 轮次标识，用于丢弃过期布局回调。 */
    var generation by mutableIntStateOf(0)
        private set

    /** 进入页面时的已排版基线。 */
    private var baseline: String? = null

    /**
     * 开始一轮恢复。
     *
     * @param content 当前内容
     * @author Joker.X
     */
    fun begin(content: String) {
        generation += 1
        baseline = content
    }

    /**
     * 暂停恢复。
     *
     * @author Joker.X
     */
    fun pause() {
        generation += 1
        baseline = null
    }

    /**
     * 记录一次排版完成，判断是否可以开放增量动画。
     *
     * @param generation 发起时的轮次
     * @param renderedContent 已排版内容
     * @param currentContent 当前内容
     * @return 已追平基线时为 true
     * @author Joker.X
     */
    fun completeLayout(generation: Int, renderedContent: String, currentContent: String): Boolean {
        val pending = baseline ?: return false
        if (generation != this.generation) return false
        val caughtUp = renderedContent == currentContent ||
            (renderedContent.startsWith(pending) && currentContent.startsWith(renderedContent))
        if (!caughtUp) return false
        baseline = null
        return true
    }
}

/**
 * 判断解析快照是否与当前内容一致且已结束。
 *
 * @param content 当前内容
 * @param isStreaming 是否仍在流式输出
 * @param snapshotContent 快照内容
 * @param snapshotComplete 快照是否终态
 * @return 完全一致且为终态时为 true
 * @author Joker.X
 */
internal fun isStreamingMarkdownTargetComplete(
    content: String,
    isStreaming: Boolean,
    snapshotContent: String?,
    snapshotComplete: Boolean,
): Boolean = !isStreaming && snapshotComplete && snapshotContent == content
