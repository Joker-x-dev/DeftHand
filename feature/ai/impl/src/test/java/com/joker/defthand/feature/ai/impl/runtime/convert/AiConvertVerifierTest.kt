package com.joker.defthand.feature.ai.impl.runtime.convert

import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

/**
 * 转换结果二次校验解析测试。
 *
 * 校验结论只有 `ok` 与 `reason` 两个字段，锁定解析语义与容错，避免结论被静默丢弃。
 *
 * @author Joker.X
 */
class AiConvertVerifierTest {

    /** ok=true 与原因应被解析。 */
    @Test
    fun `ok 为真时应解析出原因`() {
        val verdict = AiConvertVerifier.parse("""{"ok":true,"reason":"已排除 op_mul 与 digit_2"}""")
        assertEquals(true, verdict?.ok)
        assertEquals("已排除 op_mul 与 digit_2", verdict?.reason)
    }

    /** ok=false 应被解析。 */
    @Test
    fun `ok 为假时应解析出原因`() {
        val verdict = AiConvertVerifier.parse("""{"ok":false,"reason":"仍包含 op_mul"}""")
        assertEquals(false, verdict?.ok)
        assertEquals("仍包含 op_mul", verdict?.reason)
    }

    /** 缺少 ok 字段时视为无效结论。 */
    @Test
    fun `缺少 ok 字段应返回空`() {
        assertNull(AiConvertVerifier.parse("""{"reason":"x"}"""))
    }

    /** 前后带附加文字仍应能解析 JSON。 */
    @Test
    fun `附加文字包裹的 JSON 应能解析`() {
        val verdict = AiConvertVerifier.parse("""结论：{"ok":true} 结束""")
        assertEquals(true, verdict?.ok)
    }
}
