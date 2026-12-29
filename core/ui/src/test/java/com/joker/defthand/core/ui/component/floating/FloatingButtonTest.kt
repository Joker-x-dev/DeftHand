package com.joker.defthand.core.ui.component.floating

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 检查悬浮窗主色、辅助色和禁用文字的可读性。 */
class FloatingButtonTest {
    /** 不同主题底色下，低对比颜色向可读的一端收敛。 */
    @Test
    fun correctLowContrast() {
        val samples = listOf(Color.White, Color.Black, Color.Gray, Color(0xFF007AFF), Color(0xFF1C2127))
        for (base in samples) {
            for (color in samples) {
                val result = readableFloatingColor(color, base)
                val a = result.luminance() + 0.05f
                val b = base.luminance() + 0.05f
                assertTrue(maxOf(a, b) / minOf(a, b) >= 4.5f, "$color on $base")
            }
        }
    }

    /** 满足对比度的颜色保持原值。 */
    @Test
    fun keepReadableThemeColor() {
        assertEquals(Color.Blue, readableFloatingColor(Color.Blue, Color.White))
    }
}
