package com.joker.defthand.feature.ai.impl.runtime.convert

import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.junit.Test

/**
 * AI 辅助转换结果解析测试。
 *
 * 模型输出为 JSON，`drop` 是数组；曾因对数组调用 `jsonPrimitive` 抛异常，
 * 解析异常被外层吞掉后整份建议作废、静默回退全量，导致提示词筛选失效。
 * 这里锁定 `drop` 数组、`delays` 与容错解析，避免回退问题重现。
 *
 * @author Joker.X
 */
class AiConvertRefinerTest {

    /** drop 数组应被完整解析。 */
    @Test
    fun `drop 数组应被完整解析`() {
        val refined = AiConvertRefiner.parse("""{"delays":{},"drop":[5,6]}""", 6)
        assertEquals(setOf(5, 6), refined?.drop)
    }

    /** delays 与 drop 应同时解析。 */
    @Test
    fun `delays 与 drop 应同时解析`() {
        val refined = AiConvertRefiner.parse("""{"delays":{"1":300,"2":900},"drop":[6]}""", 6)
        assertEquals(mapOf(1 to 300L, 2 to 900L), refined?.delays)
        assertEquals(setOf(6), refined?.drop)
    }

    /** 越界与非整数项应被忽略，非法项不影响其余解析。 */
    @Test
    fun `越界与非整数项应被忽略`() {
        val refined = AiConvertRefiner.parse("""{"drop":[0,7,"x",2]}""", 6)
        assertEquals(setOf(2), refined?.drop)
    }

    /** drop 为非数组时应容错为无筛选，而非整份建议作废。 */
    @Test
    fun `drop 非数组时应容错为空`() {
        val refined = AiConvertRefiner.parse("""{"drop":"5"}""", 6)
        assertNotNull(refined)
        assertEquals(emptySet<Int>(), refined.drop)
    }

    /** 输出前后带附加文字仍应能解析出 JSON。 */
    @Test
    fun `附加文字包裹的 JSON 应能解析`() {
        val refined = AiConvertRefiner.parse("""说明：{"drop":[3]} 完毕""", 6)
        assertEquals(setOf(3), refined?.drop)
    }
}
