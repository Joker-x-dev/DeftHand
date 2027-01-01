package com.joker.defthand.feature.ai.impl.runtime.agent.loop

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolCatalog
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolRequirementRegistry
import com.joker.defthand.feature.ai.impl.model.ModelToolGroup
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Test

/** 内置动作合并与权限边界回归。 */
class ModelToolProjectionTest {
    /** 全部操作均可用的模拟设备目录。 */
    private val catalog = DefaultAgentToolCatalog(
        DefaultAgentToolRequirementRegistry(),
        DefaultAgentToolCatalog.defaultSections(),
    ).descriptors(AgentToolCapabilities(rootAvailable = true), ALL_OPTIONS).map { it.copy(enabled = true) }

    /** 应用控制兼容历史参数，冲突调用不进入底层执行。 */
    @Test
    fun appActionAlias() {
        val projection = ModelToolProjection(catalog)
        val call = ToolCall("app", "device_control", """{"action":"app_state","package_name":"org.example","app_action":"freeze"}""")
        val expected = ToolCall("app", "app_state_control", """{"package_name":"org.example","action":"freeze"}""")
        assertEquals(expected, projection.resolve(call))
        assertEquals(expected, projection.resolve(call.copy(argumentsJson = call.argumentsJson.replace("app_action", "app_state_action"))))
        val conflict = call.copy(argumentsJson = call.argumentsJson.replace("{", """{"app_state_action":"unfreeze","""))
        assertEquals(conflict, projection.resolve(conflict))
    }

    /** 全量检查领域选择器、所有参数及关闭单项后的路由隔离。 */
    @Test
    fun everyMergedActionRoundTrips() {
        val projection = ModelToolProjection(catalog)
        val actions = ModelToolGroup.entries.flatMap { it.actions }
        assertEquals(36, actions.map { it.id }.distinct().size)
        for (domain in ModelToolGroup.entries) {
            val merged = projection.descriptors.single { it.name == domain.id }
            val fields = merged.schema!!.getValue("function").jsonObject.getValue("parameters")
                .jsonObject.getValue("properties").jsonObject
            for ((selector, action) in domain.selectors) {
                assertEquals(domain.id, projection.entryFor(action.id))
                val original = catalog.single { it.name == action.id }
                val params = original.schema!!.getValue("function").jsonObject.getValue("parameters")
                    .jsonObject.getValue("properties").jsonObject
                // 不同字段使用独立标记，验证同名参数还原时不会串值。
                val expected = params.keys.associateWith { JsonPrimitive(it) }
                val aliases = expected.mapKeys { (key, _) ->
                    listOf(key, "${selector}_$key", "${action.id}_$key", "app_action").first {
                        it != domain.discriminator && fields[it]?.jsonObject?.minus("description") ==
                            params.getValue(key).jsonObject.minus("description")
                    }
                }
                val args = aliases + (domain.discriminator to JsonPrimitive(selector))
                val call = ToolCall("test", domain.id, JsonObject(args).toString())
                assertEquals(ToolCall("test", action.id, JsonObject(expected).toString()), projection.resolve(call))
                val restricted = ModelToolProjection(catalog.filterNot { it.name == action.id })
                assertEquals(call, restricted.resolve(call))
            }
        }
    }

    /** 对照真实目录检查完整数量和调用标识。 */
    @Test
    fun fullCatalog() {
        val projection = ModelToolProjection(catalog)
        assertEquals(88, catalog.size)
        assertEquals(58, projection.descriptors.size, projection.descriptors.joinToString { it.name })
        val call = ToolCall("a", "device_info", """{"target":"display"}""", 3)
        assertEquals(ToolCall("a", "get_display_state", "{}", 3), projection.resolve(call))
        assertEquals(catalog, ModelToolProjection(catalog, false).descriptors)
    }

    /** 入口不得选择已关闭动作、其他组动作或无关参数。 */
    @Test
    fun restrictedCatalog() {
        val projection = ModelToolProjection(catalog.map { it.copy(enabled = it.name != "get_display_state") })
        for (args in listOf("""{"operation":"get_display_state"}""", """{"operation":"set_alarm"}""",
            """{"operation":"get_sound_state","unrelated":1}""", "{}")) {
            val call = ToolCall("a", "device_info", args)
            assertSame(call, projection.resolve(call))
        }
        val external = AgentToolDescriptor("device_info", external = true)
        val call = ToolCall("b", "device_info", """{"operation":"get_sound_state"}""")
        assertSame(call, ModelToolProjection(catalog + external).resolve(call))
    }

    /** 领域关闭后单独授权一个旧动作不会顺带解锁其余动作。 */
    @Test
    fun domainSwitchRoundTrip() {
        val ids = ModelToolGroup.ALARM.actions.map { it.id }
        assertEquals(listOf("alarm"), ModelToolGroup.switchIds(ids))
        val remaining = ModelToolGroup.disabledActions(listOf("alarm")) - "set_timer"
        assertEquals(ids.toSet() - "set_timer", ModelToolGroup.switchIds(remaining).toSet())
        assertEquals(setOf("set_timer"), ModelToolGroup.disabledActions(listOf("set_timer")))
    }

    /** 验证真实闹钟与手电筒参数还原，并拒绝遗漏必填值的调用。 */
    @Test
    fun domainArguments() {
        val projection = ModelToolProjection(catalog)
        val call = ToolCall("b", "alarm", """{"action":"create_alarm","hour":7,"minute":30}""")
        assertEquals(ToolCall("b", "set_alarm", """{"hour":7,"minute":30}"""), projection.resolve(call))
        val missing = call.copy(argumentsJson = """{"action":"create_alarm"}""")
        assertSame(missing, projection.resolve(missing))
        val light = ToolCall("c", "device_control", """{"action":"flashlight","enabled":true}""")
        assertEquals(ToolCall("c", "set_flashlight", """{"enabled":true}"""), projection.resolve(light))
    }

    private companion object {

        /** 全部分组开启时的目录开关。 */
        val ALL_OPTIONS = AgentToolCatalogOptions(
            scheduledTaskManage = true,
            terminalTools = true,
            browserTools = true,
            deviceDirectTools = true,
            deviceSensitiveReadTools = true,
            deviceSensitiveActionTools = true,
            skillGitHubDiscovery = true,
            skillGitHubInstall = true,
            memoryTools = true,
            memoryWritable = true,
            localWebSearch = true,
            imageGenTools = true,
        )
    }
}
