package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test

/**
 * 文件视觉工具目录测试。
 *
 * 核对分区类别、工具名、必填参数、路径长度上限、分组开关与权限登记，
 * 并确认图片读取被敏感策略标记。
 *
 * @author Joker.X
 */
class AgentFileVisionToolCatalogTest {

    /** 待测分区。 */
    private val catalog = AgentFileVisionToolCatalog()

    /** 待测注册表。 */
    private val registry = DefaultAgentToolRequirementRegistry()

    /** 开启终端分组时的条目。 */
    private val descriptors = catalog.descriptors(
        AgentToolCatalogOptions(terminalTools = true),
        AgentToolCapabilities(rootAvailable = true),
    )

    /** 分区类别为文件。 */
    @Test
    fun `分区类别为文件`() {
        assertEquals(AgentToolCategory.FILE, catalog.category)
    }

    /** 工具名与必填参数固定。 */
    @Test
    fun `工具名与必填参数固定`() {
        assertEquals(listOf("read_image"), descriptors.map { descriptor -> descriptor.name })
        val schema = assertNotNull(descriptors.single().schema)
        assertEquals(setOf("path"), AgentToolSchemaTestSupport.requiredOf(schema))
        assertEquals(
            setOf("path"),
            AgentToolSchemaTestSupport.propertiesOf(schema).keys,
        )
        assertEquals(
            1_024,
            AgentToolSchemaTestSupport.propertyOf(schema, "path").getValue("maxLength").jsonPrimitive.int,
        )
    }

    /** 图片读取需要特殊授权且为敏感工具。 */
    @Test
    fun `权限与敏感标记固定`() {
        assertEquals(RootRequirement.PARTIAL, assertNotNull(registry.find("read_image")).rootRequirement)
        assertTrue(AgentSensitiveToolPolicy.isSensitive("read_image"))
    }

    /** 关闭终端分组时不返回条目。 */
    @Test
    fun `终端分组关闭时不返回条目`() {
        assertTrue(
            catalog.descriptors(
                AgentToolCatalogOptions(terminalTools = false),
                AgentToolCapabilities(rootAvailable = true),
            ).isEmpty(),
        )
    }
}
