package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.feature.ai.api.model.subagent.SubagentProfile
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 子代理工具筛选测试。
 *
 * 核对默认只读集合、显式白名单、禁用集合、写入开关与两类硬约束：子代理工具永远不可见
 * （递归禁止），独占前台交互的工具即使写进显式集合也不会发布。
 *
 * @author Joker.X
 */
class SubagentToolPolicyTest {

    /** 主运行已发布的工具名，覆盖只读、写入、GUI 与子代理工具。 */
    private val published = listOf(
        "read_file",
        "write_file",
        "grep_files",
        "web_search",
        "tap",
        "observe_screen",
        "subagent_run",
        "subagent_profile",
    )

    /** 默认档案只发布只读工具。 */
    @Test
    fun `默认档案只发布只读工具`() {
        val profile = SubagentBuiltinProfiles.EXPLORE
        assertEquals(
            setOf("read_file", "grep_files", "web_search"),
            SubagentToolPolicy.allowedTools(profile, published),
        )
    }

    /** 开启写入后发布写入工具。 */
    @Test
    fun `开启写入后发布写入工具`() {
        val profile = SubagentBuiltinProfiles.CODER
        assertTrue(SubagentToolPolicy.isAllowed(profile, "write_file"))
        assertFalse(SubagentToolPolicy.isAllowed(SubagentBuiltinProfiles.EXPLORE, "write_file"))
    }

    /** 子代理工具对任何档案都不可见。 */
    @Test
    fun `子代理工具永远不可见`() {
        val profile = SubagentBuiltinProfiles.CODER.copy(
            explicitTools = listOf("*", "subagent_run", "subagent_profile"),
        )
        assertFalse(SubagentToolPolicy.isAllowed(profile, "subagent_run"))
        assertFalse(SubagentToolPolicy.isAllowed(profile, "subagent_profile"))
    }

    /** 显式工具集是封闭白名单。 */
    @Test
    fun `显式工具集收敛可见范围`() {
        val profile = SubagentBuiltinProfiles.EXPLORE.copy(explicitTools = listOf("grep_files"))
        assertEquals(setOf("grep_files"), SubagentToolPolicy.allowedTools(profile, published))
    }

    /** 显式集合中的 GUI 工具仍被拒绝。 */
    @Test
    fun `显式集合不能放开前台交互工具`() {
        val profile = SubagentBuiltinProfiles.CODER.copy(
            explicitTools = listOf("*", "tap", "observe_screen"),
            allowFileWriteAndTerminal = true,
        )
        assertFalse(SubagentToolPolicy.isAllowed(profile, "tap"))
        assertFalse(SubagentToolPolicy.isAllowed(profile, "observe_screen"))
    }

    /** 禁用集合优先于允许集合。 */
    @Test
    fun `禁用集合优先`() {
        val profile = SubagentBuiltinProfiles.EXPLORE.copy(disabledTools = listOf("web_search"))
        assertEquals(setOf("read_file", "grep_files"), SubagentToolPolicy.allowedTools(profile, published))
    }

    /** 禁用集合包含全部子代理工具。 */
    @Test
    fun `禁用集合包含子代理工具`() {
        val disabled = SubagentToolPolicy.disabledTools(published, listOf("read_file"))
        assertTrue(disabled.containsAll(SubagentToolNames.ALL))
        assertTrue(disabled.contains("write_file"))
        assertFalse(disabled.contains("read_file"))
    }

    /** 空白工具名不被允许。 */
    @Test
    fun `空白工具名不被允许`() {
        assertFalse(SubagentToolPolicy.isAllowed(SubagentBuiltinProfiles.EXPLORE, " "))
    }

    /** 写入开关关闭时，显式列出的写入工具也不发布。 */
    @Test
    fun `写入开关关闭时显式工具也不发布`() {
        val profile = SubagentProfile(
            name = "audit",
            explicitTools = listOf("read_file", "write_file"),
            allowFileWriteAndTerminal = false,
        )
        assertEquals(setOf("read_file"), SubagentToolPolicy.allowedTools(profile, published))
    }
}
