package com.joker.defthand.feature.system.impl.pairing

import kotlinx.coroutines.Job
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 可延长的等待时限。
 *
 * 从最后一次 [extend] 起算 [lengthMs]，用于限制配对会话持续监听配对窗口的时长。
 *
 * @param lengthMs 时限长度
 * @param now 当前时间来源
 * @author Joker.X
 */
internal class SlidingDeadline(
    private val lengthMs: Long,
    private val now: () -> Long,
) {
    @Volatile
    private var until = 0L

    /**
     * 从当前时间重新计算截止时刻。
     *
     * @author Joker.X
     */
    fun extend() {
        until = now() + lengthMs
    }

    /**
     * 等待任务完成，等待期间时限可被推后。
     *
     * @param job 待等待的任务
     * @return 任务在时限内完成时为 true，时限先到为 false
     * @author Joker.X
     */
    suspend fun await(job: Job): Boolean {
        while (true) {
            val left = until - now()
            if (left <= 0) return false
            if (withTimeoutOrNull(left) { job.join() } != null) return true
        }
    }
}
