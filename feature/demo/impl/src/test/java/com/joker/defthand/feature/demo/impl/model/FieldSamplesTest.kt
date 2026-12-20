package com.joker.defthand.feature.demo.impl.model

import com.joker.defthand.core.ui.component.form.formFieldTitle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 整页与弹层共用的字段类型校验。 */
class FieldSamplesTest {
    /** 必填标记随区间约束变化，重复格式化保持单个标记。 */
    @Test
    fun requiredTitlesFollowRangeRule() {
        val draft = FieldSamples()
        assertEquals("下限", formFieldTitle("下限", draft.rangeRequired))
        val filled = draft.copy(upper = "10")
        val marked = formFieldTitle("下限", filled.rangeRequired)
        assertEquals("下限\u00A0*", marked)
        assertEquals(marked, formFieldTitle(marked, true))
        assertTrue(filled.errors(FormExample.RANGE).isNotEmpty())
        assertEquals("", formFieldTitle("", true))
    }

    /** 必填输入忽略纯空白，选填项允许空值。 */
    @Test
    fun validatesRequiredText() {
        val blank = FieldSamples(text = "  ")
        assertTrue(blank.errors(FormExample.SINGLE).isNotEmpty())
        assertTrue(blank.errors(FormExample.MULTILINE).isEmpty())
    }

    /** 组合表单一次展示所有错误。 */
    @Test
    fun mixedFormReportsBothFields() {
        val draft = FieldSamples(phone = "12")
        assertEquals(listOf(0, 1), draft.errors(FormExample.MIXED).keys.toList())
    }

    /** 可选密码输入后检查长度和纯空白。 */
    @Test
    fun validatesOptionalPassword() {
        assertTrue(FieldSamples().errors(FormExample.PASSWORD).isEmpty())
        assertTrue(FieldSamples("short").errors(FormExample.PASSWORD).isNotEmpty())
        assertTrue(FieldSamples("        ").errors(FormExample.PASSWORD).isNotEmpty())
        assertTrue(FieldSamples("example1").errors(FormExample.PASSWORD).isEmpty())
    }

    /** 手机号仅在填写时校验十一位数字。 */
    @Test
    fun validatesOptionalPhone() {
        val draft = FieldSamples(text = "示例")
        assertTrue(draft.errors(FormExample.MIXED).isEmpty())
        assertEquals(setOf(1), draft.copy(phone = "1234567890x").errors(FormExample.MIXED).keys)
        assertTrue(draft.copy(phone = "12345678901").errors(FormExample.MIXED).isEmpty())
    }

    /** 组合控件只在弹层确认时校验。 */
    @Test
    fun validatesSheetSeparately() {
        assertFalse(FormExample.MIXED in FormExample.pageFields)
        assertTrue(FormExample.pageFields.all { it.kind != FieldKind.SHEET })
    }

    /** 复选切换不会影响单选或修改原始草稿。 */
    @Test
    fun updatesSelectionsIndependently() {
        val original = FieldSamples(index = 2)
        val changed = original.select(1, true).select(0, false)
        assertEquals(setOf(1), changed.checked)
        assertEquals(2, changed.index)
        assertFalse(1 in original.checked)
    }

    /** 自定义输入只在展开时必填，收起不清空编辑中的文本。 */
    @Test
    fun validatesOnlyVisibleCustomValue() {
        val expanded = FieldSamples(flag = true, text = "  ")
        assertEquals(setOf(0), expanded.errors(FormExample.DROPDOWN).keys)
        val hidden = expanded.copy(flag = false, text = "示例")
        assertTrue(hidden.errors(FormExample.DROPDOWN).isEmpty())
        assertEquals("", hidden.forSubmission(FormExample.DROPDOWN).text)
        val reopened = hidden.copy(flag = true)
        assertEquals("示例", reopened.forSubmission(FormExample.DROPDOWN).text)
        assertTrue(reopened.errors(FormExample.DROPDOWN).isEmpty())
        assertEquals("示例", hidden.forSubmission(FormExample.SINGLE).text)
    }

    /** 双列可同时留空，填一侧后另一侧也要有效，反向区间只标记上限。 */
    @Test
    fun validatesPairedInputs() {
        val range = FormExample.RANGE
        assertTrue(FieldSamples().errors(range).isEmpty())
        assertEquals(setOf(0), FieldSamples(upper = "5").errors(range).keys)
        assertEquals(setOf(1), FieldSamples(lower = "5").errors(range).keys)
        assertEquals(setOf(0, 1), FieldSamples(lower = "-1", upper = "1.5").errors(range).keys)
        assertEquals(setOf(1), FieldSamples(lower = "5", upper = "3").errors(range).keys)
        assertTrue(FieldSamples(lower = "5", upper = "5").errors(range).isEmpty())
    }

    /** 包含边界的非负区间支持首尾空白，整数溢出不能参与大小比较。 */
    @Test
    fun validatesIntegerBoundaries() {
        val range = FormExample.RANGE
        val valid = FieldSamples(lower = " 0 ", upper = Int.MAX_VALUE.toString())
        assertTrue(valid.errors(range).isEmpty())
        assertEquals(setOf(1), valid.copy(upper = "2147483648").errors(range).keys)
        assertEquals(setOf(0), valid.copy(lower = "-1").errors(range).keys)
    }

    /** 删除后错误跟随稳定标识，重新添加不覆盖其他输入。 */
    @Test
    fun preservesDynamicRowIdentity() {
        val draft = FieldSamples(rows = mapOf(1 to "A", 3 to " A ", 4 to "B"))
        assertEquals(setOf(1, 3), draft.errors(FormExample.REPEAT).keys)
        val edited = draft.copy(rows = draft.rows - 1).addRow()
        assertEquals(mapOf(3 to " A ", 4 to "B", 5 to ""), edited.rows)
        assertTrue(edited.errors(FormExample.REPEAT).isEmpty())
    }

    /** 弹层收起高级选项时只清理高级参数，选择与备注仍可回填。 */
    @Test
    fun submitsOnlyEnabledSheetOptions() {
        val draft = FieldSamples(index = 2, count = 8, number = 0.8f, note = "示例")
        assertEquals(FieldSamples(index = 2, note = "示例"), draft.forSubmission(FormExample.MIXED))
        val expanded = draft.copy(flag = true)
        assertEquals(expanded, expanded.forSubmission(FormExample.MIXED))
    }
}
