package com.joker.defthand.feature.rule.impl.editor.domain

import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftNaming
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * 默认名称生成测试。
 *
 * 关键不变量：取最小未占用序号、跳过已被占用的名称、空集合从 1 开始。
 *
 * @author Joker.X
 */
class RuleDraftNamingTest {

    private fun format(index: Int) = "订阅 $index"

    @Test
    fun startsFromOneWhenNothingExists() {
        assertEquals("订阅 1", RuleDraftNaming.nextName(::format, emptyList()))
    }

    @Test
    fun takesSmallestFreeIndexInsteadOfMaxPlusOne() {
        // 删掉 2 之后应重新拿到 2，而不是 4
        assertEquals("订阅 2", RuleDraftNaming.nextName(::format, listOf("订阅 1", "订阅 3")))
    }

    @Test
    fun skipsUsedNamesAndBlankEntries() {
        val names = listOf("订阅 1", null, "  ", "", "订阅 2", "别的名字")
        assertEquals("订阅 3", RuleDraftNaming.nextName(::format, names))
    }

    @Test
    fun trimsExistingNamesBeforeComparing() {
        assertEquals("订阅 2", RuleDraftNaming.nextName(::format, listOf("  订阅 1  ")))
    }
}
