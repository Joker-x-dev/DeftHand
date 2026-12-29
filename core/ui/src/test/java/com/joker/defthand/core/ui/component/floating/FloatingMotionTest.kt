package com.joker.defthand.core.ui.component.floating

import androidx.compose.ui.geometry.Offset
import kotlin.test.Test
import kotlin.test.assertEquals

/** 校验三种停靠策略与极端窗口尺寸下的安全范围。 */
class FloatingMotionTest {
    /** 同一落点下，仅惯性模式允许速度改变停靠方向。 */
    @Test
    fun releaseDirection() {
        val limit = Offset(300f, 400f)
        val start = Offset(100f, 150f)
        val fling = Offset(1000f, 500f)
        assertEquals(start, FloatingDock.Free.destination(start, fling, limit))
        assertEquals(Offset(0f, 150f), FloatingDock.Nearest.destination(start, fling, limit))
        assertEquals(Offset(300f, 210f), FloatingDock.Inertia.destination(start, fling, limit))
        assertEquals(Offset(0f, 90f), FloatingDock.Inertia.destination(Offset(200f, 150f), -fling, limit))
    }

    /** 快速甩动时限制纵向漂移，窗口无法移动时落点固定在原点。 */
    @Test
    fun clampRelease() {
        val limit = Offset(300f, 400f)
        val fling = Offset(0f, 10000f)
        assertEquals(Offset(0f, 100f), FloatingDock.Inertia.destination(Offset.Zero, fling, limit))
        assertEquals(limit, FloatingDock.Inertia.destination(limit, fling, limit))
        FloatingDock.entries.forEach {
            assertEquals(Offset.Zero, it.destination(limit, fling, Offset.Zero))
        }
    }

    /** 半隐藏只发生在左右边缘，中间位置与过窄屏幕保持不动。 */
    @Test
    fun tuckAtEdgesOnly() {
        assertEquals(-40, tuckedWindowX(10, 80, 400, 10, 1f))
        assertEquals(360, tuckedWindowX(310, 80, 400, 10, 1f))
        assertEquals(-15, tuckedWindowX(10, 80, 400, 10, 0.5f))
        assertEquals(10, tuckedWindowX(10, 80, 400, 10, 0f))
        assertEquals(120, tuckedWindowX(120, 80, 400, 10, 1f))
        assertEquals(10, tuckedWindowX(10, 80, 90, 10, 1f))
    }
}
