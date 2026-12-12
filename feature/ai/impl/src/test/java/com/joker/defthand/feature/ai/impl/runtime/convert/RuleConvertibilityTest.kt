package com.joker.defthand.feature.ai.impl.runtime.convert

import com.joker.defthand.feature.ai.impl.runtime.action.AiAction
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.api.model.AiStepEvent
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 规则可转换性判定测试。
 *
 * 规则只按选择器匹配，文本输入、坐标点击与滑动都没有可匹配节点。
 * 用户说「不要输入那一段」时能否转换，取决于这些判定是否准确指出第几步。
 *
 * @author Joker.X
 */
class RuleConvertibilityTest {

    /** 纯元素点击可转换。 */
    @Test
    fun `纯元素点击可转换为规则`() {
        val steps = listOf(tapStep(selector = "[text='签到']"), tapStep(selector = "[text='确定']"))
        assertTrue(AiStepToRuleConverter.unsupportedReasons(steps).isEmpty())
        assertTrue(AiStepToRuleConverter.canConvert(steps))
    }

    /** 文本输入应指出具体步骤。 */
    @Test
    fun `文本输入应指出第几步`() {
        val steps = listOf(
            tapStep(selector = "[text='搜索']"),
            step(modelOutput = """{"action":"input_text","text":"原神"}"""),
        )
        val reasons = AiStepToRuleConverter.unsupportedReasons(steps)
        assertEquals(1, reasons.size)
        assertTrue(reasons.first().contains("第 2 步"))
        assertTrue(reasons.first().contains("文本输入"))
    }

    /** 坐标点击应指出是视觉定位。 */
    @Test
    fun `坐标点击应指出视觉定位`() {
        val steps = listOf(step(modelOutput = """{"action":"tap_point","x":0.5,"y":0.5}"""))
        val reason = AiStepToRuleConverter.unsupportedReasons(steps).first()
        assertTrue(reason.contains("第 1 步"))
        assertTrue(reason.contains("坐标"))
    }

    /** 滑动不可转换。 */
    @Test
    fun `滑动不可转换`() {
        val steps = listOf(
            step(modelOutput = """{"action":"swipe","x1":0,"y1":0.5,"x2":0.5,"y2":0.5}"""),
        )
        assertTrue(AiStepToRuleConverter.unsupportedReasons(steps).first().contains("滑动"))
    }

    /** 元素点击缺少选择器时不可转换。 */
    @Test
    fun `缺少选择器的点击不可转换`() {
        val steps = listOf(tapStep(selector = null))
        assertEquals(1, AiStepToRuleConverter.unsupportedReasons(steps).size)
    }

    /** 只有返回且无点击时没有可转换内容。 */
    @Test
    fun `只有返回时没有可转换内容`() {
        val steps = listOf(step(modelOutput = """{"action":"back"}"""))
        assertTrue(AiStepToRuleConverter.unsupportedReasons(steps).isEmpty())
        assertTrue(AiStepToRuleConverter.canConvert(steps))
    }

    /**
     * 构造一次元素点击步骤。
     *
     * @param selector 选择器
     * @return 步骤事件
     * @author Joker.X
     */
    private fun tapStep(selector: String?): AiStepEvent = step(
        modelOutput = """{"action":"tap_element","index":3}""",
        selector = selector,
    )

    /**
     * 构造步骤事件。
     *
     * @param modelOutput 模型输出
     * @param selector 选择器
     * @return 步骤事件
     * @author Joker.X
     */
    private fun step(modelOutput: String, selector: String? = null): AiStepEvent = AiStepEvent(
        step = 1,
        planIndex = 1,
        foregroundPackage = "com.example.app",
        elementCount = 3,
        modelOutput = modelOutput,
        actionDescription = "点击",
        result = "已执行",
        success = true,
        source = AiAction.TapElement(3)::class.java.simpleName,
        selector = selector,
    )
}
