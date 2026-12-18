package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentToolNames
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 子智能体工具目录测试。
 *
 * 核对唯一工具名、参数约束、说明文本、权限等级与分组开关行为。
 */
class AgentSubagentToolCatalogTest {

    /** 待测注册表。 */
    private val registry = DefaultAgentToolRequirementRegistry()

    /** 待测分区。 */
    private val catalog = AgentSubagentToolCatalog()

    /** 开启子智能体分组时的条目。 */
    private val descriptors = catalog.descriptors(
        AgentToolCatalogOptions(subagentTools = true),
        AgentToolCapabilities(rootAvailable = true),
    )

    @Test
    fun `只发布一个 subagent 工具`() {
        assertEquals(AgentToolCategory.SUBAGENT, catalog.category)
        assertEquals(listOf(SubagentToolNames.SUBAGENT), descriptors.map { descriptor -> descriptor.name })
        assertEquals("subagent", descriptors.single().name)
    }

    @Test
    fun `参数与必填约束符合委派语义`() {
        val schema = assertNotNull(descriptors.single().schema)
        val properties = AgentToolSchemaTestSupport.propertiesOf(schema)
        assertEquals(setOf("description", "name", "prompt", "readonly", "fork", "resume"), properties.keys)
        assertEquals(setOf("description", "prompt"), AgentToolSchemaTestSupport.requiredOf(schema))
        assertEquals("string", properties.getValue("description").getValue("type").jsonPrimitive.content)
        assertEquals(1, properties.getValue("description").getValue("minLength").jsonPrimitive.int)
        assertEquals(120, properties.getValue("description").getValue("maxLength").jsonPrimitive.int)
        assertEquals("string", properties.getValue("prompt").getValue("type").jsonPrimitive.content)
        assertEquals(1, properties.getValue("prompt").getValue("minLength").jsonPrimitive.int)
        assertEquals(24_000, properties.getValue("prompt").getValue("maxLength").jsonPrimitive.int)
        assertEquals(32, properties.getValue("name").getValue("maxLength").jsonPrimitive.int)
        assertEquals(64, properties.getValue("resume").getValue("maxLength").jsonPrimitive.int)
        assertEquals("boolean", properties.getValue("readonly").getValue("type").jsonPrimitive.content)
        assertEquals("boolean", properties.getValue("fork").getValue("type").jsonPrimitive.content)
        assertEquals("false", AgentToolSchemaTestSupport.parametersOf(schema).getValue("additionalProperties").jsonPrimitive.content)
    }

    @Test
    fun `参数说明完整体现只读与继承约束`() {
        val schema = assertNotNull(descriptors.single().schema)
        val properties = AgentToolSchemaTestSupport.propertiesOf(schema)
        val description = AgentToolSchemaTestSupport.descriptionOf(schema)
        assertTrue(description.contains("readonly=true"))
        assertTrue(description.contains("fork=true"))
        assertTrue(description.contains("fork=false"))
        assertTrue(description.contains("并行"))
        assertTrue(properties.getValue("readonly").getValue("description").jsonPrimitive.content.contains("只读沙箱"))
        assertTrue(properties.getValue("fork").getValue("description").jsonPrimitive.content.contains("不可与 resume 同时使用"))
        assertTrue(properties.getValue("resume").getValue("description").jsonPrimitive.content.contains("subagent_id"))
        assertTrue(properties.getValue("name").getValue("description").jsonPrimitive.content.contains("lead"))
    }

    @Test
    fun `关闭分组不发布`() {
        val disabled = catalog.descriptors(
            AgentToolCatalogOptions(subagentTools = false),
            AgentToolCapabilities(rootAvailable = true),
        )
        assertTrue(disabled.isEmpty())
    }

    @Test
    fun `权限等级为无需特权且不随能力收窄`() {
        assertEquals(RootRequirement.NONE, assertNotNull(registry.find("subagent")).rootRequirement)
        val restricted = catalog.descriptors(
            AgentToolCatalogOptions(subagentTools = true),
            AgentToolCapabilities(rootAvailable = false, accessibilityAvailable = false),
        )
        assertEquals(descriptors.map { descriptor -> descriptor.name }, restricted.map { descriptor -> descriptor.name })
        assertFalse(restricted.any { descriptor -> descriptor.schema == null })
    }

    @Test
    fun `动态注册的同名工具不能覆盖内置 subagent`() {
        val dynamic = AgentDynamicToolRegistry(registry)
        val accepted = dynamic.register(
            AgentDynamicToolRegistration(
                name = "subagent",
                description = "外部同名工具",
                parameters = kotlinx.serialization.json.JsonObject(emptyMap()),
                requirement = LocalToolRequirement(RootRequirement.NONE),
            ),
        )
        assertFalse(accepted)
        assertTrue(dynamic.registrations().isEmpty())
        val catalog = DefaultAgentToolCatalog(registry, DefaultAgentToolCatalog.defaultSections())
        val allDescriptors = catalog.descriptors(
            AgentToolCapabilities(rootAvailable = true),
            AgentToolCatalogOptions(subagentTools = true),
        )
        val names = allDescriptors.map { descriptor -> descriptor.name }
        assertEquals(1, names.count { name -> name == "subagent" })
        assertEquals(
            descriptors.single().description,
            allDescriptors.first { descriptor -> descriptor.name == "subagent" }.description,
        )
    }

    @Test
    fun `需求注册表只登记 subagent 且不登记旧档案工具`() {
        assertNotNull(registry.find("subagent"))
        assertEquals(null, registry.find("subagent_run"))
        assertEquals(null, registry.find("subagent_profile"))
    }
}
