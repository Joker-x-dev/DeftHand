package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import java.util.concurrent.CancellationException

/**
 * Provider 层的运行控制协同。
 *
 * 模型请求是阻塞式流式读取，取消与暂停必须在读取循环与重试等待中显式检查；
 * 取消以 [CancellationException] 表达，交由上层统一处理为运行终止。
 *
 * @author Joker.X
 */

/** 重试等待的轮询粒度，兼顾取消响应速度与空转开销。 */
private const val RETRY_POLL_MS = 100L

/**
 * 运行已取消时抛出取消异常。
 *
 * @throws CancellationException 运行已取消时
 * @author Joker.X
 */
internal fun AgentRunControl.throwIfCancelled() {
    if (isCancelled) throw CancellationException("模型请求已取消")
}

/**
 * 等待重试间隔。
 *
 * 等待期间按固定粒度检查取消；暂停状态下保持剩余等待时间不变，恢复后继续倒计时。
 *
 * @param delayMs 重试间隔毫秒数
 * @throws CancellationException 运行已取消时
 * @author Joker.X
 */
internal fun AgentRunControl.awaitRetryDelay(delayMs: Long) {
    var remaining = delayMs
    while (remaining > 0) {
        if (isCancelled) throw CancellationException("模型请求已取消")
        if (isPaused) {
            Thread.sleep(RETRY_POLL_MS)
            continue
        }
        val slice = minOf(remaining, RETRY_POLL_MS)
        Thread.sleep(slice)
        remaining -= slice
    }
    if (isCancelled) throw CancellationException("模型请求已取消")
}
