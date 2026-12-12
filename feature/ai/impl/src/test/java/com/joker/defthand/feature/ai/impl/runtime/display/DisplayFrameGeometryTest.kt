package com.joker.defthand.feature.ai.impl.runtime.display

import android.view.Surface
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * 虚拟屏画面几何换算的单元测试。
 *
 * 覆盖显示方向对逻辑宽高的影响，以及预览尺寸的等比缩放与边界处理。
 *
 * @author Joker.X
 */
class DisplayFrameGeometryTest {

    /**
     * 正立时逻辑宽高与缓冲一致。
     *
     * @author Joker.X
     */
    @Test
    fun rotationZeroKeepsBufferSize() {
        val geometry = DisplayFrameGeometry(1440, 3200, Surface.ROTATION_0)

        assertEquals(1440, geometry.width)
        assertEquals(3200, geometry.height)
    }

    /**
     * 倒转半圈时逻辑宽高仍与缓冲一致。
     *
     * @author Joker.X
     */
    @Test
    fun rotationHalfTurnKeepsBufferSize() {
        val geometry = DisplayFrameGeometry(1440, 3200, Surface.ROTATION_180)

        assertEquals(1440, geometry.width)
        assertEquals(3200, geometry.height)
    }

    /**
     * 四分之一圈时逻辑宽高互换。
     *
     * @author Joker.X
     */
    @Test
    fun quarterTurnSwapsSize() {
        val clockwise = DisplayFrameGeometry(1440, 3200, Surface.ROTATION_90)
        val counterClockwise = DisplayFrameGeometry(1440, 3200, Surface.ROTATION_270)

        assertEquals(3200, clockwise.width)
        assertEquals(1440, clockwise.height)
        assertEquals(3200, counterClockwise.width)
        assertEquals(1440, counterClockwise.height)
    }

    /**
     * 竖屏时按短边生成预览，宽高比与原画面一致。
     *
     * @author Joker.X
     */
    @Test
    fun previewSizeScalesPortraitFrame() {
        val geometry = DisplayFrameGeometry(1440, 3200, Surface.ROTATION_0)

        assertEquals(320 to 711, geometry.previewSize(320))
    }

    /**
     * 横屏时预览宽度取长边，保证画面不塌成一条。
     *
     * @author Joker.X
     */
    @Test
    fun previewSizeScalesLandscapeFrame() {
        val geometry = DisplayFrameGeometry(3200, 1440, Surface.ROTATION_0)

        assertEquals(320 to 144, geometry.previewSize(320))
    }

    /**
     * 预览宽度上限大于原宽时保持原始宽度。
     *
     * @author Joker.X
     */
    @Test
    fun previewSizeNeverUpscales() {
        val geometry = DisplayFrameGeometry(100, 200, Surface.ROTATION_0)

        assertEquals(100 to 200, geometry.previewSize(320))
    }

    /**
     * 缓冲尺寸非法时预览仍给出可用尺寸。
     *
     * @author Joker.X
     */
    @Test
    fun previewSizeFallsBackToMinimum() {
        val geometry = DisplayFrameGeometry(0, 100, Surface.ROTATION_0)

        assertEquals(1 to 1, geometry.previewSize(320))
    }
}
