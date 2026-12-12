
package com.joker.defthand.feature.ai.impl.runtime.agent.loop

import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 精简工具模式的元工具定义。
 *
 * 精简模式下只直接发布核心工具与这两个元工具；其余工具先通过 list_tools 查看说明，
 * 再通过 load_tools 加载完整 Schema。工具本身仍受用户开关和设备能力约束。
 *
 * @author Joker.X
 */
internal object AgentMetaTools {

    /** 查询工具说明的工具名。 */
    const val LIST = "list_tools"

    /** 加载工具 Schema 的工具名。 */
    const val LOAD = "load_tools"

    /** 精简模式初始可用的元工具名。 */
    val names: Set<String> = setOf(LIST, LOAD)

    /** 精简模式始终直接发布的常用工具。 */
    val coreNames: Set<String> = setOf(
        "observe_screen",
        "tap_element",
        "type_text",
        "press_key",
        "wait",
        "launch_app",
    )

    /**
     * 元工具描述。
     *
     * @return 工具条目
     * @author Joker.X
     */
    fun descriptors(): List<AgentToolDescriptor> = listOf(
        AgentToolDescriptor(
            name = LIST,
            description = "按关键词查询当前可用工具的名称和说明，不返回完整参数 Schema。",
            schema = listSchema(),
        ),
        AgentToolDescriptor(
            name = LOAD,
            description = "加载指定工具的完整参数 Schema；加载成功后下一轮才能调用这些工具。",
            schema = loadSchema(),
        ),
    )

    /**
     * 元工具 Schema。
     *
     * @return 元工具声明数组
     * @author Joker.X
     */
    fun schemas(): JsonArray = buildJsonArray {
        descriptors().forEach { descriptor -> descriptor.schema?.let { add(it) } }
    }

    /**
     * list_tools 的参数声明。
     *
     * @return 工具 Schema
     * @author Joker.X
     */
    private fun listSchema(): JsonObject = AgentToolSchema.function(
        name = LIST,
        description = "按关键词查询当前可用工具的名称和说明，不返回完整参数 Schema。",
        properties = mapOf(
            "query" to AgentToolSchema.text("工具名称、用途关键词或分组名。"),
            "group" to AgentToolSchema.text("可选，限制在某个工具分组内。"),
        ),
    )

    /**
     * load_tools 的参数声明。
     *
     * @return 工具 Schema
     * @author Joker.X
     */
    private fun loadSchema(): JsonObject = AgentToolSchema.function(
        name = LOAD,
        description = "加载指定工具的完整参数 Schema；加载成功后下一轮才能调用这些工具。",
        properties = mapOf(
            "names" to buildJsonObject {
                put("type", "array")
                put(
                    "items",
                    buildJsonObject { put("type", "string") },
                )
                put("description", "要加载的工具名列表，最多 8 个。")
                put("maxItems", 8)
            },
        ),
        required = listOf("names"),
    )
}
