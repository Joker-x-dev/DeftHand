package com.joker.defthand.feature.ai.impl.markdown

import androidx.compose.runtime.State
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.text.TextLayoutResult
import kotlin.math.max
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive

/**
 * 一条回答只使用一个显现时钟，按源码顺序在文档块之间分配同一帧的推进量。
 *
 * 解析和文本排版仅在目标文本变化时发生；帧间推进只更新普通字段并调用重绘。只有显现跨入
 * 新行时才额外请求一次测量以增长消息高度，全程不写组合状态，因此字符帧不会触发重组或重新排版。
 *
 * @author Joker.X
 */
@Stable
internal class SmoothTextRevealCoordinator {

    /** 按源码偏移排序的显现记录。 */
    private val records = sortedMapOf<RevealBlockKey, RevealRecord>()

    /** 无待显现内容时的等待通道。 */
    private val wakeups = Channel<Unit>(capacity = Channel.CONFLATED)

    /** 是否已排空全部待显现字符。 */
    private val drainedState = MutableStateFlow(true)

    /** 已开始显现的块，供列表标记与正文共用同一生命周期。 */
    private val startedState = mutableStateOf<Set<RevealBlockKey>>(emptySet())

    /** 是否处于暂停且追平状态。 */
    private var animationsPaused = false

    /** 排空状态流。 */
    val drained: StateFlow<Boolean> = drainedState

    /** 已开始显现的块集合。 */
    val started: State<Set<RevealBlockKey>> get() = startedState

    /** 是否已暂停动画。 */
    val isAnimationPaused: Boolean
        get() = animationsPaused

    /**
     * 页面不可见时帧时钟会停，但运行层仍可能继续追加文本。
     *
     * 此时直接追平当前目标并让后续排版结果立即完成，避免回到页面后补播后台积压的动画。
     *
     * @author Joker.X
     */
    fun pauseAnimationsAndCatchUp() {
        animationsPaused = true
        records.values.forEach(::completeRecord)
        updateDrainedState()
        wakeups.trySend(Unit)
    }

    /**
     * 恢复动画，并把已有内容视为已看完。
     *
     * @author Joker.X
     */
    fun resumeAnimationsAfterCatchUp() {
        records.values.forEach(::completeRecord)
        updateDrainedState()
        animationsPaused = false
        wakeups.trySend(Unit)
    }

    /**
     * 保留仍在文档中的块记录。
     *
     * @param activeBlocks 当前文档的文本块标识
     * @author Joker.X
     */
    fun retainBlocks(activeBlocks: Set<RevealBlockKey>) {
        val iterator = records.iterator()
        var removedPendingBlock = false
        while (iterator.hasNext()) {
            val (_, record) = iterator.next()
            if (record.key !in activeBlocks) {
                removedPendingBlock = removedPendingBlock || record.progress < record.targetCount
                iterator.remove()
            }
        }
        val retainedStarted = startedState.value.intersect(activeBlocks)
        if (retainedStarted != startedState.value) {
            startedState.value = retainedStarted
        }
        if (removedPendingBlock || records.none { (_, record) -> record.progress < record.targetCount }) {
            updateDrainedState()
        }
        wakeups.trySend(Unit)
    }

    /**
     * 绑定文本块节点。
     *
     * @param key 块标识
     * @param node 绘制节点
     * @param text 已排版文本
     * @param layoutResult 排版结果
     * @author Joker.X
     */
    fun attach(
        key: RevealBlockKey,
        node: SmoothTextRevealNode,
        text: String?,
        layoutResult: TextLayoutResult?,
    ) {
        val record = records.getOrPut(key) { RevealRecord(key) }
        record.node = node
        if (text != null && layoutResult != null) {
            updateRecord(record, text, layoutResult)
        }
        wakeups.trySend(Unit)
    }

    /**
     * 解绑文本块节点。
     *
     * @param key 块标识
     * @param node 绘制节点
     * @author Joker.X
     */
    fun detach(key: RevealBlockKey, node: SmoothTextRevealNode) {
        val record = records[key]?.takeIf { it.node === node } ?: return
        record.node = null
        // 已离开组合的块不再消费帧时钟；保留完成进度，重挂载时只显现后续新增文本。
        completeRecord(record)
        updateDrainedState()
        wakeups.trySend(Unit)
    }

    /**
     * 更新文本排版结果。
     *
     * @param key 块标识
     * @param node 绘制节点，可为空
     * @param text 已排版文本
     * @param layoutResult 排版结果
     * @author Joker.X
     */
    fun updateLayout(
        key: RevealBlockKey,
        node: SmoothTextRevealNode?,
        text: String,
        layoutResult: TextLayoutResult,
    ) {
        val record = records.getOrPut(key) { RevealRecord(key) }
        if (node != null) record.node = node
        updateRecord(record, text, layoutResult)
        wakeups.trySend(Unit)
    }

    /**
     * 读取块当前的绘制快照。
     *
     * @param key 块标识
     * @return 绘制快照，未排版时为 null
     * @author Joker.X
     */
    fun drawSnapshot(key: RevealBlockKey): RevealDrawSnapshot? {
        val record = records[key] ?: return null
        if (record.layoutResult == null) return null
        return record.drawSnapshot
    }

    /**
     * 运行逐帧显现时钟。
     *
     * @author Joker.X
     */
    suspend fun runFrameClock() {
        while (currentCoroutineContext().isActive) {
            val active = firstPendingRecord()
            if (active == null) {
                updateDrainedState()
                wakeups.receive()
                continue
            }

            drainedState.value = false
            var previousFrameNanos = withFrameNanos { it }
            while (currentCoroutineContext().isActive) {
                if (firstPendingRecord() == null) break
                val frameNanos = withFrameNanos { it }
                val elapsedSeconds = ((frameNanos - previousFrameNanos) / NANOS_PER_SECOND)
                    .coerceIn(0f, MAX_FRAME_DELTA_SECONDS)
                previousFrameNanos = frameNanos

                val totalBacklog = records.values.sumOf { candidate ->
                    max(0.0, (candidate.targetCount - candidate.progress).toDouble())
                }.toFloat()
                var remainingAdvance = advanceSmoothReveal(
                    current = 0f,
                    target = totalBacklog,
                    elapsedSeconds = elapsedSeconds,
                    totalBacklog = totalBacklog,
                )
                val newlyStarted = mutableSetOf<RevealBlockKey>()
                // 块结束后剩余的推进量继续用于下一块，避免短段落把追赶速度限制为每帧一块。
                for (record in records.values) {
                    if (remainingAdvance <= 0f) break
                    if (record.node == null || record.layoutResult == null) continue
                    val pending = record.targetCount - record.progress
                    if (pending <= 0f) continue
                    val advance = remainingAdvance.coerceAtMost(pending)
                    record.progress = (record.progress + advance).coerceAtMost(record.targetCount)
                    remainingAdvance -= advance
                    if (record.key !in startedState.value) newlyStarted += record.key
                    record.node?.onRevealDataChanged()
                }
                if (newlyStarted.isNotEmpty()) startedState.value = startedState.value + newlyStarted
                updateDrainedState()
            }
        }
    }

    /**
     * 更新一条显现记录。
     *
     * @param record 显现记录
     * @param text 已排版文本
     * @param layoutResult 排版结果
     * @author Joker.X
     */
    private fun updateRecord(
        record: RevealRecord,
        text: String,
        layoutResult: TextLayoutResult,
    ) {
        if (text != record.text) {
            // 流式文本只追加不修改，但行内语法闭合会让渲染文本丢掉标记字符而变短或错位。
            // 此时进度只能保持单调前进：一旦回退，已显现的文字会消失并重新打字，表现为输出反复闪烁。
            record.boundaries = updateGraphemeBoundaries(
                previousText = record.text,
                previousBoundaries = record.boundaries,
                text = text,
            )
            record.text = text
            record.targetCount = record.boundaries.lastIndex.toFloat()
            record.progress = record.progress.coerceAtMost(record.targetCount)
        }
        if (record.layoutResult !== layoutResult) {
            record.layoutResult = layoutResult
        }
        if (animationsPaused || record.node == null) completeRecord(record)
        updateDrainedState()
        record.node?.onRevealDataChanged()
    }

    /**
     * 立即完成一条记录的显现。
     *
     * @param record 显现记录
     * @author Joker.X
     */
    private fun completeRecord(record: RevealRecord) {
        record.progress = record.targetCount
        if (record.targetCount > 0f && record.key !in startedState.value) {
            startedState.value = startedState.value + record.key
        }
        record.node?.onRevealDataChanged()
    }

    /**
     * 读取首个仍有待显现字符的记录。
     *
     * @return 待显现记录，没有时为 null
     * @author Joker.X
     */
    private fun firstPendingRecord(): RevealRecord? = records.values.firstOrNull { record ->
        record.progress < record.targetCount && record.node != null && record.layoutResult != null
    }

    /**
     * 刷新排空状态。
     *
     * @author Joker.X
     */
    private fun updateDrainedState() {
        drainedState.value = records.values.none { record -> record.progress < record.targetCount }
    }
}

/** 每秒纳秒数。 */
private const val NANOS_PER_SECOND = 1_000_000_000f

/** 单帧最大时间增量，避免卡顿后一次跳出大段文字。 */
private const val MAX_FRAME_DELTA_SECONDS = 0.05f
