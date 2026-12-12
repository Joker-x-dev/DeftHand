package com.joker.defthand.feature.ai.impl.runtime.agent.context

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 上下文 Token 估算测试。
 *
 * 覆盖空文本、中英文差异、消息结构开销与列表累加。
 *
 * @author Joker.X
 */
class AgentContextTokenEstimatorTest {

    /** 估算器。 */
    private val estimator = AgentContextTokenEstimator()

    /** 空文本估算为零。 */
    @Test
    fun `空文本估算为零`() {
        assertEquals(0, estimator.estimate(""))
    }

    /** 中文文本按单字符 Token 估算，高于等长英文。 */
    @Test
    fun `中文文本估算高于等长英文`() {
        assertTrue(estimator.estimate("中文中文") > estimator.estimate("abcd"))
    }

    /** 消息估算包含结构开销。 */
    @Test
    fun `消息估算包含结构开销`() {
        val message = contextUser("abcd")
        assertEquals(
            AgentContextTokenEstimator.MESSAGE_OVERHEAD_TOKENS + estimator.estimate("abcd"),
            estimator.estimate(message),
        )
    }

    /** 列表估算为逐条之和。 */
    @Test
    fun `列表估算为逐条之和`() {
        val messages = listOf(contextUser("你好"), contextAssistant("回答内容"))
        assertEquals(
            messages.sumOf { message -> estimator.estimate(message) },
            estimator.estimate(messages),
        )
    }
}
