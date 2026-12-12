package com.joker.defthand.feature.ai.impl.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 步骤结构化摘要测试。
 *
 * 覆盖参数与结果分区、中文键名、机器字段过滤、错误提取、数组折叠、长值截断、字段上限、
 * 非 JSON 兜底与原始数据美化。
 *
 * @author Joker.X
 */
class ProcessStepSummaryFormatterTest {

    @Test
    fun argumentsAndResultUseChineseLabels() {
        val summary = ProcessStepSummaryFormatter.format(
            arguments = """{"query":"计算器","index":2}""",
            result = """{"ok":true,"count":1,"package":"com.miui.calculator"}""",
            success = true,
        )

        assertEquals(listOf("关键词", "元素序号"), summary.arguments.map { field -> field.key })
        assertEquals(listOf("计算器", "2"), summary.arguments.map { field -> field.value })
        // 未登记中文键名的字段不进入结构化展示，只保留在原始数据里。
        assertEquals(listOf("数量"), summary.result.map { field -> field.key })
        assertNull(summary.error)
    }

    @Test
    fun failureResultExtractsErrorAndSkipsErrorFields() {
        val summary = ProcessStepSummaryFormatter.format(
            arguments = """{"x":1}""",
            result = """{"ok":false,"code":"TOOL_ERROR","message":"没有找到目标","detail":"a"}""",
            success = false,
        )

        assertNotNull(summary.error)
        val error = summary.error!!
        assertEquals("TOOL_ERROR", error.code)
        assertEquals("没有找到目标", error.message)
        assertEquals(listOf("横坐标"), summary.arguments.map { field -> field.key })
        assertTrue(summary.result.isEmpty())
    }

    @Test
    fun arraysAndObjectsAreCollapsed() {
        val summary = ProcessStepSummaryFormatter.format(
            arguments = """{"results":[1,2,3],"items":[],"apps":{"a":1},"matches":[{"a":1}]}""",
            result = null,
            success = true,
        )

        val values = summary.arguments.associate { field -> field.key to field.value }
        assertEquals("1、2、3", values["结果"])
        assertEquals("空", values["条目"])
        assertEquals("1 字段", values["应用"])
        assertEquals("1 项", values["匹配"])
    }

    @Test
    fun longValuesAreTruncated() {
        val summary = ProcessStepSummaryFormatter.format(
            arguments = """{"text":"""" + "长".repeat(200) + """"}""",
            result = null,
            success = true,
        )

        val value = summary.arguments.single().value
        assertEquals(121, value.length)
        assertTrue(value.endsWith("…"))
    }

    @Test
    fun fieldsAreCapped() {
        val summary = ProcessStepSummaryFormatter.format(
            arguments = """{"query":"a","text":"b","x":1,"y":2,"index":3,"path":"p","name":"n","url":"https://a.com/x"}""",
            result = null,
            success = true,
        )

        assertEquals(6, summary.arguments.size)
        assertEquals(
            listOf("关键词", "文本", "横坐标", "纵坐标", "元素序号", "路径"),
            summary.arguments.map { field -> field.key },
        )
    }

    @Test
    fun malformedJsonFallsBackToText() {
        val summary = ProcessStepSummaryFormatter.format(
            arguments = "not json",
            result = "plain result",
            success = null,
        )

        assertTrue(summary.arguments.isEmpty())
        assertEquals("not json", summary.argumentText)
        assertTrue(summary.result.isEmpty())
        assertEquals("plain result", summary.resultText)
    }

    @Test
    fun machineFieldsAreSkipped() {
        val summary = ProcessStepSummaryFormatter.format(
            arguments = null,
            result = """{"ok":true,"observation_id":"abc","observation_ttl_ms":30000,"observation_note":"节点动作必须""",
            success = true,
        )

        assertNull(summary.resultText)
        assertTrue(summary.result.isEmpty())
    }

    @Test
    fun truncatedErrorJsonExtractsCodeAndMessage() {
        val summary = ProcessStepSummaryFormatter.format(
            arguments = null,
            result = """{"ok":false,"code":"WAIT_TIMEOUT","message":"等待包名前台超时""",
            success = false,
        )

        assertNotNull(summary.error)
        assertEquals("WAIT_TIMEOUT", summary.error!!.code)
        assertEquals("等待包名前台超时", summary.error!!.message)
    }
}
