package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentToolNames
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 子代理工具目录测试。
 *
 * 核对工具名、类别、权限等级、必填参数与档案清单渲染；子代理分组开关关闭时整个分区不发布。
 *
 * @author Joker.X
 */
class AgentSubagentToolCatalogTest {

    /** 待测注册表。 */
    private val registry = DefaultAgentToolRequirementRegistry()

    /** 带档案清单的分区。 */
    private val catalog = AgentSubagentToolCatalog {
        "- explore：只读探索（工具：read_file, grep_files）"
    }

    /** 开启子代理分组的条目。 */
    private val descriptors = catalog.descriptors(
        AgentToolCatalogOptions(subagentTools = true),
        AgentToolCapabilities(rootAvailable = true),
    )

    /** 分区类别为子代理分组。 */
    @Test
    fun `分区类别为子代理`() {
        assertEquals(AgentToolCategory.SUBAGENT, catalog.category)
    }

    /** 工具名集合固定。 */
    @Test
    fun `工具名集合固定`() {
        assertEquals(
            linkedSetOf(SubagentToolNames.RUN, SubagentToolNames.PROFILE),
            descriptors.mapTo(linkedSetOf()) { descriptor -> descriptor.name },
        )
    }

    /** 必填参数集合固定。 */
    @Test
    fun `必填参数集合固定`() {
        val schemas = descriptors.associate { descriptor -> descriptor.name to assertNotNull(descriptor.schema) }
        assertEquals(
            setOf("prompt"),
            AgentToolSchemaTestSupport.requiredOf(assertNotNull(schemas[SubagentToolNames.RUN])),
        )
        assertEquals(
            setOf("action"),
            AgentToolSchemaTestSupport.requiredOf(assertNotNull(schemas[SubagentToolNames.PROFILE])),
        )
    }

    /** 参数集合固定。 */
    @Test
    fun `参数集合固定`() {
        val schemas = descriptors.associate { descriptor -> descriptor.name to assertNotNull(descriptor.schema) }
        assertEquals(
            setOf("profile", "prompt", "description"),
            AgentToolSchemaTestSupport.propertiesOf(assertNotNull(schemas[SubagentToolNames.RUN])).keys,
        )
        assertEquals(
            setOf(
                "action",
                "name",
                "summary",
                "whenToUse",
                "roleInstruction",
                "tools",
                "disabledTools",
                "allowFileWriteAndTerminal",
            ),
            AgentToolSchemaTestSupport.propertiesOf(assertNotNull(schemas[SubagentToolNames.PROFILE])).keys,
        )
    }

    /** 工具说明包含当前可用档案清单。 */
    @Test
    fun `工具说明包含档案清单`() {
        val run = descriptors.first { descriptor -> descriptor.name == SubagentToolNames.RUN }
        assertTrue(run.description.contains("explore"))
        assertTrue(run.description.contains("read_file"))
    }

    /** 关闭子代理分组时不发布条目。 */
    @Test
    fun `关闭分组不发布`() {
        val disabled = catalog.descriptors(
            AgentToolCatalogOptions(subagentTools = false),
            AgentToolCapabilities(rootAvailable = true),
        )
        assertTrue(disabled.isEmpty())
    }

    /** 两个工具都不依赖 Root 权限。 */
    @Test
    fun `权限等级均为无需特权`() {
        descriptors.forEach { descriptor ->
            assertEquals(
                RootRequirement.NONE,
                assertNotNull(registry.find(descriptor.name)).rootRequirement,
                descriptor.name,
            )
        }
    }

    /** 子代理工具不随能力快照变化。 */
    @Test
    fun `不随能力收窄`() {
        val restricted = catalog.descriptors(
            AgentToolCatalogOptions(subagentTools = true),
            AgentToolCapabilities(rootAvailable = false, accessibilityAvailable = false),
        )
        assertEquals(descriptors.map { descriptor -> descriptor.name }, restricted.map { descriptor -> descriptor.name })
        assertFalse(restricted.any { descriptor -> descriptor.schema == null })
    }
}
