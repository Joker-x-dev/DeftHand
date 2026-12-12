package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test

/**
 * 系统控制目录测试。
 *
 * 逐个核对工具名、必填参数集合、枚举取值与取值范围，并锁定分组开关行为；
 * 该分区包含不同 Root 等级的工具，缺少特权时的剔除由目录组装器统一裁决。
 *
 * @author Joker.X
 */
class AgentSystemControlToolCatalogTest {

    /** 待测分区。 */
    private val catalog = AgentSystemControlToolCatalog()

    /** 无 Root 身份的条目。 */
    private val descriptors = catalog.descriptors(
        AgentToolCatalogOptions(),
        AgentToolCapabilities(rootAvailable = false),
    )

    /** 分区类别为设备直接控制。 */
    @Test
    fun `分区类别为设备直接控制`() {
        assertEquals(AgentToolCategory.DEVICE_DIRECT, catalog.category)
    }

    /** 工具名集合与 Eta 直接控制分组一致。 */
    @Test
    fun `工具名集合固定`() {
        assertEquals(EXPECTED_REQUIRED.keys, descriptors.mapTo(linkedSetOf()) { it.name })
    }

    /** 分区只声明条目，不按 Root 能力自行剔除。 */
    @Test
    fun `无 Root 身份仍声明全部条目`() {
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

    /** 系统开关枚举与 Eta 一致。 */
    @Test
    fun `系统开关枚举固定`() {
        val schema = assertNotNull(descriptors.first { it.name == "get_device_state" }.schema)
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
            AgentToolSchemaTestSupport.enumOf(schema, "target"),
        )
    }

    /** 亮度与息屏时间的取值范围固定。 */
    @Test
    fun `显示控制取值范围固定`() {
        val brightness = assertNotNull(descriptors.first { it.name == "set_brightness" }.schema)
        assertEquals(0, intKeyword(brightness, "percent", "minimum"))
        assertEquals(100, intKeyword(brightness, "percent", "maximum"))

        val timeout = assertNotNull(descriptors.first { it.name == "set_screen_timeout" }.schema)
        assertEquals(15, intKeyword(timeout, "seconds", "minimum"))
        assertEquals(1800, intKeyword(timeout, "seconds", "maximum"))
    }

    /** 闹钟参数集合、范围与重复星期枚举固定。 */
    @Test
    fun `闹钟参数固定`() {
        val schema = assertNotNull(descriptors.first { it.name == "set_alarm" }.schema)
        assertEquals(
            setOf("hour", "minute", "label", "repeat_days", "vibrate"),
            AgentToolSchemaTestSupport.propertiesOf(schema).keys,
        )
        assertEquals(0, intKeyword(schema, "hour", "minimum"))
        assertEquals(23, intKeyword(schema, "hour", "maximum"))
        assertEquals(0, intKeyword(schema, "minute", "minimum"))
        assertEquals(59, intKeyword(schema, "minute", "maximum"))
        assertEquals(100, intKeyword(schema, "label", "maxLength"))

        val repeatDays = AgentToolSchemaTestSupport.propertyOf(schema, "repeat_days")
        assertEquals("array", repeatDays.getValue("type").jsonPrimitive.content)
        assertEquals(7, repeatDays.getValue("maxItems").jsonPrimitive.int)
        assertEquals(true, repeatDays.getValue("uniqueItems").jsonPrimitive.content.toBoolean())
        assertEquals(
            listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun"),
            repeatDays.getValue("items").jsonObject.getValue("enum").jsonArray
                .map { element -> element.jsonPrimitive.content },
        )
    }

    /** 计时器秒数范围固定。 */
    @Test
    fun `计时器参数固定`() {
        val schema = assertNotNull(descriptors.first { it.name == "set_timer" }.schema)
        assertEquals(
            setOf("duration_seconds", "label"),
            AgentToolSchemaTestSupport.propertiesOf(schema).keys,
        )
        assertEquals(1, intKeyword(schema, "duration_seconds", "minimum"))
        assertEquals(86_400, intKeyword(schema, "duration_seconds", "maximum"))
    }

    /** 音量通道枚举与百分比范围固定。 */
    @Test
    fun `音量参数固定`() {
        val schema = assertNotNull(descriptors.first { it.name == "set_volume" }.schema)
        assertEquals(
            setOf("stream", "percent", "user_id"),
            AgentToolSchemaTestSupport.propertiesOf(schema).keys,
        )
        assertEquals(
            listOf("media", "alarm", "ring", "notification", "voice_call", "system"),
            AgentToolSchemaTestSupport.enumOf(schema, "stream"),
        )
        assertEquals(0, intKeyword(schema, "percent", "minimum"))
        assertEquals(100, intKeyword(schema, "percent", "maximum"))
    }

    /** 分组关闭时不返回条目。 */
    @Test
    fun `分组关闭时不返回条目`() {
        val disabled = catalog.descriptors(
            AgentToolCatalogOptions(deviceDirectTools = false),
            AgentToolCapabilities(rootAvailable = true),
        )
        assertTrue(disabled.isEmpty())
    }

    /** 读取整数关键字。 */
    private fun intKeyword(
        schema: JsonObject,
        property: String,
        keyword: String,
    ): Int = AgentToolSchemaTestSupport.propertyOf(schema, property)
        .getValue(keyword)
        .jsonPrimitive
        .int

    /** 期望的必填参数集合。 */
    private companion object {

        /** 工具名到必填参数集合。 */
        val EXPECTED_REQUIRED = linkedMapOf(
            "get_device_state" to setOf("target"),
            "get_display_state" to emptySet(),
            "set_brightness" to setOf("percent"),
            "set_screen_timeout" to setOf("seconds"),
            "get_hotspot" to emptySet(),
            "set_alarm" to setOf("hour", "minute"),
            "set_timer" to setOf("duration_seconds"),
            "set_volume" to setOf("stream", "percent"),
        )
    }
}
