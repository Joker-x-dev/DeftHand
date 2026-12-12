package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test

/**
 * 设备敏感读取目录测试。
 *
 * 核对工具名、必填参数、取值范围与分组开关，并确认条目均被敏感策略标记，
 * 保证凭据、闹钟、计时器与短信验证码的原始内容不进入持久会话。
 *
 * @author Joker.X
 */
class AgentDeviceSensitiveReadToolCatalogTest {

    /** 待测分区。 */
    private val catalog = AgentDeviceSensitiveReadToolCatalog()

    /** 全部分组开启时的条目。 */
    private val descriptors = catalog.descriptors(
        AgentToolCatalogOptions(deviceSensitiveReadTools = true),
        AgentToolCapabilities(rootAvailable = true),
    )

    /** 分区类别为设备敏感读取。 */
    @Test
    fun `分区类别为设备敏感读取`() {
        assertEquals(AgentToolCategory.DEVICE_SENSITIVE_READ, catalog.category)
    }

    /** 工具名集合与 Eta 读取分组一致。 */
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

    /** 条目全部标记为敏感。 */
    @Test
    fun `条目全部敏感`() {
        descriptors.forEach { descriptor ->
            assertTrue(AgentSensitiveToolPolicy.isSensitive(descriptor.name), "未标记敏感：" + descriptor.name)
        }
    }

    /** Wi‑Fi 凭据查询参数固定。 */
    @Test
    fun `Wi‑Fi 凭据参数固定`() {
        val schema = assertNotNull(descriptors.first { it.name == "wifi_credentials" }.schema)
        assertEquals(
            setOf("ssid", "limit"),
            AgentToolSchemaTestSupport.propertiesOf(schema).keys,
        )
        assertEquals(128, intKeyword(schema, "ssid", "maxLength"))
        assertEquals(1, intKeyword(schema, "limit", "minimum"))
        assertEquals(50, intKeyword(schema, "limit", "maximum"))
    }

    /** 闹钟查询参数集合与范围固定。 */
    @Test
    fun `闹钟查询参数固定`() {
        val schema = assertNotNull(descriptors.first { it.name == "list_alarms" }.schema)
        assertEquals(
            setOf("enabled_only", "query", "hour", "minute", "offset", "limit"),
            AgentToolSchemaTestSupport.propertiesOf(schema).keys,
        )
        assertEquals(200, intKeyword(schema, "query", "maxLength"))
        assertEquals(0, intKeyword(schema, "offset", "minimum"))
        assertEquals(10_000, intKeyword(schema, "offset", "maximum"))
        assertEquals(50, intKeyword(schema, "limit", "maximum"))
    }

    /** 计时器与短信验证码读取范围固定。 */
    @Test
    fun `计时器与验证码参数固定`() {
        val timers = assertNotNull(descriptors.first { it.name == "list_active_timers" }.schema)
        assertEquals(1, intKeyword(timers, "limit", "minimum"))
        assertEquals(50, intKeyword(timers, "limit", "maximum"))

        val sms = assertNotNull(descriptors.first { it.name == "read_sms_code" }.schema)
        assertEquals(1, intKeyword(sms, "max_age_minutes", "minimum"))
        assertEquals(1_440, intKeyword(sms, "max_age_minutes", "maximum"))
    }

    /** 系统设置与日志读取参数集合固定。 */
    @Test
    fun `系统设置与日志参数固定`() {
        val setting = assertNotNull(descriptors.first { it.name == "get_setting" }.schema)
        assertEquals(
            listOf("system", "secure", "global"),
            AgentToolSchemaTestSupport.enumOf(setting, "namespace"),
        )
        assertEquals(200, intKeyword(setting, "key", "maxLength"))

        val logcat = assertNotNull(descriptors.first { it.name == "get_logcat" }.schema)
        assertEquals(500, intKeyword(logcat, "max_lines", "maximum"))
        assertEquals(10_000, intKeyword(logcat, "scan_lines", "maximum"))
        assertEquals(200, intKeyword(logcat, "query", "maxLength"))
        assertEquals(
            listOf("V", "D", "I", "W", "E", "F"),
            AgentToolSchemaTestSupport.enumOf(logcat, "level"),
        )
        assertEquals(
            listOf("main", "system", "crash", "events", "radio", "all", "default"),
            AgentToolSchemaTestSupport.enumOf(logcat, "buffer"),
        )
    }

    /** 使用情况与位置读取参数集合固定。 */
    @Test
    fun `使用情况与位置参数固定`() {
        val activity = assertNotNull(descriptors.first { it.name == "recent_app_activity" }.schema)
        assertEquals(168, intKeyword(activity, "max_age_hours", "maximum"))
        assertEquals(50, intKeyword(activity, "limit", "maximum"))

        val usage = assertNotNull(descriptors.first { it.name == "app_usage_summary" }.schema)
        assertEquals(168, intKeyword(usage, "max_age_hours", "maximum"))

        val health = assertNotNull(descriptors.first { it.name == "get_health_summary" }.schema)
        assertEquals(30, intKeyword(health, "days", "maximum"))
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
            "wifi_credentials" to emptySet<String>(),
            "list_alarms" to emptySet<String>(),
            "list_active_timers" to emptySet<String>(),
            "read_sms_code" to emptySet<String>(),
            "get_setting" to setOf("namespace", "key"),
            "recent_app_activity" to emptySet<String>(),
            "app_usage_summary" to emptySet<String>(),
            "get_current_location" to emptySet<String>(),
            "get_device_environment" to emptySet<String>(),
            "get_health_summary" to emptySet<String>(),
            "get_logcat" to emptySet<String>(),
        )
    }
}
