package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.runtime.browser.navigate
import com.joker.defthand.feature.ai.impl.runtime.browser.screenshot

/**
 * 浏览器工具目录测试。
 *
 * 核对工具名、类别、权限等级、动作枚举与分组行为；动作枚举是离屏浏览器执行层的唯一入口契约。
 *
 * @author Joker.X
 */
class AgentBrowserToolCatalogTest {

    /** 待测分区。 */
    private val catalog = AgentBrowserToolCatalog()

    /** 待测注册表。 */
    private val registry = DefaultAgentToolRequirementRegistry()

    /** 默认开关下的条目。 */
    private val descriptors = catalog.descriptors(
        AgentToolCatalogOptions(),
        AgentToolCapabilities(rootAvailable = true),
    )

    /** 浏览器分区类别。 */
    @Test
    fun `分区类别为浏览器`() {
        assertEquals(AgentToolCategory.BROWSER, catalog.category)
    }

    /** 工具名集合固定。 */
    @Test
    fun `工具名集合固定`() {
        assertEquals(setOf("browser_use"), descriptors.mapTo(linkedSetOf()) { it.name })
    }

    /** 动作枚举固定；只给关键词时 action 可省略。 */
    @Test
    fun `动作枚举固定`() {
        val schema = assertNotNull(descriptors.single().schema)
        assertEquals(emptySet(), AgentToolSchemaTestSupport.requiredOf(schema))
        assertEquals(
            listOf(
                "navigate",
                "search",
                "get_readable",
                "get_text",
                "find_elements",
                "click",
                "type",
                "scroll",
                "screenshot",
                "get_page_info",
                "go_back",
                "go_forward",
                "reload",
                "wait_for_selector",
            ),
            AgentToolSchemaTestSupport.enumOf(schema, "action"),
        )
        assertEquals(listOf("up", "down"), AgentToolSchemaTestSupport.enumOf(schema, "direction"))
    }

    /** 参数集合固定。 */
    @Test
    fun `参数集合固定`() {
        val schema = assertNotNull(descriptors.single().schema)
        assertEquals(
            setOf(
                "action",
                "query",
                "url",
                "selector",
                "text",
                "submit",
                "coordinate_x",
                "coordinate_y",
                "amount",
                "direction",
                "offset",
                "max_chars",
                "read_image",
                "timeout_ms",
            ),
            AgentToolSchemaTestSupport.propertiesOf(schema).keys,
        )
    }

    /** 浏览器工具不依赖 Root。 */
    @Test
    fun `权限等级为无需特权`() {
        descriptors.forEach { descriptor ->
            assertEquals(RootRequirement.NONE, assertNotNull(registry.find(descriptor.name)).rootRequirement)
        }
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
