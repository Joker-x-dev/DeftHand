package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 文本与系统工具目录测试。
 *
 * 逐个核对工具名与必填参数集合，并锁定按键、匹配方式与系统面板枚举；
 * 这些取值直接决定执行层能否识别模型调用。
 *
 * @author Joker.X
 */
class AgentTextSystemToolCatalogTest {

    /** 待测分区。 */
    private val catalog = AgentTextSystemToolCatalog()

    /** 具备 Root 权限的条目。 */
    private val privileged = catalog.descriptors(
        AgentToolCatalogOptions(),
        AgentToolCapabilities(rootAvailable = true),
    )

    /** 文本分区类别。 */
    @Test
    fun `分区类别为文本系统`() {
        assertEquals(AgentToolCategory.TEXT_SYSTEM, catalog.category)
    }

    /** 工具名集合与设计清单一致。 */
    @Test
    fun `工具名集合固定`() {
        assertEquals(EXPECTED_REQUIRED.keys, privileged.mapTo(linkedSetOf()) { it.name })
    }

    /** 每个工具的必填参数集合固定。 */
    @Test
    fun `必填参数集合固定`() {
        val schemas = privileged.associate { it.name to assertNotNull(it.schema) }
        EXPECTED_REQUIRED.forEach { (name, required) ->
            assertEquals(required, AgentToolSchemaTestSupport.requiredOf(assertNotNull(schemas[name])), name)
        }
    }

    /** 系统按键枚举固定。 */
    @Test
    fun `按键枚举固定`() {
        val schema = assertNotNull(privileged.first { it.name == "press_key" }.schema)
        assertEquals(
            listOf("BACK", "HOME", "ENTER", "RECENTS", "PASTE", "NOTIFICATIONS", "QUICK_SETTINGS"),
            AgentToolSchemaTestSupport.enumOf(schema, "button"),
        )
    }

    /** 文本写入模式与匹配方式枚举固定。 */
    @Test
    fun `输入与匹配枚举固定`() {
        val schemas = privileged.associate { it.name to assertNotNull(it.schema) }
        assertEquals(
            listOf("replace", "append"),
            AgentToolSchemaTestSupport.enumOf(assertNotNull(schemas["type_text"]), "mode"),
        )
        assertEquals(
            listOf("contains", "exact", "prefix", "regex"),
            AgentToolSchemaTestSupport.enumOf(assertNotNull(schemas["wait_for_text"]), "match"),
        )
        assertEquals(
            listOf("notifications", "quick_settings"),
            AgentToolSchemaTestSupport.enumOf(assertNotNull(schemas["open_system_panel"]), "panel"),
        )
    }

    /** 无可执行参数的工具不声明必填项。 */
    @Test
    fun `空参数工具无必填项`() {
        val schemas = privileged.associate { it.name to assertNotNull(it.schema) }
        listOf("get_clipboard", "wait").forEach { name ->
            assertTrue(
                AgentToolSchemaTestSupport.requiredOf(assertNotNull(schemas[name])).isEmpty(),
                name + " 不应有必填参数",
            )
        }
    }

    /** 条目自身携带 Schema 与说明。 */
    @Test
    fun `条目携带 Schema`() {
        privileged.forEach { descriptor ->
            assertNotNull(descriptor.schema, "缺少 Schema：" + descriptor.name)
            assertTrue(descriptor.description.isNotBlank(), "缺少说明：" + descriptor.name)
        }
    }

    /** 期望的必填参数集合。 */
    private companion object {

        /** 工具名到必填参数集合。 */
        val EXPECTED_REQUIRED = mapOf(
            "type_text" to setOf("text"),
            "set_clipboard" to setOf("text"),
            "get_clipboard" to emptySet(),
            "press_key" to setOf("button"),
            "wait" to emptySet(),
            "wait_for_text" to setOf("text"),
            "wait_for_package" to setOf("package_name"),
            "open_system_panel" to setOf("panel"),
        )
    }
}
