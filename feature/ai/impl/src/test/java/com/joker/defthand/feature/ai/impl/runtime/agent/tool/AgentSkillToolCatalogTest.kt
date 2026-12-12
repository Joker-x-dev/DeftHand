package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.base

/**
 * 技能工具目录测试。
 *
 * 核对工具名、类别、权限等级、必填参数集合与 GitHub 安装参数约束；
 * 发现与安装开关分别控制两类扩展工具是否发布。
 *
 * @author Joker.X
 */
class AgentSkillToolCatalogTest {

    /** 待测分区。 */
    private val catalog = AgentSkillToolCatalog()

    /** 待测注册表。 */
    private val registry = DefaultAgentToolRequirementRegistry()

    /** 开启 GitHub 发现与安装的条目。 */
    private val descriptors = catalog.descriptors(
        AgentToolCatalogOptions(skillGitHubDiscovery = true, skillGitHubInstall = true),
        AgentToolCapabilities(rootAvailable = true),
    )

    /** 技能分区类别。 */
    @Test
    fun `分区类别为技能`() {
        assertEquals(AgentToolCategory.SKILL, catalog.category)
    }

    /** 工具名集合与设计清单一致。 */
    @Test
    fun `工具名集合固定`() {
        assertEquals(EXPECTED_REQUIRED.keys, descriptors.mapTo(linkedSetOf()) { it.name })
    }

    /** 每个工具的必填参数集合固定。 */
    @Test
    fun `必填参数集合固定`() {
        val schemas = descriptors.associate { it.name to assertNotNull(it.schema) }
        EXPECTED_REQUIRED.forEach { (name, required) ->
            assertEquals(required, AgentToolSchemaTestSupport.requiredOf(assertNotNull(schemas[name])), name)
        }
    }

    /** 每个工具的参数集合固定。 */
    @Test
    fun `参数集合固定`() {
        val schemas = descriptors.associate { it.name to assertNotNull(it.schema) }
        EXPECTED_PROPERTIES.forEach { (name, properties) ->
            assertEquals(
                properties,
                AgentToolSchemaTestSupport.propertiesOf(assertNotNull(schemas[name])).keys,
                name,
            )
        }
    }

    /** 技能工具全部不依赖 Root。 */
    @Test
    fun `权限等级均为无需特权`() {
        descriptors.forEach { descriptor ->
            assertEquals(RootRequirement.NONE, assertNotNull(registry.find(descriptor.name)).rootRequirement, descriptor.name)
        }
    }

    /** 安装路径数组约束固定。 */
    @Test
    fun `安装路径数组约束固定`() {
        val schema = assertNotNull(descriptors.first { it.name == "skills_install_from_github" }.schema)
        val paths = AgentToolSchemaTestSupport.propertyOf(schema, "paths")
        assertEquals("1", paths.getValue("minItems").jsonPrimitive.content)
        assertEquals("20", paths.getValue("maxItems").jsonPrimitive.content)
        assertEquals("true", paths.getValue("uniqueItems").jsonPrimitive.content)
        val items = paths.getValue("items") as JsonObject
        assertEquals("1000", items.getValue("maxLength").jsonPrimitive.content)
    }

    /** 默认开关只发布基础读取工具。 */
    @Test
    fun `默认开关只发布基础读取工具`() {
        val base = catalog.descriptors(
            AgentToolCatalogOptions(),
            AgentToolCapabilities(rootAvailable = true),
        )
        assertEquals(
            setOf("skills_list", "skills_read", "skills_read_resource"),
            base.mapTo(linkedSetOf()) { it.name },
        )
    }

    /** 只开启 GitHub 发现时不发布安装工具。 */
    @Test
    fun `只开启发现时不发布安装工具`() {
        val discoveryOnly = catalog.descriptors(
            AgentToolCatalogOptions(skillGitHubDiscovery = true, skillGitHubInstall = false),
            AgentToolCapabilities(rootAvailable = true),
        )
        assertEquals(
            setOf("skills_list", "skills_read", "skills_read_resource", "skills_list_curated", "skills_inspect_github"),
            discoveryOnly.mapTo(linkedSetOf()) { it.name },
        )
        assertTrue(discoveryOnly.none { it.name == "skills_install_from_github" })
    }

    /** 期望的必填参数集合。 */
    private companion object {

        /** 工具名到必填参数集合。 */
        val EXPECTED_REQUIRED = mapOf(
            "skills_list" to emptySet(),
            "skills_read" to setOf("skillId"),
            "skills_read_resource" to setOf("skillId", "relativePath"),
            "skills_list_curated" to emptySet(),
            "skills_inspect_github" to setOf("repository"),
            "skills_install_from_github" to setOf("repository", "paths"),
        )

        /** 工具名到参数名集合。 */
        val EXPECTED_PROPERTIES = mapOf(
            "skills_list" to setOf("query", "limit"),
            "skills_read" to setOf("skillId", "maxChars"),
            "skills_read_resource" to setOf("skillId", "relativePath", "maxChars"),
            "skills_list_curated" to emptySet(),
            "skills_inspect_github" to setOf("repository", "ref", "path"),
            "skills_install_from_github" to setOf(
                "repository",
                "ref",
                "paths",
                "replaceExisting",
                "expectedReplacementId",
            ),
        )
    }
}
