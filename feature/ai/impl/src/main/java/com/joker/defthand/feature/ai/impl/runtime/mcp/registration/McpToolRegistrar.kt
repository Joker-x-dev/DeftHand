package com.joker.defthand.feature.ai.impl.runtime.mcp.registration

import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpHttpClient
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpRemoteTool
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentDynamicToolExecutor
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentDynamicToolRegistration
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentDynamicToolRegistry
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 远端工具的动态登记与注销。
 *
 * 把 `tools/list` 返回的工具声明转换为动态工具注册项：名称经 [McpToolNaming] 收敛，
 * 说明带服务器来源前缀，参数直接使用远端 Schema，执行器转到对应服务器的 `tools/call`。
 * 外部工具不依赖 Root、LSPosed、无障碍或系统权限，执行条件固定为 [RootRequirement.NONE]。
 *
 * 冲突处理沿用动态注册表的既有规则：与内置工具同名时由注册表拒绝，本层只记录被拒绝的远端工具名，
 * 供界面提示用户；同一服务器内收敛后重名的工具只保留第一个。重复登记同一批工具时先注销后登记，
 * 保证名称集合与服务器当前声明一致。
 *
 * @param dynamicTools 动态工具注册表
 * @param nameResolver 远端工具名到本地工具名的映射，默认使用 [McpToolNaming]
 * @author Joker.X
 */
internal class McpToolRegistrar(
    private val dynamicTools: AgentDynamicToolRegistry,
    private val nameResolver: (McpServerConfig, String) -> String = McpToolNaming::registeredName,
) {

    /**
     * 登记一台服务器的全部远端工具。
     *
     * @param server 服务器配置
     * @param tools 远端工具声明
     * @param client 该服务器的客户端，执行器通过它调用 `tools/call`
     * @return 登记结果，包含成功登记的名称与被拒绝的远端工具名
     * @author Joker.X
     */
    fun register(
        server: McpServerConfig,
        tools: List<McpRemoteTool>,
        client: McpHttpClient,
    ): McpToolRegistrationResult {
        val registered = mutableListOf<String>()
        val conflicts = mutableListOf<String>()
        val usedNames = mutableSetOf<String>()
        tools.forEach { tool ->
            val localName = nameResolver(server, tool.name)
            // 同一服务器内收敛后重名的工具只登记第一个，避免后声明覆盖先声明。
            if (!usedNames.add(localName)) {
                conflicts.add(tool.name)
                return@forEach
            }
            val accepted = dynamicTools.register(
                AgentDynamicToolRegistration(
                    name = localName,
                    description = McpToolNaming.description(server, tool),
                    parameters = McpToolRegistrarSupport.normalizedSchema(tool.inputSchema),
                    requirement = LocalToolRequirement(RootRequirement.NONE),
                    executor = AgentDynamicToolExecutor { arguments ->
                        client.callTool(tool.name, arguments).text
                    },
                ),
            )
            if (accepted) {
                registered.add(localName)
            } else {
                // 与内置工具同名：注册表已拒绝，只需记录远端工具名供界面提示。
                conflicts.add(tool.name)
            }
        }
        return McpToolRegistrationResult(
            registeredNames = registered,
            conflicts = conflicts,
        )
    }

    /**
     * 注销一组已登记的工具。
     *
     * @param names 工具名
     * @return 实际被移除的工具数量
     * @author Joker.X
     */
    fun unregister(names: List<String>): Int {
        var removed = 0
        names.forEach { name ->
            if (dynamicTools.unregister(name) != null) {
                removed += 1
            } else {
                // 内置工具声明与已注销的工具名都会返回 null，只记录名称便于排查。
                AppLogger.d("MCP 工具无需注销：name=" + name)
            }
        }
        return removed
    }
}

/**
 * 远端工具登记结果。
 *
 * @param registeredNames 成功登记到动态注册表的工具名
 * @param conflicts 因同名或重名被拒绝的远端工具名
 * @author Joker.X
 */
internal data class McpToolRegistrationResult(
    val registeredNames: List<String> = emptyList(),
    val conflicts: List<String> = emptyList(),
)

/**
 * 远端工具参数 Schema 的收敛规则。
 *
 * 注册表要求参数为对象形态；远端声明不是对象 Schema 时回落为空对象 Schema，
 * 使工具仍可发布，而不是因为服务端 Schema 写法差异被拒。
 *
 * @author Joker.X
 */
internal object McpToolRegistrarSupport {

    /**
     * 收敛参数 Schema。
     *
     * @param schema 远端声明的参数 Schema
     * @return 对象形态的参数 Schema
     * @author Joker.X
     */
    fun normalizedSchema(schema: JsonObject): JsonObject {
        val type = (schema["type"] as? kotlinx.serialization.json.JsonPrimitive)?.content
        if (type == OBJECT_TYPE) return schema
        // 声明了 properties 但省略 type 时按对象补齐，保持属性约束不丢失。
        if (schema.containsKey("properties")) {
            return buildJsonObject {
                put("type", OBJECT_TYPE)
                schema.forEach { (key, value) -> put(key, value) }
            }
        }
        return buildJsonObject {
            put("type", OBJECT_TYPE)
            put("properties", buildJsonObject { })
        }
    }

    /** 对象 Schema 类型名。 */
    private const val OBJECT_TYPE = "object"
}
