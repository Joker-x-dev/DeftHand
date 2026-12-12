package com.joker.defthand.feature.ai.impl.runtime.prompt

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 提示词资源与模板渲染测试。
 *
 * 覆盖占位符替换、数据值不被二次展开、资源文件完整性以及提示词版本摘要的稳定性。
 *
 * @author Joker.X
 */
class PromptsTest {

    /** 提示词资源目录，按单元测试工作目录向上查找定位。 */
    private val promptDir: File = run {
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        while (dir != null && !File(dir, relativeResourceDir).isDirectory) dir = dir.parentFile
        File(requireNotNull(dir) { "未找到提示词资源目录：$relativeResourceDir" }, relativeResourceDir)
    }

    /** 系统提示词模板原文。 */
    private val systemTemplate = readResource("system.md")

    /** 规划提示词模板原文。 */
    private val planningTemplate = readResource("planning.md")

    /** 观察提示词模板原文。 */
    private val observationTemplate = readResource("observation.md")

    @Test
    fun fillReplacesAllPlaceholders() {
        val rendered = Prompts.fill("任务：{{task}}，第 {{plan_index}} 步", mapOf("task" to "打开抖音", "plan_index" to 2))
        assertEquals("任务：打开抖音，第 2 步", rendered)
    }

    @Test
    fun fillThrowsWhenPlaceholderMissing() {
        val error = assertFailsWith<IllegalArgumentException> {
            Prompts.fill("任务：{{task}}，前台：{{packageName}}", mapOf("task" to "打开抖音"))
        }
        assertTrue(error.message!!.contains("packageName"))
    }

    @Test
    fun fillDoesNotExpandBracesInsideValue() {
        val rendered = Prompts.fill("原文：{{text}}", mapOf("text" to "元素里出现了 {{task}} 字样"))
        assertEquals("原文：元素里出现了 {{task}} 字样", rendered)
    }

    @Test
    fun renderKeepsOrDropsOptionalSections() {
        val vars = mapOf(
            "plan" to "1. 打开抖音",
            "planIndex" to 1,
            "lastResult" to "",
            "task" to "打开抖音",
            "packageName" to "com.ss.android.ugc.aweme",
            "elementTable" to "1. 搜索框 [输入框]",
            "ineffective" to null,
        )
        val rendered = Prompts.render(observationTemplate, vars)
        assertTrue(rendered.contains("执行计划（当前第 1 步）"))
        assertTrue(rendered.contains("1. 打开抖音"))
        assertFalse(rendered.contains("上一步结果"))
        assertFalse(rendered.contains("已确认无效的操作"))
        assertTrue(rendered.contains("当前界面元素："))
        assertFalse(rendered.contains("{{"))
    }

    @Test
    fun resourceFilesArePresentAndContainExpectedKeywords() {
        assertTrue(systemTemplate.contains("职责范围（最高优先级）"), "系统提示缺少职责范围")
        assertTrue(systemTemplate.contains("只做「应用内」的界面操作"))
        assertTrue(systemTemplate.contains("{{tools}}"), "系统提示缺少工具占位符")
        assertTrue(systemTemplate.contains("{{language}}"), "系统提示缺少语言占位符")
        assertTrue(systemTemplate.contains("示例（务必照此格式）"), "系统提示缺少示例段落")

        assertTrue(planningTemplate.contains("拆成简洁的执行步骤"))
        assertTrue(planningTemplate.contains("unsupported"))
        assertTrue(planningTemplate.contains("{{task}}"))

        assertTrue(observationTemplate.contains("当前界面元素："))
        assertTrue(observationTemplate.contains("{{elementTable}}"))
        assertTrue(observationTemplate.contains("请输出下一步动作 JSON。"))
    }

    @Test
    fun templatesHaveNoUndeclaredPlaceholders() {
        val declared = mapOf(
            "system.md" to setOf("tools", "language"),
            "planning.md" to setOf("task"),
            "observation.md" to setOf("task", "plan", "planIndex", "packageName", "elementTable", "lastResult", "ineffective"),
        )
        declared.forEach { (name, allowed) ->
            val text = readResource(name)
            val placeholders = PLACEHOLDER.findAll(text).map { it.groupValues[1] }.toSet()
            val sections = SECTION.findAll(text).map { it.groupValues[1] }.toSet()
            assertTrue(
                allowed.containsAll(placeholders + sections),
                "$name 含未声明的占位符：${(placeholders + sections) - allowed}",
            )
            assertTrue(
                placeholders.containsAll(requiredPlaceholders.getValue(name)),
                "$name 缺少必需占位符：${requiredPlaceholders.getValue(name) - placeholders}",
            )
        }
    }

    @Test
    fun templatesRenderWithoutLeftoverPlaceholders() {
        val system = Prompts.fill(
            systemTemplate,
            mapOf("tools" to "  - task_done: 任务已完成", "language" to "简体中文"),
        )
        val planning = Prompts.fill(planningTemplate, mapOf("task" to "打开抖音"))
        val observation = Prompts.render(
            observationTemplate,
            mapOf(
                "task" to "打开抖音",
                "plan" to "1. 打开抖音",
                "planIndex" to 1,
                "packageName" to "com.ss.android.ugc.aweme",
                "elementTable" to "1. 搜索框 [输入框]",
                "lastResult" to "已打开抖音",
                "ineffective" to null,
            ),
        )
        listOf(system, planning, observation).forEach { text ->
            assertFalse(text.contains("{{"), "渲染后仍残留占位符：${text.take(80)}")
        }
    }

    /**
     * 读取提示词资源原文。
     *
     * @param name 资源文件名
     * @return 资源正文
     * @author Joker.X
     */
    private fun readResource(name: String): String {
        val file = File(promptDir, name)
        assertTrue(file.isFile, "缺少提示词资源：$name")
        val text = file.readText(Charsets.UTF_8).trim()
        assertTrue(text.isNotEmpty(), "提示词资源为空：$name")
        return text
    }

    /** 提示词资源相对工程根目录的位置。 */
    private companion object {
        const val relativeResourceDir = "app/src/main/assets/prompts"

        /** 每个模板必须出现的占位符，其余允许出现的占位符按模板实际需要声明。 */
        val requiredPlaceholders = mapOf(
            "system.md" to setOf("tools", "language"),
            "planning.md" to setOf("task"),
            "observation.md" to setOf(
                "task",
                "plan",
                "planIndex",
                "packageName",
                "lastResult",
                "ineffective",
                "elementTable",
            ),
        )

        /** 与 [Prompts] 占位符规则保持一致的匹配器。 */
        val PLACEHOLDER = Regex("\\{\\{([A-Za-z0-9_]+)}}")

        /** 与 [Prompts] 可选段落规则保持一致的匹配器。 */
        val SECTION = Regex("\\{\\{#([A-Za-z0-9_]+)}}([\\s\\S]*?)\\{\\{/\\1}}")
    }
}
