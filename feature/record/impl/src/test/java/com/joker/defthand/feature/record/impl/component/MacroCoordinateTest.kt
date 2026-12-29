package com.joker.defthand.feature.record.impl.component

import kotlin.test.Test
import kotlin.test.assertEquals

/** 宏快捷键拖动与屏幕缩放的边界。 */
class MacroCoordinateTest {
    /** 自由拖动不吸边。 */
    @Test
    fun retainsReleasedPosition() {
        assertEquals(117, macroCoordinate(117, 360, 80))
    }

    /** 旋转或变更按键大小后整键仍处于可见范围。 */
    @Test
    fun clampsToVisibleBounds() {
        assertEquals(0, macroCoordinate(-20, 360, 80))
        assertEquals(280, macroCoordinate(340, 360, 80))
        assertEquals(0, macroCoordinate(40, 60, 80))
    }
}
