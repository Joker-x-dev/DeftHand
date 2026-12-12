package com.joker.defthand.feature.ai.api.model

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 灵动岛配置测试。
 *
 * 锁定数值项的范围收敛与收起态文本宽度计算：用户可在设置页把滑块拖到极端值，
 * 越界值必须被收敛到边界，文本最大宽度必须扣掉让位与预留并按最小可读宽度兜底。
 *
 * @author Joker.X
 */
class AiIslandConfigTest {

    /** 默认配置的每一项都应落在各自的可调范围内。 */
    @Test
    fun `默认配置各数值项均在范围内`() {
        val config = AiIslandConfig()
        assertTrue(config.offsetXDp in AiIslandConfig.OFFSET_X_RANGE)
        assertTrue(config.offsetYDp in AiIslandConfig.OFFSET_Y_RANGE)
        assertTrue(config.widthDp in AiIslandConfig.WIDTH_RANGE)
        assertTrue(config.cameraGapDp in AiIslandConfig.CAMERA_GAP_RANGE)
        assertTrue(config.heightDp in AiIslandConfig.HEIGHT_RANGE)
        assertTrue(config.cornerDp in AiIslandConfig.CORNER_RANGE)
    }

    /** 越界数值应被收敛到最近的边界值。 */
    @Test
    fun `越界数值收敛到边界`() {
        val config = AiIslandConfig(
            offsetXDp = 9999,
            offsetYDp = -9999,
            widthDp = 10,
            cameraGapDp = 999,
            heightDp = 1,
            cornerDp = 99,
        ).normalized()

        assertEquals(AiIslandConfig.OFFSET_X_RANGE.last, config.offsetXDp)
        assertEquals(AiIslandConfig.OFFSET_Y_RANGE.first, config.offsetYDp)
        assertEquals(AiIslandConfig.WIDTH_RANGE.first, config.widthDp)
        assertEquals(AiIslandConfig.CAMERA_GAP_RANGE.last, config.cameraGapDp)
        assertEquals(AiIslandConfig.HEIGHT_RANGE.first, config.heightDp)
        assertEquals(AiIslandConfig.CORNER_RANGE.last, config.cornerDp)
    }

    /** 范围内的数值不应被改动。 */
    @Test
    fun `范围内数值保持不变`() {
        val config = AiIslandConfig(widthDp = 200, cameraGapDp = 30, heightDp = 40).normalized()
        assertEquals(200, config.widthDp)
        assertEquals(30, config.cameraGapDp)
        assertEquals(40, config.heightDp)
    }

    /** 文本最大宽度应扣掉让位块与预留宽度。 */
    @Test
    fun `文本最大宽度扣掉让位与预留`() {
        // 190 - 26 - 72 = 92
        assertEquals(92, AiIslandConfig(widthDp = 190, cameraGapDp = 26).textMaxWidthDp())
    }

    /** 宽度不足以容纳预留时，文本宽度应兜底到最小可读值。 */
    @Test
    fun `宽度不足时文本宽度兜底`() {
        // 120 - 120 - 72 < 0 → 兜底 40
        assertEquals(40, AiIslandConfig(widthDp = 120, cameraGapDp = 120).textMaxWidthDp())
    }
}
