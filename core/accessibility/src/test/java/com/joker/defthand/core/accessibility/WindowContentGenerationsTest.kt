package com.joker.defthand.core.accessibility

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 窗口内容代际测试。
 *
 * 覆盖代际分配、推进、移除、容量淘汰与清空后的单调性，保证复用窗口标识时旧快照无法命中。
 *
 * @author Joker.X
 */
class WindowContentGenerationsTest {

    /** 首次读取分配代际，重复读取保持稳定。 */
    @Test
    fun `首次读取分配代际且重复读取稳定`() {
        val generations = WindowContentGenerations()
        val first = generations.current(1)
        assertTrue(first > 0L)
        assertEquals(first, generations.current(1))
    }

    /** 推进后读取返回新代际。 */
    @Test
    fun `推进后读取返回新代际`() {
        val generations = WindowContentGenerations()
        val first = generations.current(1)
        val advanced = generations.advance(1)
        assertTrue(advanced > first)
        assertEquals(advanced, generations.current(1))
    }

    /** 移除后重新读取分配新代际。 */
    @Test
    fun `移除后重新读取分配新代际`() {
        val generations = WindowContentGenerations()
        val first = generations.current(1)
        generations.remove(1)
        assertTrue(generations.current(1) > first)
    }

    /** 容量淘汰的窗口重新读取时分配新代际。 */
    @Test
    fun `容量淘汰后窗口分配新代际`() {
        val generations = WindowContentGenerations(capacity = 2)
        val first = generations.current(1)
        generations.current(2)
        generations.current(3)
        assertTrue(generations.current(1) > first)
    }

    /** 清空后代际继续递增。 */
    @Test
    fun `清空后代际继续递增`() {
        val generations = WindowContentGenerations()
        val first = generations.current(1)
        generations.clear()
        assertTrue(generations.current(1) > first)
    }

    /** 容量必须为正数。 */
    @Test
    fun `容量必须为正数`() {
        assertFailsWith<IllegalArgumentException> { WindowContentGenerations(capacity = 0) }
    }
}
