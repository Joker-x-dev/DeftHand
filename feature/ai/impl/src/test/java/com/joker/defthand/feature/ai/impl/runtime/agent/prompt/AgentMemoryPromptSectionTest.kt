package com.joker.defthand.feature.ai.impl.runtime.agent.prompt

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemoryRepository
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.FakeAgentMemoryStore
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.component.providerName
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillCatalog
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillContentSource
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillOrigin
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillParser
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillResourceRead

/**
 * 记忆段落测试。
 *
 * 验证 AgentMemoryPromptSection 在记忆存在/缺失时的段落输出。
 *
 * @author Joker.X
 */
class AgentMemoryPromptSectionTest {

    private val store = FakeAgentMemoryStore()
    private val repository = AgentMemoryRepository(store)

    /** 上下文。 */
    private val context = AgentPromptExtensionContext(
        config = ModelConfig(
            providerId = "test",
            providerName = "Test",
            baseUrl = "http://localhost",
            apiKey = "key",
            model = "test-model",
            systemPrompt = "",
        ),
        capabilities = AgentToolCapabilities(rootAvailable = false, accessibilityAvailable = false),
        tools = listOf(AgentToolDescriptor("memory_get")),
    )

    /** 禁用读取后不复用会话中已固定的记忆。 */
    @Test
    fun disabledMemoryHidesCachedContent() {
        store.write(AgentMemoryRepository.STORAGE_KEY_PREFIX + "global", "# 核心记忆\n偏好")
        val section = AgentMemoryPromptSection(repository, 4096, "memory-test")
        assertNotNull(section.section(context))
        assertNull(section.section(context.copy(tools = emptyList())))
        assertNull(section.section(context.copy(tools = listOf(AgentToolDescriptor("memory_get", enabled = false)))))
    }

    /** 仅授权个人文档时提供查询指导，不泄露长期记忆或旧工具名。 */
    @Test
    fun personalGuideWithoutGlobalAccess() {
        store.write(AgentMemoryRepository.STORAGE_KEY_PREFIX + "global", "# 核心记忆\n私有内容")
        val section = AgentMemoryPromptSection(repository, 4096)
        val guide = assertNotNull(section.section(context.copy(tools = listOf(AgentToolDescriptor("mind_read")))))
        assertTrue("mind_read" in guide && "memory_get" !in guide && "私有内容" !in guide)
    }

    /** 无记忆时返回 null。 */
    @Test
    fun `无记忆时返回null`() {
        val section = AgentMemoryPromptSection(repository, 128_000)
        val result = section.section(context)
        assertNull(result)
    }

    /** 有记忆时返回非空段落且包含核心正文。 */
    @Test
    fun `有记忆时返回段落`() {
        store.write(
            AgentMemoryRepository.STORAGE_KEY_PREFIX + "global",
            "# 核心记忆\n偏好：中文回复",
        )
        val section = AgentMemoryPromptSection(repository, 128_000)
        val result = section.section(context)
        assertNotNull(result)
        assertTrue(result.contains("持久记忆"))
        assertTrue(result.contains("偏好：中文回复"))
    }
}


/**
 * 内置技能目录识别测试。
 *
 * 验证 SkillCatalog 能识别新增的三个内置技能。
 *
 * @author Joker.X
 */
class BuiltinSkillsRecognitionTest {

    /** 三个技能文本。 */
    private val fakeSkills = mapOf(
        "self-improving-agent" to "---\nname: self-improving-agent\ndisplay: 自我改进\ndescription: 记录非平凡失败到结构化记忆中\n---\n\n# 自我改进代理\n工具层可能在每次工具失败后自动将错误写入记忆。",
        "skill-creator" to "---\nname: skill-creator\ndisplay: 创建技能\ndescription: 创建或更新有效技能\n---\n\n# 技能创建器\n当任务是创建、完善或维护技能时使用此工作流。",
        "skill-installer" to "---\nname: skill-installer\ndisplay: 安装技能\ndescription: 从受信任的 curated 目录或公共 GitHub 仓库发现并安装 Skills\nhandler: skill_installer\n---\n\n# 技能安装器\n为 DeftHand 安装 Skills 时使用此工作流。",
    )

    /** 三个技能全部被目录识别。 */
    @Test
    fun `三个内置技能全部被目录识别`() {
        val source = object : com.joker.defthand.feature.ai.impl.runtime.skill.SkillContentSource {
            override val origin = com.joker.defthand.feature.ai.impl.runtime.skill.SkillOrigin.BUILTIN
            override fun loadSkills() = fakeSkills.map { (id, text) ->
                com.joker.defthand.feature.ai.impl.runtime.skill.SkillParser.parse(id, text)!!
                    .copy(origin = com.joker.defthand.feature.ai.impl.runtime.skill.SkillOrigin.BUILTIN)
            }
            override fun readSkillText(skillId: String): String? = fakeSkills[skillId]
            override fun listResources(skillId: String): List<String> = emptyList()
            override fun readResource(skillId: String, relativePath: String) =
                com.joker.defthand.feature.ai.impl.runtime.skill.SkillResourceRead.NotFound
        }
        val catalog = com.joker.defthand.feature.ai.impl.runtime.skill.SkillCatalog(listOf(source))
        val skills = catalog.skills()
        assertEquals(3, skills.size)
        assertTrue(skills.any { it.id == "self-improving-agent" })
        assertTrue(skills.any { it.id == "skill-creator" })
        assertTrue(skills.any { it.id == "skill-installer" })
    }

    /** skill-installer 带 handler。 */
    @Test
    fun `skill-installer带handler`() {
        val text = fakeSkills["skill-installer"]!!
        val skill = com.joker.defthand.feature.ai.impl.runtime.skill.SkillParser.parse("skill-installer", text)!!
        assertEquals("skill_installer", skill.handler)
        assertEquals("安装技能", skill.display)
    }
}
