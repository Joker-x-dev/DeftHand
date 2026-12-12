package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test

/**
 * 屏幕观察工具目录测试。
 *
 * 核对分区类别、工具名、参数默认值与上下界、无参数工具的封闭参数声明以及权限登记，
 * 这些契约直接决定模型能否取得 observation_id 与节点 index。
 *
 * @author Joker.X
 */
class AgentScreenToolCatalogTest {

    /** 待测分区。 */
    private val catalog = AgentScreenToolCatalog()

    /** 待测注册表。 */
    private val registry = DefaultAgentToolRequirementRegistry()

    /** 分区条目。 */
    private val descriptors = catalog.descriptors(
        AgentToolCatalogOptions(),
        AgentToolCapabilities(rootAvailable = true),
    )

    /** 工具名到 Schema 的映射。 */
    private val schemas = descriptors.associate { descriptor -> descriptor.name to assertNotNull(descriptor.schema) }

    /** 分区类别为屏幕观察。 */
    @Test
    fun `分区类别为屏幕观察`() {
        assertEquals(AgentToolCategory.SCREEN, catalog.category)
    }

    /** 工具名与顺序固定。 */
    @Test
    fun `工具名集合固定`() {
        assertEquals(listOf("observe_screen", "ask_explorer", "release_gui"), descriptors.map { descriptor -> descriptor.name })
    }

    /** observe_screen 参数默认值与上下界对齐 Eta。 */
    @Test
    fun `observe_screen 参数默认值固定`() {
        val schema = assertNotNull(schemas["observe_screen"])
        assertEquals(
            setOf("include_screenshot", "include_ui_tree", "max_nodes"),
            AgentToolSchemaTestSupport.propertiesOf(schema).keys,
        )
        assertEquals(emptySet<String>(), AgentToolSchemaTestSupport.requiredOf(schema))

        assertEquals("false", AgentToolSchemaTestSupport.defaultValueOf(schema, "include_screenshot"))
        assertEquals("true", AgentToolSchemaTestSupport.defaultValueOf(schema, "include_ui_tree"))
        assertEquals("60", AgentToolSchemaTestSupport.defaultValueOf(schema, "max_nodes"))

        val maxNodes = AgentToolSchemaTestSupport.propertyOf(schema, "max_nodes")
        assertEquals(1, maxNodes.getValue("minimum").jsonPrimitive.int)
        assertEquals(120, maxNodes.getValue("maximum").jsonPrimitive.int)
    }

    /** 无视觉能力时不暴露截图参数，避免模型请求图片。 */
    @Test
    fun `无视觉模型不声明截图参数`() {
        val noVision = catalog.descriptors(
            AgentToolCatalogOptions(),
            AgentToolCapabilities(rootAvailable = true, visionAvailable = false),
        )
        val schema = assertNotNull(noVision.first { descriptor -> descriptor.name == "observe_screen" }.schema)
        assertEquals(
            setOf("include_ui_tree", "max_nodes"),
            AgentToolSchemaTestSupport.propertiesOf(schema).keys,
        )
        assertNull(AgentToolSchemaTestSupport.propertiesOf(schema)["include_screenshot"])
    }

    /** release_gui 不声明参数且禁止未声明字段。 */
    @Test
    fun `release_gui 无参数`() {
        val schema = assertNotNull(schemas["release_gui"])
        assertEquals(emptySet<String>(), AgentToolSchemaTestSupport.propertiesOf(schema).keys)
        assertEquals(emptySet<String>(), AgentToolSchemaTestSupport.requiredOf(schema))
        assertEquals(
            "false",
            AgentToolSchemaTestSupport.parametersOf(schema).getValue("additionalProperties").jsonPrimitive.content,
        )
    }

    /** 观察工具依赖无障碍，释放工具不占用 GUI 控制权。 */
    @Test
    fun `权限声明与 Eta 一致`() {
        assertEquals(
            RootRequirement.NONE,
            assertNotNull(registry.find("observe_screen")).rootRequirement,
        )
        assertEquals(
            RootRequirement.NONE,
            assertNotNull(registry.find("release_gui")).rootRequirement,
        )
    }
}
