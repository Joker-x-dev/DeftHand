package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 设备直接控制目录测试。
 *
 * 逐个核对工具名与必填参数集合，并锁定媒体动作枚举与应用信息参数；
 * 该分区只包含 Root 等级为 NONE 的工具，缺少特权时仍然发布。
 *
 * @author Joker.X
 */
class AgentDeviceToolCatalogTest {

    /** 待测分区。 */
    private val catalog = AgentDeviceToolCatalog()

    /** 无 Root 身份的条目。 */
    private val descriptors = catalog.descriptors(
        AgentToolCatalogOptions(),
        AgentToolCapabilities(rootAvailable = false),
    )

    /** 设备分区类别。 */
    @Test
    fun `分区类别为设备直接控制`() {
        assertEquals(AgentToolCategory.DEVICE_DIRECT, catalog.category)
    }

    /** 工具名集合与设计清单一致。 */
    @Test
    fun `工具名集合固定`() {
        assertEquals(EXPECTED_REQUIRED.keys, descriptors.mapTo(linkedSetOf()) { it.name })
    }

    /** 无 Root 身份同样发布全部条目。 */
    @Test
    fun `无 Root 身份仍发布`() {
        assertEquals(EXPECTED_REQUIRED.size, descriptors.size)
    }

    /** 每个工具的必填参数集合固定。 */
    @Test
    fun `必填参数集合固定`() {
        val schemas = descriptors.associate { it.name to assertNotNull(it.schema) }
        EXPECTED_REQUIRED.forEach { (name, required) ->
            assertEquals(required, AgentToolSchemaTestSupport.requiredOf(assertNotNull(schemas[name])), name)
        }
    }

    /** 媒体动作枚举固定。 */
    @Test
    fun `媒体动作枚举固定`() {
        val schema = assertNotNull(descriptors.first { it.name == "media_control" }.schema)
        assertEquals(
            listOf("play", "pause", "play_pause", "next", "previous", "stop"),
            AgentToolSchemaTestSupport.enumOf(schema, "action"),
        )
    }

    /** 应用信息查询声明分页与用户参数。 */
    @Test
    fun `应用信息参数集合固定`() {
        val schema = assertNotNull(descriptors.first { it.name == "inspect_app" }.schema)
        assertEquals(
            setOf("package_name", "user_id", "permission_offset", "permission_limit"),
            AgentToolSchemaTestSupport.propertiesOf(schema).keys,
        )
    }

    /** 分组关闭时不返回条目。 */
    @Test
    fun `分组关闭时不返回条目`() {
        val disabled = catalog.descriptors(
            AgentToolCatalogOptions(deviceDirectTools = false),
            AgentToolCapabilities(rootAvailable = false),
        )
        assertTrue(disabled.isEmpty())
    }

    /** 期望的必填参数集合。 */
    private companion object {

        /** 工具名到必填参数集合。 */
        val EXPECTED_REQUIRED = mapOf(
            "get_flashlight" to emptySet(),
            "set_flashlight" to setOf("enabled"),
            "get_sound_state" to emptySet(),
            "device_status" to emptySet(),
            "network_info" to emptySet(),
            "inspect_app" to setOf("package_name"),
            "media_control" to setOf("action"),
            "top_memory_apps" to emptySet(),
            "top_storage_apps" to emptySet(),
        )
    }
}
