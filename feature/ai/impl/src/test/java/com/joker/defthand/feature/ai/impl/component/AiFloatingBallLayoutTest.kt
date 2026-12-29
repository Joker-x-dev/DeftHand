package com.joker.defthand.feature.ai.impl.component

import com.joker.defthand.feature.ai.api.model.AiFloatingBallPosition
import com.joker.defthand.feature.ai.api.model.AiFloatingBallSide
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 悬浮球停靠布局测试。
 *
 * 覆盖左右边缘停靠、竖直比例与大屏小屏边界、拖拽反算与非法比例收敛。
 *
 * @author Joker.X
 */
class AiFloatingBallLayoutTest {

    /** 系统栏安全区扩大上下停靠边界。 */
    @Test
    fun `系统栏安全区约束球体位置`() {
        val top = AiFloatingBallLayout.bounds(
            position = AiFloatingBallPosition(AiFloatingBallSide.LEFT, 0f),
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            sizePx = 192,
            density = 3f,
            topInsetPx = 220,
            bottomInsetPx = 260,
        )
        assertEquals(220, top.top)
        val bottom = AiFloatingBallLayout.bounds(
            position = AiFloatingBallPosition(AiFloatingBallSide.LEFT, 1f),
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            sizePx = 192,
            density = 3f,
            topInsetPx = 220,
            bottomInsetPx = 260,
        )
        assertEquals(2400 - 192 - 260, bottom.top)
        val (_, clampedTop) = AiFloatingBallLayout.clamp(
            left = 0,
            top = 0,
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            sizePx = 192,
            density = 3f,
            topInsetPx = 220,
            bottomInsetPx = 260,
        )
        assertEquals(220, clampedTop)
    }

    /** 右侧停靠按边距与竖直比例计算矩形。 */
    @Test
    fun `右侧停靠按边距与比例计算`() {
        val bounds = AiFloatingBallLayout.bounds(
            position = AiFloatingBallPosition(AiFloatingBallSide.RIGHT, 0.5f),
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            sizePx = 192,
            density = 3f,
        )
        // 12dp 水平边距 = 36px；48dp 顶部 = 144px；72dp 底部 = 216px。
        assertEquals(1080 - 192 - 36, bounds.left)
        assertEquals(192, bounds.size)
        val minTop = 144
        val maxTop = 2400 - 192 - 216
        assertEquals(minTop + ((maxTop - minTop) * 0.5f).toInt(), bounds.top)
    }

    /** 左侧停靠位于左边距，比例 0 落顶部、1 落底部。 */
    @Test
    fun `左侧停靠与上下边界`() {
        val top = AiFloatingBallLayout.bounds(
            position = AiFloatingBallPosition(AiFloatingBallSide.LEFT, 0f),
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            sizePx = 192,
            density = 3f,
        )
        assertEquals(36, top.left)
        assertEquals(144, top.top)
        val bottom = AiFloatingBallLayout.bounds(
            position = AiFloatingBallPosition(AiFloatingBallSide.LEFT, 1f),
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            sizePx = 192,
            density = 3f,
        )
        assertEquals(2400 - 192 - 216, bottom.top)
    }

    /** 从拖拽后的矩形反算停靠位置。 */
    @Test
    fun `拖拽矩形反算边缘与比例`() {
        val bounds = AiFloatingBallBounds(left = 30, top = 500, size = 192)
        val position = AiFloatingBallLayout.position(
            bounds = bounds,
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            sizePx = 192,
            density = 3f,
        )
        assertEquals(AiFloatingBallSide.LEFT, position.side)
        val minTop = 144f
        val maxTop = (2400 - 192 - 216).toFloat()
        assertEquals((500 - minTop) / (maxTop - minTop), position.verticalFraction, 0.0001f)
    }

    /** 拖拽约束不越出屏幕与上下安全边距。 */
    @Test
    fun `拖拽约束限制在屏幕内`() {
        val (left, top) = AiFloatingBallLayout.clamp(
            left = -100,
            top = 9999,
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            sizePx = 192,
            density = 3f,
        )
        assertEquals(36, left)
        assertEquals(2400 - 192 - 216, top)
        val (right, topTooSmall) = AiFloatingBallLayout.clamp(
            left = 2000,
            top = 0,
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            sizePx = 192,
            density = 3f,
        )
        assertEquals(1080 - 192 - 36, right)
        assertEquals(144, topTooSmall)
    }

    /** 非有限值与越界比例被收敛到合法范围。 */
    @Test
    fun `非法位置归一化回退默认`() {
        val normalized = AiFloatingBallPosition(AiFloatingBallSide.RIGHT, 3f).normalized()
        assertEquals(1f, normalized.verticalFraction)
        val nan = AiFloatingBallPosition(AiFloatingBallSide.LEFT, Float.NaN).normalized()
        assertEquals(AiFloatingBallPosition.DEFAULT_VERTICAL_FRACTION, nan.verticalFraction)
    }

    /** 旋转屏幕后归一化位置仍落在可用区域。 */
    @Test
    fun `旋转后按比例还原位置`() {
        val position = AiFloatingBallPosition(AiFloatingBallSide.RIGHT, 0.42f)
        val landscape = AiFloatingBallLayout.bounds(
            position = position,
            screenWidthPx = 2400,
            screenHeightPx = 1080,
            sizePx = 192,
            density = 3f,
        )
        assertTrue(landscape.left < 2400)
        assertTrue(landscape.top >= 144)
        assertNotNull(AiFloatingBallLayout.position(
            bounds = landscape,
            screenWidthPx = 2400,
            screenHeightPx = 1080,
            sizePx = 192,
            density = 3f,
        ))
    }
}
