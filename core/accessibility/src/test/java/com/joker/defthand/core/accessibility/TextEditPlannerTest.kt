package com.joker.defthand.core.accessibility

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 文本编辑规划测试。
 *
 * 覆盖 UTF-16 选区边界、空文本的 -1 光标语义与越界选区的处理。
 *
 * @author Joker.X
 */
class TextEditPlannerTest {

    /** 合法选区与可读文本满足重建条件。 */
    @Test
    fun `合法选区满足重建条件`() {
        assertTrue(
            TextEditPlanner.canSafelyReconstruct(
                password = false,
                textAvailable = true,
                textLength = 3,
                selectionStart = 1,
                selectionEnd = 2,
            ),
        )
    }

    /** 密码框、不可读文本与非法长度都不满足重建条件。 */
    @Test
    fun `密码框与不可读文本不满足重建条件`() {
        assertFalse(TextEditPlanner.canSafelyReconstruct(password = true, textAvailable = true, textLength = 3, selectionStart = 0, selectionEnd = 0))
        assertFalse(TextEditPlanner.canSafelyReconstruct(password = false, textAvailable = false, textLength = 3, selectionStart = 0, selectionEnd = 0))
        assertFalse(TextEditPlanner.canSafelyReconstruct(password = false, textAvailable = true, textLength = -1, selectionStart = 0, selectionEnd = 0))
    }

    /** 空文本允许 -1 选区。 */
    @Test
    fun `空文本允许负数选区`() {
        assertTrue(TextEditPlanner.canSafelyReconstruct(password = false, textAvailable = true, textLength = 0, selectionStart = -1, selectionEnd = -1))
        assertFalse(TextEditPlanner.canSafelyReconstruct(password = false, textAvailable = true, textLength = 2, selectionStart = -1, selectionEnd = -1))
    }

    /** 在选区处插入文本并返回新光标位置。 */
    @Test
    fun `在选区处插入文本`() {
        val plan = TextEditPlanner.insertAtSelection(
            currentText = "abcdef",
            insertedText = "XY",
            selectionStart = 2,
            selectionEnd = 4,
        )
        assertEquals("abXYef", plan?.text)
        assertEquals(4, plan?.cursor)
    }

    /** 反向选区按较小偏移插入。 */
    @Test
    fun `反向选区按较小偏移插入`() {
        val plan = TextEditPlanner.insertAtSelection(
            currentText = "abcdef",
            insertedText = "XY",
            selectionStart = 4,
            selectionEnd = 2,
        )
        assertEquals("abXYef", plan?.text)
        assertEquals(4, plan?.cursor)
    }

    /** 文本非空且选区越界时无法确定插入点。 */
    @Test
    fun `文本非空且选区越界时无法规划`() {
        assertNull(TextEditPlanner.insertAtSelection("abc", "X", 5, 5))
        assertNull(TextEditPlanner.insertAtSelection("abc", "X", -1, -1))
    }

    /** 空文本的非法选区按插入点 0 处理。 */
    @Test
    fun `空文本的非法选区按插入点零处理`() {
        val plan = TextEditPlanner.insertAtSelection("", "XY", -1, -1)
        assertEquals("XY", plan?.text)
        assertEquals(2, plan?.cursor)
    }
}
