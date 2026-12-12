package com.joker.defthand.feature.ai.impl.runtime.convert

import kotlin.test.assertEquals
import org.junit.Test
import com.joker.defthand.feature.ai.api.model.AiStepEvent

/**
 * AI 操作转录制宏测试。
 *
 * `drop`/`delays` 的序号以 AI 步骤为基准：转换器会跳过 launch_app/ask_explorer 等步骤，
 * 若在转换后再按下标套用会错位（把要保留的步骤删掉）。这里锁定按 AI 步骤序号应用的语义。
 *
 * @author Joker.X
 */
class AiStepToMacroConverterTest {

    /**
     * 构造一次元素点击步骤。
     *
     * @param index 元素编号，同时作为步骤序号
     * @param settleMs 执行后界面稳定时间
     * @return 步骤事件
     */
    private fun tap(index: Int, settleMs: Long) = AiStepEvent(
        step = index,
        planIndex = 0,
        foregroundPackage = "com.example",
        elementCount = 1,
        modelOutput = """{"action":"tap_element","index":$index}""",
        actionDescription = "点击 $index",
        result = "已执行",
        success = true,
        source = "NODE",
        startX = 0.5f,
        startY = 0.5f,
        selector = "[vid=\"v$index\"]",
        settleMs = settleMs,
    )

    /** drop 应按 AI 步骤序号剔除步骤。 */
    @Test
    fun `drop 按 AI 步骤序号剔除步骤`() {
        val steps = listOf(tap(1, 300), tap(2, 300), tap(3, 300))
        val macro = AiStepToMacroConverter.convert("t", steps, drop = setOf(1, 3)).macro
        assertEquals(1, macro?.steps?.size)
    }

    /** delays 应按 AI 步骤序号覆盖等待时长。 */
    @Test
    fun `delays 按 AI 步骤序号覆盖等待`() {
        val steps = listOf(tap(1, 300), tap(2, 300))
        val macro = AiStepToMacroConverter.convert("t", steps, delays = mapOf(2 to 900L)).macro
        assertEquals(900L, macro?.steps?.get(1)?.delayMs)
    }

    /** 转换器跳过的步骤不应导致 drop 序号错位。 */
    @Test
    fun `被跳过的步骤不影响 drop 序号`() {
        val launch = AiStepEvent(
            step = 1,
            planIndex = 0,
            foregroundPackage = "com.example",
            elementCount = 0,
            modelOutput = """{"action":"launch_app","target":"com.example"}""",
            actionDescription = "启动 com.example",
            result = "已执行",
            success = true,
        )
        val steps = listOf(launch, tap(2, 300), tap(3, 300))
        val macro = AiStepToMacroConverter.convert("t", steps, drop = setOf(2)).macro
        assertEquals(1, macro?.steps?.size)
    }
}
