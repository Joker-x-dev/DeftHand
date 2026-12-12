package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test

/**
 * 网页工具目录测试。
 *
 * 核对工具名、类别、权限等级、必填参数集合、默认值与 url/document_id 二选一约束；
 * 分组开关决定网页搜索是否随本地搜索配置发布。
 *
 * @author Joker.X
 */
class AgentWebToolCatalogTest {

    /** 待测分区。 */
    private val catalog = AgentWebToolCatalog()

    /** 待测注册表。 */
    private val registry = DefaultAgentToolRequirementRegistry()

    /** 默认开关下的条目。 */
    private val descriptors = catalog.descriptors(
        AgentToolCatalogOptions(),
        AgentToolCapabilities(rootAvailable = true),
    )

    /** 网页分区类别。 */
    @Test
    fun `分区类别为网页`() {
        assertEquals(AgentToolCategory.WEB, catalog.category)
    }

    /** 工具名集合与设计清单一致。 */
    @Test
    fun `工具名集合固定`() {
        assertEquals(setOf("web_search", "fetch_url"), descriptors.mapTo(linkedSetOf()) { it.name })
    }

    /** 每个工具的必填参数集合固定。 */
    @Test
    fun `必填参数集合固定`() {
        val schemas = descriptors.associate { it.name to assertNotNull(it.schema) }
        assertEquals(
            setOf("query"),
            AgentToolSchemaTestSupport.requiredOf(assertNotNull(schemas["web_search"])),
        )
        assertTrue(AgentToolSchemaTestSupport.requiredOf(assertNotNull(schemas["fetch_url"])).isEmpty())
    }

    /** 每个工具的参数集合固定。 */
    @Test
    fun `参数集合固定`() {
        val schemas = descriptors.associate { it.name to assertNotNull(it.schema) }
        assertEquals(
            setOf("query", "max_results"),
            AgentToolSchemaTestSupport.propertiesOf(assertNotNull(schemas["web_search"])).keys,
        )
        assertEquals(
            setOf("url", "document_id", "offset_chars", "max_chars"),
            AgentToolSchemaTestSupport.propertiesOf(assertNotNull(schemas["fetch_url"])).keys,
        )
    }

    /** 网页工具全部不依赖 Root。 */
    @Test
    fun `权限等级均为无需特权`() {
        descriptors.forEach { descriptor ->
            assertEquals(RootRequirement.NONE, assertNotNull(registry.find(descriptor.name)).rootRequirement, descriptor.name)
        }
    }

    /** 搜索默认结果数与 Eta 一致。 */
    @Test
    fun `搜索默认结果数固定`() {
        val schema = assertNotNull(descriptors.first { it.name == "web_search" }.schema)
        assertEquals("5", AgentToolSchemaTestSupport.defaultValueOf(schema, "max_results"))
    }

    /** 正文读取声明 url 与 document_id 二选一。 */
    @Test
    fun `正文读取二选一约束固定`() {
        val schema = assertNotNull(descriptors.first { it.name == "fetch_url" }.schema)
        val oneOf = AgentToolSchemaTestSupport.parametersOf(schema).getValue("oneOf").jsonArray
        assertEquals(2, oneOf.size)
        assertEquals(
            listOf("url", "document_id"),
            oneOf.map { element ->
                element.jsonObject.getValue("required").jsonArray.single().jsonPrimitive.content
            },
        )
        assertEquals("0", AgentToolSchemaTestSupport.defaultValueOf(schema, "offset_chars"))
        assertEquals("12000", AgentToolSchemaTestSupport.defaultValueOf(schema, "max_chars"))
    }

    /** 关闭本地搜索时只保留正文读取。 */
    @Test
    fun `关闭本地搜索时收窄条目`() {
        val narrowed = catalog.descriptors(
            AgentToolCatalogOptions(browserTools = true, localWebSearch = false),
            AgentToolCapabilities(rootAvailable = true),
        )
        assertEquals(setOf("fetch_url"), narrowed.mapTo(linkedSetOf()) { it.name })
    }

    /** 关闭浏览器分组时不返回条目。 */
    @Test
    fun `浏览器分组关闭时不返回条目`() {
        assertTrue(
            catalog.descriptors(
                AgentToolCatalogOptions(browserTools = false),
                AgentToolCapabilities(rootAvailable = true),
            ).isEmpty(),
        )
    }
}
