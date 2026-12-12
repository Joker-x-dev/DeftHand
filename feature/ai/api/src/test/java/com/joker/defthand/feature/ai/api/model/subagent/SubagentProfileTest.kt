package com.joker.defthand.feature.ai.api.model.subagent

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 子代理档案模型测试。
 *
 * 核对名称收敛与校验、工具集收敛、摘要归一、工具要点推导与可保存判定。
 *
 * @author Joker.X
 */
class SubagentProfileTest {

    /** 档案名按 kebab-case 收敛。 */
    @Test
    fun `档案名收敛为 kebab-case`() {
        assertEquals("log-auditor", SubagentProfile.normalizeName("  Log_Auditor "))
        assertEquals("apk-inspector", SubagentProfile.normalizeName("apk--inspector-"))
        assertEquals("", SubagentProfile.normalizeName("!!!***"))
    }

    /** 合法的档案名与非法档案名可区分。 */
    @Test
    fun `档案名校验`() {
        assertTrue(SubagentProfile.isValidName("explore"))
        assertTrue(SubagentProfile.isValidName("log-auditor"))
        assertFalse(SubagentProfile.isValidName("a"))
        assertFalse(SubagentProfile.isValidName("Log-Auditor"))
        assertFalse(SubagentProfile.isValidName("log auditor"))
        assertFalse(SubagentProfile.isValidName("a".repeat(49)))
    }

    /** 收敛去除空白与重复项。 */
    @Test
    fun `收敛去除空白与重复项`() {
        val profile = SubagentProfile(
            name = " Log_Auditor ",
            summary = "  日志  审计 ",
            whenToUse = "  需要时  ",
            roleInstruction = "  你是审计子代理  ",
            explicitTools = listOf(" read_file ", "", "read_file", "grep_files"),
            disabledTools = listOf(" web_search ", "web_search", ""),
        ).normalized()

        assertEquals("log-auditor", profile.name)
        assertEquals("日志 审计", profile.summary)
        assertEquals("需要时", profile.whenToUse)
        assertEquals("你是审计子代理", profile.roleInstruction)
        assertEquals(listOf("read_file", "grep_files"), profile.explicitTools)
        assertEquals(listOf("web_search"), profile.disabledTools)
    }

    /** 禁用集合优先，显式集合中的同名工具被移除。 */
    @Test
    fun `禁用集合优先`() {
        val profile = SubagentProfile(
            explicitTools = listOf("read_file", "grep_files"),
            disabledTools = listOf("grep_files"),
        ).normalized()
        assertEquals(listOf("read_file"), profile.explicitTools)
    }

    /** 空显式集合与通配符都表示放开全部可用工具。 */
    @Test
    fun `放开全部工具的判定`() {
        assertTrue(SubagentProfile().allowsAllTools)
        assertTrue(SubagentProfile(explicitTools = listOf("*")).allowsAllTools)
        assertFalse(SubagentProfile(explicitTools = listOf("read_file")).allowsAllTools)
    }

    /** 可保存要求名称、摘要与角色指令齐备。 */
    @Test
    fun `可保存判定`() {
        assertFalse(SubagentProfile().ready)
        assertTrue(
            SubagentProfile(
                name = "log-auditor",
                summary = "日志审计",
                roleInstruction = "定位异常",
            ).ready,
        )
    }

    /** 未声明工具要点时按显式工具推导。 */
    @Test
    fun `工具要点按显式工具推导`() {
        val derived = SubagentProfile(
            explicitTools = listOf("read_file", "grep_files", "*"),
        ).resolvedToolHighlights()
        assertEquals(listOf("read_file", "grep_files"), derived)
        assertEquals(4, SubagentProfile().resolvedToolHighlights().size)
        assertEquals(
            listOf("自定义要点"),
            SubagentProfile(toolHighlights = listOf("自定义要点")).resolvedToolHighlights(),
        )
    }
}
