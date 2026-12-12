package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.feature.ai.api.model.subagent.SubagentProfile
import com.joker.defthand.feature.ai.api.model.subagent.SubagentProfileEntries
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 子代理档案编解码测试。
 *
 * 覆盖默认值、JSON 往返、跨版本字段容错、损坏内容回落与集合收敛：无法解析的内容返回 null，
 * 不完整档案与非法名称不进入持久化集合。
 *
 * @author Joker.X
 */
class SubagentProfileCodecTest {

    /** 未保存时返回空值。 */
    @Test
    fun `未保存返回空值`() {
        assertNull(SubagentProfileCodec.decodeOrNull(null))
        assertNull(SubagentProfileCodec.decodeOrNull("  "))
        assertEquals(null, SubagentProfileCodec.decodeOrNull("{not-json"))
    }

    /** 编码后可完整解码。 */
    @Test
    fun `编码往返保持取值`() {
        val entries = SubagentProfileEntries(
            customProfiles = listOf(
                SubagentProfile(
                    name = "log-auditor",
                    summary = "日志审计",
                    whenToUse = "需要定位崩溃时",
                    roleInstruction = "定位异常堆栈",
                    explicitTools = listOf("get_logcat", "grep_files"),
                    disabledTools = listOf("write_file"),
                    allowFileWriteAndTerminal = false,
                ),
            ),
            disabledBuiltinNames = listOf("plan"),
        )
        val decoded = assertNotNull(
            SubagentProfileCodec.decodeOrNull(SubagentProfileCodec.encode(entries)),
        )
        assertEquals(entries.normalized(), decoded)
    }

    /** 缺失字段与未知字段不破坏旧版本读取。 */
    @Test
    fun `解码容忍缺失与未知字段`() {
        val decoded = assertNotNull(
            SubagentProfileCodec.decodeOrNull("{\"disabledBuiltinNames\":[\"explore\"],\"futureField\":true}"),
        )
        assertEquals(listOf("explore"), decoded.disabledBuiltinNames)
        assertTrue(decoded.customProfiles.isEmpty())
    }

    /** 不完整自定义档案在收敛时被丢弃。 */
    @Test
    fun `收敛丢弃不完整档案`() {
        val normalized = SubagentProfileEntries(
            customProfiles = listOf(
                SubagentProfile(name = "ok-profile", summary = "摘要", roleInstruction = "指令"),
                SubagentProfile(name = "no-summary", roleInstruction = "指令"),
                SubagentProfile(name = "no-role", summary = "摘要"),
            ),
            disabledBuiltinNames = listOf(" explore ", "explore", ""),
        ).normalized()
        assertEquals(listOf("ok-profile"), normalized.customProfiles.map { profile -> profile.name })
        assertEquals(listOf("explore"), normalized.disabledBuiltinNames)
    }

    /** 自定义档案统一标记为非内置。 */
    @Test
    fun `自定义档案标记为非内置`() {
        val normalized = SubagentProfileEntries(
            customProfiles = listOf(
                SubagentProfile(
                    name = "log-auditor",
                    summary = "摘要",
                    roleInstruction = "指令",
                    builtin = true,
                ),
            ),
        ).normalized()
        assertEquals(false, normalized.customProfiles.single().builtin)
    }
}
