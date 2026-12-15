package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.runtime.browser.screenshot

/**
 * 手势工具目录测试。
 *
 * 逐个核对工具名与必填参数集合：手势参数是模型调用的契约，字段名或必填项变化会让既有提示词失效。
 *
 * @author Joker.X
 */
class AgentGestureToolCatalogTest {

    /** 待测分区。 */
    private val catalog = AgentGestureToolCatalog()

    /** 具备完整能力的条目。 */
    private val descriptors = catalog.descriptors(
        AgentToolCatalogOptions(),
        AgentToolCapabilities(rootAvailable = true),
    )

    /** 手势分区类别。 */
    @Test
    fun `分区类别为手势`() {
        assertEquals(AgentToolCategory.GESTURE, catalog.category)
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

    /** 坐标类工具声明坐标空间枚举。 */
    @Test
    fun `坐标空间枚举固定`() {
        val schemas = descriptors.associate { it.name to assertNotNull(it.schema) }
        COORDINATE_TOOLS.forEach { name ->
            assertEquals(
                listOf("normalized", "screen", "screenshot"),
                AgentToolSchemaTestSupport.enumOf(assertNotNull(schemas[name]), "coordinate_space"),
                name,
            )
        }
    }

    /** 滚动工具声明方向与幅度枚举。 */
    @Test
    fun `滚动方向枚举固定`() {
        val schemas = descriptors.associate { it.name to assertNotNull(it.schema) }
        listOf("scroll", "scroll_element").forEach { name ->
            assertEquals(
                listOf("up", "down", "left", "right"),
                AgentToolSchemaTestSupport.enumOf(assertNotNull(schemas[name]), "direction"),
                name,
            )
            assertEquals(
                listOf("page", "small"),
                AgentToolSchemaTestSupport.enumOf(assertNotNull(schemas[name]), "amount"),
                name,
            )
        }
    }

    /** 节点类工具声明 index 与 observation_id 参数。 */
    @Test
    fun `节点工具参数集合固定`() {
        val schemas = descriptors.associate { it.name to assertNotNull(it.schema) }
        listOf("tap_element", "long_press_element", "scroll_element").forEach { name ->
            val properties = AgentToolSchemaTestSupport.propertiesOf(assertNotNull(schemas[name]))
            assertTrue(properties["index"] != null, name + " 缺少 index")
            assertTrue(properties["observation_id"] != null, name + " 缺少 observation_id")
        }
    }

    /** 条目自身携带 Schema 与说明。 */
    @Test
    fun `条目携带 Schema`() {
        descriptors.forEach { descriptor: AgentToolDescriptor ->
            assertNotNull(descriptor.schema, "缺少 Schema：" + descriptor.name)
            assertTrue(descriptor.description.isNotBlank(), "缺少说明：" + descriptor.name)
        }
    }

    /** 期望的必填参数集合。 */
    private companion object {

        /** 工具名到必填参数集合。 */
        val EXPECTED_REQUIRED = mapOf(
            "tap" to setOf("x", "y", "coordinate_space"),
            "tap_area" to setOf("x1", "y1", "x2", "y2", "coordinate_space"),
            "tap_element" to setOf("index", "observation_id"),
            "click_sequence" to setOf("indices", "observation_id"),
            "long_press" to setOf("x", "y", "coordinate_space"),
            "long_press_element" to setOf("index", "observation_id"),
            "swipe" to setOf("x1", "y1", "x2", "y2", "coordinate_space"),
            "scroll" to setOf("direction"),
            "scroll_element" to setOf("index", "observation_id", "direction"),
        )

        /** 声明坐标空间参数的工具。 */
        val COORDINATE_TOOLS = setOf("tap", "tap_area", "long_press", "swipe")
    }
}
