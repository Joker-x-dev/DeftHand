package com.joker.defthand.feature.ai.impl.runtime.subagent

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore

/**
 * 子代理并发闸门。
 *
 * 同时运行的子代理数量有上限：占用名额失败时立即返回而不是排队等待，主 Agent 因此能在同一轮内
 * 得到「并发已满」的确定结果并调整策略。名额在子代理运行结束时归还，异常路径与取消路径都会释放，
 * 不会因为单次失败永久占用。
 *
 * [activeCount] 对外暴露当前占用名额，供进度展示与诊断使用。
 *
 * @author Joker.X
 */
@Singleton
internal class SubagentConcurrencyGate @Inject constructor() {

    /** 名额信号量。 */
    private val semaphore = Semaphore(MAX_CONCURRENT)

    /** 当前占用的子代理数量。 */
    private val _activeCount = MutableStateFlow(0)

    /** 对外暴露的占用数量。 */
    val activeCount: StateFlow<Int> = _activeCount.asStateFlow()

    /**
     * 尝试占用一个并发名额。
     *
     * @return 占用成功时为 true，并发已满时为 false
     * @author Joker.X
     */
    fun tryAcquire(): Boolean {
        if (!semaphore.tryAcquire()) return false
        _activeCount.value = _activeCount.value + 1
        return true
    }

    /**
     * 归还一个并发名额。
     *
     * 与 [tryAcquire] 成对调用；未占用时调用会被忽略，避免释放不存在的名额。
     *
     * @author Joker.X
     */
    fun release() {
        if (_activeCount.value <= 0) return
        _activeCount.value = _activeCount.value - 1
        semaphore.release()
    }

    companion object {

        /** 同时运行的子代理数量上限。 */
        const val MAX_CONCURRENT = 3
    }
}
