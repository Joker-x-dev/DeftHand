package com.joker.defthand.feature.ai.impl.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 工具轨迹中文化测试。
 *
 * 覆盖全部工具的英文名不会漏译、未知工具回落、浏览器成功与超时摘要、参数字段中文键名，
 * 以及时间与位置结果的本地化。
 *
 * @author Joker.X
 */
class AiToolTraceFormatterTest {

    @Test
    fun everyKnownToolHasChineseAction() {
        assertTrue(AiTraceLabels.ACTION_LABELS.size >= 70)
        AiTraceLabels.ACTION_LABELS.forEach { (toolName, label) ->
            assertTrue(toolName, containsChinese(label))
            assertFalse(toolName, label == toolName)
        }
    }

    @Test
    fun unknownToolFallsBackToGenericAction() {
        assertEquals("执行操作", AiToolTraceFormatter.actionLabel("made_up_tool"))
        assertFalse(containsChinese("made_up_tool"))
    }

    @Test
    fun browserNavigateUsesChineseAction() {
        val arguments = """{"action":"navigate","url":"https://cn.bing.com/search?q=news"}"""
        assertEquals("打开网页", AiToolTraceFormatter.actionLabel("browser_use", arguments))
        assertEquals("cn.bing.com", AiToolTraceFormatter.argumentSummary("browser_use", arguments))
    }

    @Test
    fun browserNavigateSuccessSummaryShowsHostAndTitle() {
        val summary = AiToolTraceFormatter.resultSummary(
            toolName = "browser_use",
            argumentsJson = """{"action":"navigate","url":"https://cn.bing.com/"}""",
            resultJson = """{"ok":true,"status":"ok","host":"cn.bing.com","title":"2026年11月19日 科技新闻 - 搜索"}""",
            success = true,
        )

        assertEquals("cn.bing.com ·《2026年11月19日 科技新闻 - 搜索》", summary)
    }

    @Test
    fun browserNavigationTimeoutSummaryIsChinese() {
        val result = """{"ok":false,"status":"timeout","code":"BROWSER_NAVIGATION_TIMEOUT","message":"页面加载超时"}"""

        assertEquals(
            "页面加载超时（25 秒）",
            AiToolTraceFormatter.failureSummary(resultJson = result, elapsedMs = 25_000L),
        )
    }

    @Test
    fun unknownFailureCodeNeverLeaks() {
        val result = """{"ok":false,"code":"SOME_INTERNAL_CODE","message":"unexpected failure"}"""
        val summary = AiToolTraceFormatter.failureSummary(resultJson = result, elapsedMs = 1_200L)

        assertTrue(summary != null)
        assertFalse(summary!!.contains("SOME_INTERNAL_CODE"))
        assertTrue(summary.endsWith("（1.2 秒）"))
    }

    @Test
    fun parameterFieldsUseChineseKeys() {
        val fields = AiToolTraceFields.parameterFields(
            toolName = "browser_use",
            argumentsJson = """{"action":"navigate","url":"https://news.google.com/"}""",
        )

        assertEquals(listOf("动作", "地址"), fields.map { field -> field.key })
        assertEquals(listOf("打开网页", "news.google.com"), fields.map { field -> field.value })
    }

    @Test
    fun contextResultFieldsAreChinese() {
        val result = """
            {"ok":true,"datetime":"2026-11-19T15:48:30+08:00","timezone":"Asia/Shanghai",
             "weekday":"星期四","epoch_millis":1763538510000,"location":{"status":"permission_denied"}}
        """.trimIndent()

        val fields = AiToolTraceFields.resultFields(
            toolName = "get_current_context",
            resultJson = result,
            success = true,
            elapsedMs = 800L,
        )
        val values = fields.associate { field -> field.key to field.value }

        assertEquals("2026年11月19日 15:48", values["时间"])
        assertEquals("中国标准时间", values["时区"])
        assertEquals("星期四", values["星期"])
        assertEquals("未授权", values["位置"])
        assertEquals("0.8 秒", values["耗时"])
        assertFalse(fields.any { field -> field.key == "datetime" })
        assertFalse(fields.any { field -> field.key == "epoch_millis" })
        assertTrue(fields.all { field -> containsChinese(field.key) })
    }

    @Test
    fun browserFailureKeepsAddressAndChineseReason() {
        val fields = AiToolTraceFields.resultFields(
            toolName = "browser_use",
            resultJson = """{"ok":false,"code":"BROWSER_NAVIGATION_TIMEOUT","message":"页面加载超时","host":"news.google.com"}""",
            success = false,
            elapsedMs = 25_000L,
        )
        val values = fields.associate { field -> field.key to field.value }

        assertEquals("news.google.com", values["地址"])
        assertEquals("页面加载超时", values["结果"])
        assertEquals("25.0 秒", values["耗时"])
        assertFalse(values.containsKey("code"))
    }

    @Test
    fun observeScreenSummaryUsesAppLabel() {
        val summary = AiToolTraceFormatter.resultSummary(
            toolName = "observe_screen",
            argumentsJson = """{"include_screenshot":true}""",
            resultJson = """{"ok":true,"package_name":"com.miui.calculator"}""",
            success = true,
            appLabel = { packageName -> if (packageName == "com.miui.calculator") "计算器" else null },
        )

        assertEquals("当前应用：计算器", summary)
        assertEquals(
            "含截图 · 含界面树",
            AiToolTraceFormatter.argumentSummary(
                toolName = "observe_screen",
                argumentsJson = """{"include_screenshot":true,"include_ui_tree":true}""",
            ),
        )
    }

    @Test
    fun browserRowTitleIncludesHost() {
        assertEquals(
            "打开网页 · www.bing.com",
            AiToolTraceFormatter.rowTitle(
                toolName = "browser_use",
                argumentsJson = """{"action":"navigate","url":"https://www.bing.com/"}""",
            ),
        )
    }

    @Test
    fun browserNavigateSubtitleStartsWithOpened() {
        val summary = AiToolTraceFormatter.resultSummary(
            toolName = "browser_use",
            argumentsJson = """{"action":"navigate","url":"https://cn.bing.com/"}""",
            resultJson = """{"ok":true,"action":"navigate","host":"cn.bing.com","title":"科技新闻"}""",
            success = true,
        )

        assertEquals("已打开 · cn.bing.com ·《科技新闻》", summary)
    }

    @Test
    fun contextSubtitleIncludesLocation() {
        val summary = AiToolTraceFormatter.resultSummary(
            toolName = "get_current_context",
            argumentsJson = null,
            resultJson = """{"ok":true,"datetime":"2026-11-19T15:48:30+08:00","location":{"status":"permission_denied"}}""",
            success = true,
        )

        assertEquals("2026年11月19日 15:48 · 位置未授权", summary)
    }

    @Test
    fun durationsUseUserFacingUnits() {
        assertEquals("4.4 秒", AiToolTraceFormatter.formatDuration(4_400L))
        assertEquals("25 秒", AiToolTraceFormatter.formatDuration(25_000L))
        assertEquals("800 毫秒", AiToolTraceFormatter.formatDuration(800L))
        assertNull(AiToolTraceFormatter.formatDuration(0L))
    }

    /**
     * 判断文本是否含中文。
     *
     * @param text 文本
     * @return 含中文为 true
     * @author Joker.X
     */
    private fun containsChinese(text: String): Boolean =
        text.any { char -> char.code in 0x4E00..0x9FFF }
}
