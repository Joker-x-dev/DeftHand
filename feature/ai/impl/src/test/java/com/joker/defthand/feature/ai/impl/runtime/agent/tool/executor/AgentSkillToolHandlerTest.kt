package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.impl.runtime.skill.Skill
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 技能读取工具执行器测试。
 *
 * 覆盖技能列举的过滤与分页、正文按 id/名称/路径解析与字符截断、资源读取的路径穿越拦截
 * 与各类失败映射，以及内置精选目录的结果标记。资源路径穿越用例同时确认越界路径不会
 * 进入数据来源。
 *
 * @author Joker.X
 */
class AgentSkillToolHandlerTest {

    /** 技能数据来源假实现。 */
    private val source = FakeAgentSkillSource()

    /** 列举执行器。 */
    private val listHandler = SkillsListToolHandler(source)

    /** 正文读取执行器。 */
    private val readHandler = SkillsReadToolHandler(source)

    /** 资源读取执行器。 */
    private val resourceHandler = SkillsReadResourceToolHandler(source)

    /** 精选目录执行器。 */
    private val curatedHandler = SkillsListCuratedToolHandler(source)

    /** 预置两个技能。 */
    private fun seedSkills() {
        source.skillList = listOf(
            Skill(
                id = "alpha",
                name = "Alpha",
                display = "甲",
                description = "处理甲类任务",
                examples = listOf("做甲"),
                handler = "alpha",
                body = "甲技能正文",
            ),
            Skill(
                id = "beta",
                name = "Beta",
                display = "乙",
                description = "处理乙类任务",
                body = "乙技能正文",
            ),
        )
        source.resourcesBySkill = mapOf(
            "alpha" to listOf("references/guide.md", "SKILL.md"),
        )
    }

    /** 列举结果包含元信息与资源列表。 */
    @Test
    fun `列举技能包含资源列表`() = runBlocking {
        seedSkills()
        val result = listHandler.execute(buildJsonObject { put("limit", 1) })
        assertEquals(null, result.codeOrNull())
        assertEquals("1", result.payload["count"].toString())
        assertEquals("2", result.payload["total"].toString())
        assertTrue(result.payload["skills"].toString().contains("\"id\":\"alpha\""))
        assertTrue(result.payload["skills"].toString().contains("references/guide.md"))
        assertTrue(result.payload["skills"].toString().contains("\"resourceCount\":2"))
    }

    /** 列举按关键词过滤。 */
    @Test
    fun `列举技能按关键词过滤`() = runBlocking {
        seedSkills()
        val result = listHandler.execute(buildJsonObject { put("query", "乙类") })
        assertEquals(null, result.codeOrNull())
        assertEquals("1", result.payload["count"].toString())
        assertTrue(result.payload["skills"].toString().contains("\"id\":\"beta\""))
    }

    /** 列举数量越界被拒绝。 */
    @Test
    fun `列举数量越界`() = runBlocking {
        val result = listHandler.execute(buildJsonObject { put("limit", 0) })
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
    }

    /** 按技能 id 读取正文。 */
    @Test
    fun `按 id 读取技能正文`() = runBlocking {
        seedSkills()
        source.skillTexts = mapOf("alpha" to AgentSkillRead.Content("skills/alpha/SKILL.md", "正文内容"))
        val result = readHandler.execute(buildJsonObject { put("skillId", "alpha") })
        assertEquals(null, result.codeOrNull())
        assertEquals(listOf("alpha"), source.skillReads)
        assertEquals("正文内容", result.payload["content"].toString().trim('"'))
        assertEquals("skills/alpha/SKILL.md", result.payload["path"].toString().trim('"'))
    }

    /** 按 SKILL.md 路径读取技能正文。 */
    @Test
    fun `按路径读取技能正文`() = runBlocking {
        seedSkills()
        val result = readHandler.execute(
            buildJsonObject { put("skillId", "skills/beta/SKILL.md") },
        )
        assertEquals(null, result.codeOrNull())
        assertEquals(listOf("beta"), source.skillReads)
    }

    /** 按展示名读取技能正文。 */
    @Test
    fun `按展示名读取技能正文`() = runBlocking {
        seedSkills()
        val result = readHandler.execute(buildJsonObject { put("skillId", "乙") })
        assertEquals(null, result.codeOrNull())
        assertEquals(listOf("beta"), source.skillReads)
    }

    /** 正文按字符预算截断。 */
    @Test
    fun `技能正文截断`() = runBlocking {
        seedSkills()
        source.skillTexts = mapOf(
            "alpha" to AgentSkillRead.Content("skills/alpha/SKILL.md", "x".repeat(600)),
        )
        val result = readHandler.execute(
            buildJsonObject {
                put("skillId", "alpha")
                put("maxChars", 512)
            },
        )
        assertEquals(null, result.codeOrNull())
        assertEquals("512", result.payload["chars"].toString())
        assertEquals("600", result.payload["totalChars"].toString())
        assertEquals("true", result.payload["truncated"].toString())
    }

    /** 截断点不落在代理对中间。 */
    @Test
    fun `截断不拆分代理对`() = runBlocking {
        seedSkills()
        source.skillTexts = mapOf(
            "alpha" to AgentSkillRead.Content("skills/alpha/SKILL.md", "a".repeat(511) + "\uD83D\uDE00"),
        )
        val result = readHandler.execute(
            buildJsonObject {
                put("skillId", "alpha")
                put("maxChars", 512)
            },
        )
        assertEquals(null, result.codeOrNull())
        assertEquals("511", result.payload["chars"].toString())
    }

    /** 未安装技能返回技能不存在。 */
    @Test
    fun `技能不存在`() = runBlocking {
        seedSkills()
        val result = readHandler.execute(buildJsonObject { put("skillId", "gamma") })
        assertEquals(AgentToolErrorCodes.SKILL_NOT_FOUND, result.codeOrNull())
        assertTrue(source.skillReads.isEmpty())
    }

    /** 正文读取失败返回独立原因码。 */
    @Test
    fun `技能正文读取失败`() = runBlocking {
        seedSkills()
        source.skillTexts = mapOf("alpha" to AgentSkillRead.Failed)
        val result = readHandler.execute(buildJsonObject { put("skillId", "alpha") })
        assertEquals(AgentToolErrorCodes.SKILL_RESOURCE_UNAVAILABLE, result.codeOrNull())
    }

    /** 正文字符预算越界被拒绝。 */
    @Test
    fun `技能正文字符预算越界`() = runBlocking {
        seedSkills()
        val result = readHandler.execute(
            buildJsonObject {
                put("skillId", "alpha")
                put("maxChars", 100)
            },
        )
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
    }

    /** 资源读取成功。 */
    @Test
    fun `读取技能资源`() = runBlocking {
        seedSkills()
        source.resourceResults["alpha/references/guide.md"] =
            AgentSkillResourceRead.Content("references/guide.md", "指南")
        val result = resourceHandler.execute(
            buildJsonObject {
                put("skillId", "alpha")
                put("relativePath", "references/guide.md")
            },
        )
        assertEquals(null, result.codeOrNull())
        assertEquals("references/guide.md", result.payload["relativePath"].toString().trim('"'))
        assertEquals("skills/alpha/references/guide.md", result.payload["path"].toString().trim('"'))
        assertEquals(listOf("alpha" to "references/guide.md"), source.resourceReads)
    }

    /** 路径穿越与绝对路径被拦截且不进入数据来源。 */
    @Test
    fun `资源路径越界被拦截`() = runBlocking {
        seedSkills()
        val invalidPaths = listOf(
            "../secret.txt",
            "references/../../other/SKILL.md",
            "/etc/passwd",
            "references\\guide.md",
            "references//guide.md",
            "./guide.md",
            "https://example.com/guide.md",
            "",
        )
        invalidPaths.forEach { path ->
            val result = resourceHandler.execute(
                buildJsonObject {
                    put("skillId", "alpha")
                    put("relativePath", path)
                },
            )
            assertEquals(
                AgentToolErrorCodes.SKILL_RESOURCE_OUTSIDE_ROOT,
                result.codeOrNull(),
                path,
            )
        }
        assertTrue(source.resourceReads.isEmpty())
    }

    /** 资源不存在返回独立原因码。 */
    @Test
    fun `资源不存在`() = runBlocking {
        seedSkills()
        source.resourceResults["alpha/references/missing.md"] =
            AgentSkillResourceRead.ResourceNotFound
        val result = resourceHandler.execute(
            buildJsonObject {
                put("skillId", "alpha")
                put("relativePath", "references/missing.md")
            },
        )
        assertEquals(AgentToolErrorCodes.SKILL_RESOURCE_NOT_FOUND, result.codeOrNull())
    }

    /** 二进制资源返回独立原因码。 */
    @Test
    fun `资源不是文本`() = runBlocking {
        seedSkills()
        source.resourceResults["alpha/logo.bin"] = AgentSkillResourceRead.Binary
        val result = resourceHandler.execute(
            buildJsonObject {
                put("skillId", "alpha")
                put("relativePath", "logo.bin")
            },
        )
        assertEquals(AgentToolErrorCodes.SKILL_RESOURCE_BINARY, result.codeOrNull())
    }

    /** 超大资源返回独立原因码。 */
    @Test
    fun `资源超过上限`() = runBlocking {
        seedSkills()
        source.resourceResults["alpha/big.txt"] = AgentSkillResourceRead.TooLarge
        val result = resourceHandler.execute(
            buildJsonObject {
                put("skillId", "alpha")
                put("relativePath", "big.txt")
            },
        )
        assertEquals(AgentToolErrorCodes.SKILL_RESOURCE_TOO_LARGE, result.codeOrNull())
    }

    /** 资源读取失败返回独立原因码。 */
    @Test
    fun `资源读取失败`() = runBlocking {
        seedSkills()
        source.resourceResults["alpha/references/guide.md"] = AgentSkillResourceRead.Failed
        val result = resourceHandler.execute(
            buildJsonObject {
                put("skillId", "alpha")
                put("relativePath", "references/guide.md")
            },
        )
        assertEquals(AgentToolErrorCodes.SKILL_RESOURCE_UNAVAILABLE, result.codeOrNull())
    }

    /** 资源技能不存在返回技能不存在。 */
    @Test
    fun `资源技能不存在`() = runBlocking {
        seedSkills()
        val result = resourceHandler.execute(
            buildJsonObject {
                put("skillId", "gamma")
                put("relativePath", "guide.md")
            },
        )
        assertEquals(AgentToolErrorCodes.SKILL_NOT_FOUND, result.codeOrNull())
        assertTrue(source.resourceReads.isEmpty())
    }

    /** 精选目录标记内置来源。 */
    @Test
    fun `精选目录返回内置技能`() = runBlocking {
        seedSkills()
        val result = curatedHandler.execute(buildJsonObject { })
        assertEquals(null, result.codeOrNull())
        assertEquals("bundled", result.payload["catalog"].toString().trim('"'))
        assertEquals("false", result.payload["remoteCatalog"].toString())
        assertEquals("2", result.payload["count"].toString())
        assertTrue(result.payload["skills"].toString().contains("\"id\":\"alpha\""))
        assertTrue(result.payload["note"].toString().contains("GitHub"))
    }
}
