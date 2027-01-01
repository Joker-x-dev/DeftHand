package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 记忆工具目录测试。
 *
 * 核对工具名、类别、权限等级、必填参数集合与写入模式枚举；分组与只读开关决定写入工具是否发布。
 *
 * @author Joker.X
 */
class AgentMemoryToolCatalogTest {

    /** 待测分区。 */
    private val catalog = AgentMemoryToolCatalog()

    /** 待测注册表。 */
    private val registry = DefaultAgentToolRequirementRegistry()

    /** 可读写记忆时的条目。 */
    private val descriptors = catalog.descriptors(
        AgentToolCatalogOptions(memoryTools = true, memoryWritable = true),
        AgentToolCapabilities(rootAvailable = true),
    )

    /** 记忆分区类别。 */
    @Test
    fun `分区类别为记忆`() {
        assertEquals(AgentToolCategory.MEMORY, catalog.category)
    }

    /** 工具名集合与设计清单一致。 */
    @Test
    fun `工具名集合固定`() {
        assertEquals(setOf("memory_get", "memory_write", "mind_read", "mind_update", "mind_write_brief", "mind_forget"), descriptors.mapTo(linkedSetOf()) { it.name })
    }

    /** 每个工具的必填参数集合固定。 */
    @Test
    fun `必填参数集合固定`() {
        val schemas = descriptors.associate { it.name to assertNotNull(it.schema) }
        assertTrue(AgentToolSchemaTestSupport.requiredOf(assertNotNull(schemas["memory_get"])).isEmpty())
        assertEquals(
            setOf("mode", "revision"),
            AgentToolSchemaTestSupport.requiredOf(assertNotNull(schemas["memory_write"])),
        )
    }

    /** 每个工具的参数集合固定。 */
    @Test
    fun `参数集合固定`() {
        val schemas = descriptors.associate { it.name to assertNotNull(it.schema) }
        assertEquals(
            setOf("section", "query", "start_line", "max_chars"),
            AgentToolSchemaTestSupport.propertiesOf(assertNotNull(schemas["memory_get"])).keys,
        )
        assertEquals(
            setOf("section", "mode", "revision", "start_line", "end_line", "content"),
            AgentToolSchemaTestSupport.propertiesOf(assertNotNull(schemas["memory_write"])).keys,
        )
    }

    /** 记忆工具全部不依赖 Root。 */
    @Test
    fun `权限等级均为无需特权`() {
        descriptors.forEach { descriptor ->
            assertEquals(RootRequirement.NONE, assertNotNull(registry.find(descriptor.name)).rootRequirement, descriptor.name)
        }
    }

    /** 写入模式枚举固定。 */
    @Test
    fun `写入模式枚举固定`() {
        val schema = assertNotNull(descriptors.first { it.name == "memory_write" }.schema)
        assertEquals(
            listOf("replace_range", "append", "clear"),
            AgentToolSchemaTestSupport.enumOf(schema, "mode"),
        )
    }

    /** 关闭记忆分组时不返回条目。 */
    @Test
    fun `记忆分组关闭时不返回条目`() {
        assertTrue(
            catalog.descriptors(
                AgentToolCatalogOptions(memoryTools = false),
                AgentToolCapabilities(rootAvailable = true),
            ).isEmpty(),
        )
    }

    /** 只读模式只发布读取工具。 */
    @Test
    fun `只读模式收窄条目`() {
        val readOnly = catalog.descriptors(
            AgentToolCatalogOptions(memoryTools = true, memoryWritable = false),
            AgentToolCapabilities(rootAvailable = true),
        )
        assertEquals(setOf("memory_get", "mind_read"), readOnly.mapTo(linkedSetOf()) { it.name })
    }
}
