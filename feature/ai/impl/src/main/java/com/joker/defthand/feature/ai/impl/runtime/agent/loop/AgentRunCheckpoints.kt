package com.joker.defthand.feature.ai.impl.runtime.agent.loop

import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.throwIfCancelled
import kotlinx.coroutines.delay

/**
 * Agent 运行检查点。
 *
 * 取消立即终止；暂停在当前检查点挂起，恢复后继续。暂停不作用于已经发出的模型请求，
 * 只在轮次边界与每次工具调用之前生效。
 *
 * @author Joker.X
 */
internal object AgentRunCheckpoints {

    /** 暂停状态下的检查间隔毫秒数。 */
    private const val PAUSE_POLL_MS = 50L

    /**
     * 等待运行检查点。
     *
     * 取消立即终止；暂停在当前检查点挂起，恢复后继续。暂停不作用于已经发出的模型请求，只在轮次边界与
     * 每次工具调用之前生效。
     *
     * @param control 运行控制入口
     * @throws CancellationException 运行已取消时
     * @author Joker.X
     */
    internal suspend fun awaitCheckpoint(control: AgentRunControl) {
        control.throwIfCancelled()
        while (control.isPaused) {
            control.throwIfCancelled()
            delay(PAUSE_POLL_MS)
        }
        control.throwIfCancelled()
    }
}
