package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.junit.Test

/**
 * 手机专属工具目录测试。
 *
 * 核对工具名、类别、权限等级、必填参数集合与启动画布枚举；启动画布决定应用在虚拟屏还是主屏打开。
 *
 * @author Joker.X
 */
class AgentPhoneToolCatalogTest {

    /** 待测分区。 */
    private val catalog = AgentPhoneToolCatalog()

    /** 待测注册表。 */
    private val registry = DefaultAgentToolRequirementRegistry()

    /** 默认开关下的条目。 */
    private val descriptors = catalog.descriptors(
        AgentToolCatalogOptions(),
        AgentToolCapabilities(rootAvailable = true),
    )

    /** 手机分区类别。 */
    @Test
    fun `分区类别为手机专属`() {
        assertEquals(AgentToolCategory.PHONE, catalog.category)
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

    /** 权限等级与注册表声明一致，当前上下文属于可降级读取。 */
    @Test
    fun `权限等级固定`() {
        descriptors.forEach { descriptor ->
            assertEquals(
                EXPECTED_ROOT_REQUIREMENT.getValue(descriptor.name),
                assertNotNull(registry.find(descriptor.name)).rootRequirement,
                descriptor.name,
            )
        }
    }

    /** 启动画布枚举与默认值固定。 */
    @Test
    fun `启动画布枚举固定`() {
        val schema = assertNotNull(descriptors.first { it.name == "launch_app" }.schema)
        assertEquals(
            listOf("auto", "virtual", "main"),
            AgentToolSchemaTestSupport.enumOf(schema, "display"),
        )
        assertEquals("auto", AgentToolSchemaTestSupport.defaultValueOf(schema, "display"))
    }

    /** 期望的必填参数集合。 */
    private companion object {

        /** 工具名到 Root 等级。 */
        val EXPECTED_ROOT_REQUIREMENT = mapOf(
            "get_current_context" to RootRequirement.PARTIAL,
            "search_apps" to RootRequirement.NONE,
            "launch_app" to RootRequirement.NONE,
            "present_to_user" to RootRequirement.NONE,
            "open_uri" to RootRequirement.NONE,
        )

        /** 工具名到必填参数集合。 */
        val EXPECTED_REQUIRED = mapOf(
            "get_current_context" to emptySet(),
            "search_apps" to setOf("query"),
            "launch_app" to emptySet(),
            "present_to_user" to emptySet(),
            "open_uri" to setOf("uri"),
        )

        /** 工具名到参数名集合。 */
        val EXPECTED_PROPERTIES = mapOf(
            "get_current_context" to emptySet(),
            "search_apps" to setOf("query", "include_system", "limit"),
            "launch_app" to setOf("package_name", "app_name", "display"),
            "present_to_user" to setOf("reason"),
            "open_uri" to setOf("uri"),
        )
    }
}
