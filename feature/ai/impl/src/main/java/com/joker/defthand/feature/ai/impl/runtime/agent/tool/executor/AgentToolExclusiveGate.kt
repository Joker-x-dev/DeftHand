package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 屏幕与设备修改操作的进程内共享闸门。
 *
 * 内置 Agent 与本地 MCP 外部调用共用同一实例；受保护工具在闸门内执行，同一时刻只有一个
 * 调用进入屏幕操作通道或设备执行层。等待与执行都响应协程取消，取消时自动释放闸门。
 *
 * @author Joker.X
 */
@Singleton
internal class AgentToolExclusiveGate @Inject constructor() {

    /** 公平互斥量，按到达顺序串行执行受保护工具。 */
    private val mutex = Mutex()

    /**
     * 在共享独占范围内执行一段工具逻辑。
     *
     * @param block 受保护的挂起执行逻辑
     * @return 执行逻辑的返回值
     * @author Joker.X
     */
    suspend fun <T> withExclusive(block: suspend () -> T): T = mutex.withLock { block() }
}
