package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test

/**
 * 设备敏感操作目录测试。
 *
 * 核对工具名、必填参数与枚举取值，并锁定分组开关行为；
 * 分区只声明条目，Root 等级不足时的剔除由目录组装器统一裁决。
 *
 * @author Joker.X
 */
class AgentDeviceSensitiveActionToolCatalogTest {

    /** 待测分区。 */
    private val catalog = AgentDeviceSensitiveActionToolCatalog()

    /** 全部分组开启时的条目。 */
    private val descriptors = catalog.descriptors(
        AgentToolCatalogOptions(deviceSensitiveActionTools = true),
        AgentToolCapabilities(rootAvailable = true),
    )

    /** 分区类别为设备敏感操作。 */
    @Test
    fun `分区类别为设备敏感操作`() {
        assertEquals(AgentToolCategory.DEVICE_SENSITIVE_ACTION, catalog.category)
    }

    /** 工具名集合与 Eta 写入分组一致。 */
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

    /** 响铃模式枚举固定。 */
    @Test
    fun `响铃模式枚举固定`() {
        val schema = assertNotNull(descriptors.first { it.name == "set_sound_mode" }.schema)
        assertEquals(
            listOf("normal", "silent", "vibrate"),
            AgentToolSchemaTestSupport.enumOf(schema, "mode"),
        )
    }

    /** 勿扰模式枚举固定。 */
    @Test
    fun `勿扰模式枚举固定`() {
        val schema = assertNotNull(descriptors.first { it.name == "set_do_not_disturb" }.schema)
        assertEquals(
            listOf("off", "priority", "alarms", "silent"),
            AgentToolSchemaTestSupport.enumOf(schema, "mode"),
        )
    }

    /** 敏感标记按工具语义判定：系统设置写入属于敏感工具。 */
    @Test
    fun `敏感标记按工具语义`() {
        descriptors.forEach { descriptor ->
            assertEquals(
                descriptor.name in SENSITIVE_TOOLS,
                AgentSensitiveToolPolicy.isSensitive(descriptor.name),
                descriptor.name,
            )
        }
    }

    /** 设备状态与包状态控制参数固定。 */
    @Test
    fun `设备状态与包状态参数固定`() {
        val device = assertNotNull(descriptors.first { it.name == "set_device_state" }.schema)
        assertEquals(
            listOf(
                "wifi",
                "bluetooth",
                "mobile_data",
                "airplane_mode",
                "location",
                "nfc",
                "battery_saver",
                "auto_rotate",
                "auto_brightness",
                "dark_mode",
                "night_light",
            ),
            AgentToolSchemaTestSupport.enumOf(device, "target"),
        )

        val app = assertNotNull(descriptors.first { it.name == "app_state_control" }.schema)
        assertEquals(
            listOf("force_stop", "freeze", "unfreeze"),
            AgentToolSchemaTestSupport.enumOf(app, "action"),
        )
        assertEquals(255, AgentToolSchemaTestSupport.propertyOf(app, "package_name")
            .getValue("maxLength").jsonPrimitive.int)
    }

    /** 分组关闭时不返回条目。 */
    @Test
    fun `分组关闭时不返回条目`() {
        val disabled = catalog.descriptors(
            AgentToolCatalogOptions(),
            AgentToolCapabilities(rootAvailable = true),
        )
        assertTrue(disabled.isEmpty())
    }

    /** 期望的必填参数集合。 */
    private companion object {

        /** 工具名到必填参数集合。 */
        val EXPECTED_REQUIRED = linkedMapOf(
            "set_sound_mode" to setOf("mode"),
            "set_do_not_disturb" to setOf("mode"),
            "set_hotspot" to setOf("enabled"),
            "set_setting" to setOf("namespace", "key", "value"),
            "set_device_state" to setOf("target", "enabled"),
            "app_state_control" to setOf("package_name", "action"),
        )

        /** 分区内需要敏感标记的工具。 */
        val SENSITIVE_TOOLS = setOf("set_setting")
    }
}
