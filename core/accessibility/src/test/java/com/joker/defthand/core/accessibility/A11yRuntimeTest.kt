package com.joker.defthand.core.accessibility

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 无障碍窗口运行态测试。
 *
 * 覆盖层在应用启动阶段就订阅运行态，无障碍服务通常在之后才连接；
 * 订阅必须落在长生命周期的状态流上，才能收到之后的连接事件。
 *
 * @author Joker.X
 */
class A11yRuntimeTest {

    /** 订阅早于服务连接时仍能收到连接事件。 */
    @Test
    fun `订阅早于服务连接仍能收到运行态`() = runBlocking {
        // 订阅发生时窗口宿主尚未注册，运行态为未连接
        val waiting = async(start = CoroutineStart.UNDISPATCHED) {
            A11yRuntime.windowRunning.first { it }
        }
        try {
            // 模拟无障碍服务在订阅之后才连接
            A11yPresence.update(true)
            assertTrue(withTimeout(2_000) { waiting.await() })
        } finally {
            A11yPresence.update(false)
            waiting.cancel()
        }
    }
}
