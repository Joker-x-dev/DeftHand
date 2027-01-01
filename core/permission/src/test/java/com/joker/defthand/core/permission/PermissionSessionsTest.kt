package com.joker.defthand.core.permission

import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.junit.Test

/** 权限面板的并发结算和导航交接测试。 */
class PermissionSessionsTest {
    /** 隐藏过程中拒绝竞争请求，回调内允许立即申请下一面板。 */
    @Test
    fun releaseAfterHideBeforeCallback() {
        val results = mutableListOf<String>()
        lateinit var sessions: PermissionSessions
        lateinit var first: PermissionSessions.Session
        lateinit var next: PermissionSessions.Session
        sessions = PermissionSessions {
            first.finish(false)
            assertNull(sessions.open { results.add("busy=$it") })
        }
        first = assertNotNull(sessions.open { granted ->
            results.add("first=$granted")
            next = assertNotNull(sessions.open { results.add("next=$it") })
        })
        first.finish(true)
        first.finish(false)
        next.finish(false)
        assertEquals(listOf("busy=false", "first=true", "busy=false", "next=false"), results)
    }

    /** 返回动作重复调用只复检一次，同一目标的待领取动作不被覆盖。 */
    @Test
    fun transferPreservesOriginalReturn() {
        val target = AtomicReference<(() -> Unit)?>()
        val results = mutableListOf<Boolean>()
        val sessions = PermissionSessions {}
        val first = assertNotNull(sessions.open { results.add(it) })
        first.transfer(target, { results.add(true) }) {}
        first.finish(false)
        val second = assertNotNull(sessions.open { results.add(it) })
        second.transfer(target, { error("不得覆盖首次请求") }) { error("不得重复跳转") }
        val back = assertNotNull(target.getAndSet(null))
        repeat(3) { back() }
        assertEquals(listOf(false, true), results)
    }

    /** 放行、取消和页面交接同步竞争，每轮必须隐藏一次且只交付一个结果。 */
    @Test
    fun concurrentEventsSettleOnce() {
        val pool = Executors.newFixedThreadPool(3)
        try {
            repeat(100) {
                val hides = AtomicInteger()
                val results = AtomicInteger()
                val sessions = PermissionSessions { hides.incrementAndGet() }
                val session = assertNotNull(sessions.open { results.incrementAndGet() })
                val target = AtomicReference<(() -> Unit)?>()
                val barrier = CyclicBarrier(3)
                val tasks = listOf<() -> Unit>(
                    { session.finish(true) },
                    { session.finish(false) },
                    { session.transfer(target, { results.incrementAndGet() }) {} },
                ).map { event ->
                    pool.submit {
                        barrier.await(5, TimeUnit.SECONDS)
                        event()
                    }
                }
                tasks.forEach { it.get(10, TimeUnit.SECONDS) }
                target.get()?.invoke()
                assertEquals(1, hides.get())
                assertEquals(1, results.get())
            }
        } finally {
            pool.shutdownNow()
        }
    }
}
