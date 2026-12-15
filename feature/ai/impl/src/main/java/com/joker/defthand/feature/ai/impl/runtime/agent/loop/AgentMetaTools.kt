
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
 * 精简模式下初始只直接发布这两个元工具；所有普通工具都先通过 list_tools 查看说明，
 * 再通过 load_tools 加载完整 Schema 后才能调用。工具本身仍受用户开关和设备能力约束。
 *
 * @author Joker.X
 */
internal object AgentMetaTools {

    /** 查询工具说明的工具名。 */
    const val LIST = "list_tools"

    /** 加载工具 Schema 的工具名。 */
    const val LOAD = "load_tools"

    /** 精简模式初始即可用的元工具名。 */
    val names: Set<String> = setOf(LIST, LOAD)

    /** list_tools 单次返回的最大条目数。 */
    const val LIST_LIMIT = 8

    /**
     * 元工具描述。
     *
     * @return 工具条目
     * @author Joker.X
     */
    fun descriptors(): List<AgentToolDescriptor> = listOf(
        AgentToolDescriptor(
            name = LIST,
            description = "按关键词或分组名查询工具的名称和用途摘要，不返回参数 Schema；不传查询词时返回工具分组索引；查询后需用 load_tools 加载才能调用。",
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
        description = "按关键词或分组名查询工具的名称和用途摘要。不传 query 与 group 时返回工具分组索引；查询结果最多 $LIST_LIMIT 条，附带总数与是否截断。需要调用查询到的工具时，下一轮用 load_tools 加载完整参数 Schema。",
        properties = mapOf(
            "query" to AgentToolSchema.text("工具名称或用途关键词，例如 手电筒、记忆、亮度；query 与 group 都省略时只返回工具分组索引。"),
            "group" to AgentToolSchema.text("可选，限定在某个工具分组内，例如 设备控制、网页搜索。"),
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
