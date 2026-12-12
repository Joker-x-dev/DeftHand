package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import com.joker.defthand.feature.ai.api.model.agent.ToolSystemAccess
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 通知工具目录测试。
 *
 * 核对工具名、类别、权限等级、必填参数集合与敏感标记；通知内容属于个人数据，
 * 敏感标记与通知访问能力共同决定可用性。
 *
 * @author Joker.X
 */
class AgentNotificationToolCatalogTest {

    /** 待测分区。 */
    private val catalog = AgentNotificationToolCatalog()

    /** 待测注册表。 */
    private val registry = DefaultAgentToolRequirementRegistry()

    /** 开启设备敏感读取分组的条目。 */
    private val descriptors = catalog.descriptors(
        AgentToolCatalogOptions(deviceSensitiveReadTools = true),
        AgentToolCapabilities(rootAvailable = true),
    )

    /** 通知分区类别。 */
    @Test
    fun `分区类别为通知`() {
        assertEquals(AgentToolCategory.NOTIFICATION, catalog.category)
    }

    /** 工具名集合与设计清单一致。 */
    @Test
    fun `工具名集合固定`() {
        assertEquals(
            setOf("recent_notifications", "search_notification_history"),
            descriptors.mapTo(linkedSetOf()) { it.name },
        )
    }

    /** 两个工具都没有必填参数。 */
    @Test
    fun `必填参数集合固定`() {
        descriptors.forEach { descriptor ->
            assertTrue(
                AgentToolSchemaTestSupport.requiredOf(assertNotNull(descriptor.schema)).isEmpty(),
                descriptor.name + " 不应有必填参数",
            )
        }
    }

    /** 每个工具的参数集合固定。 */
    @Test
    fun `参数集合固定`() {
        val schemas = descriptors.associate { it.name to assertNotNull(it.schema) }
        assertEquals(
            setOf("package_name", "limit"),
            AgentToolSchemaTestSupport.propertiesOf(assertNotNull(schemas["recent_notifications"])).keys,
        )
        assertEquals(
            setOf("query", "package_name", "max_age_hours", "limit"),
            AgentToolSchemaTestSupport.propertiesOf(assertNotNull(schemas["search_notification_history"])).keys,
        )
    }

    /** 通知工具需要特殊权限但不强制 Root。 */
    @Test
    fun `权限等级均为部分依赖`() {
        descriptors.forEach { descriptor ->
            val requirement = assertNotNull(registry.find(descriptor.name))
            assertEquals(RootRequirement.PARTIAL, requirement.rootRequirement, descriptor.name)
            assertEquals(ToolSystemAccess.NOTIFICATIONS, requirement.systemAccess, descriptor.name)
        }
    }

    /** 通知工具全部标记为敏感。 */
    @Test
    fun `工具标记为敏感`() {
        descriptors.forEach { descriptor ->
            assertTrue(AgentSensitiveToolPolicy.isSensitive(descriptor.name), descriptor.name)
        }
    }

    /** 关闭设备敏感读取分组时不返回条目。 */
    @Test
    fun `设备敏感读取分组关闭时不返回条目`() {
        assertTrue(
            catalog.descriptors(
                AgentToolCatalogOptions(deviceSensitiveReadTools = false),
                AgentToolCapabilities(rootAvailable = true),
            ).isEmpty(),
        )
    }
}
