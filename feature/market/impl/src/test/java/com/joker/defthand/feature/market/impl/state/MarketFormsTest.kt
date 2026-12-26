package com.joker.defthand.feature.market.impl.state

import com.joker.defthand.core.base.form.FormController
import com.joker.defthand.feature.market.api.R
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.market.api.state.MarketShareState
import com.joker.defthand.feature.market.impl.component.MarketReportForm
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 市场发布与举报表单的校验、重置和提交内容。 */
class MarketFormsTest {
    /** 首次提交前不报错，修正后消除错误，重置恢复分享来源。 */
    @Test
    fun validatesAndResetsToSource() {
        val initial = MarketPublishFormData(name = "原始名称", summary = "3 条规则")
        val form = FormController(initial, ::validatePublish)
        form.update(initial.copy(name = "  "))
        assertTrue(form.errors.value.isEmpty())
        assertEquals(MarketPublishField.Name, form.validate())
        assertEquals(R.string.market_publish_name_required, form.errors.value[MarketPublishField.Name])
        form.update(initial.copy(name = "有效", category = "工具"))
        assertEquals(MarketPublishField.Description, form.validate())
        form.update(initial.copy(description = "  "))
        assertEquals(R.string.api_market_publish_description_required, form.errors.value[MarketPublishField.Description])
        form.update(initial.copy(description = "简介"))
        assertTrue(form.errors.value.isEmpty())
        form.reset()
        assertFalse(form.isDirty.value)
        assertEquals(initial, form.value.value)
    }

    /** 规则正文原样传递，名称与简介去除首尾空白，分类可为空。 */
    @Test
    fun preservesRuleContentAndOptionalFields() {
        val source = MarketShareState.Draft(MarketMode.RULE, "名称", " { rules: [] } ", "3 条规则")
        val request = MarketPublishFormData(name = " 名称 ", description = " 简介 ").toRequest(source)
        assertEquals("名称", request.name)
        assertEquals(source.content, request.content)
        assertEquals(source.summary, request.summary)
        assertEquals("简介", request.description)
        assertNull(request.category)
    }

    /** 录制规模由服务端统计。 */
    @Test
    fun omitsRecordingSummary() {
        val source = MarketShareState.Draft(MarketMode.RECORD, "签到", "[]", "3 步", "macro")
        val request = MarketPublishFormData(
            mode = MarketMode.RECORD,
            name = "签到",
            description = " 示例 ",
            category = "工具",
        ).toRequest(source)
        assertNull(request.summary)
        assertEquals("示例", request.description)
        assertEquals("工具", request.category)
        assertEquals("[]", request.content)
    }

    /** 举报默认选中首项，补充内容可留空。 */
    @Test
    fun normalizesReportContent() {
        val initial = MarketReportForm()
        assertEquals(0, initial.reasonIndex)
        assertNull(initial.copy(content = "  ").description())
        val edited = initial.copy(reasonIndex = 4, content = " 说明 ")
        assertEquals(4, edited.reasonIndex)
        assertEquals("说明", edited.description())
    }
}
