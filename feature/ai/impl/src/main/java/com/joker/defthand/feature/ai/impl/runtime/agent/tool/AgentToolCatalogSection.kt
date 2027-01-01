package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.impl.model.BuiltinTool
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import kotlinx.serialization.json.JsonObject

/**
 * 工具目录分区契约。
 *
 * 每个分区声明一个 [AgentToolCategory] 下的工具条目及其 JSON Schema，目录组装按分区汇总，
 * 新增工具类别时只增加分区实现并登记到组装入口，不在组装入口写按工具名的分支。
 *
 * 分区只负责声明条目本身：权限等级由需求注册表提供，禁用开关与设备能力过滤由
 * [DefaultAgentToolCatalog] 统一裁决。分区可以读取 [AgentToolCapabilities] 收窄自身 Schema，
 * 例如缺少 Root 权限时移除只能在特权身份下使用的枚举值。
 *
 * @author Joker.X
 */
internal interface AgentToolCatalogSection {

    /** 分区所属类别。 */
    val category: AgentToolCategory

    /**
     * 列出分区内的工具条目。
     *
     * @param options 目录开关，分区据此决定分组是否参与发布
     * @param capabilities 当前设备能力快照，分区据此收窄自身 Schema
     * @return 工具条目列表，顺序即发布顺序
     * @author Joker.X
     */
    fun descriptors(
        options: AgentToolCatalogOptions,
        capabilities: AgentToolCapabilities,
    ): List<AgentToolDescriptor>
}

/**
 * 构造工具条目。
 *
 * Schema 统一由 [AgentToolSchema] 产出，保证每个条目都是 OpenAI function 形态，
 * 分区只提供名称、面向模型的说明与参数声明。
 *
 * @param name 工具名，必须与需求注册表登记名一致
 * @param description 面向模型的用途说明
 * @param properties 参数名到参数 Schema 的映射
 * @param required 必填参数名列表
 * @param parameters 完整的参数 Schema；提供时优先于 properties 与 required，用于声明 oneOf 等组合约束
 * @return 工具条目
 * @author Joker.X
 */
internal fun agentToolDescriptor(
    name: BuiltinTool,
    description: String,
    properties: Map<String, JsonObject> = emptyMap(),
    required: List<String> = emptyList(),
    parameters: JsonObject? = null,
): AgentToolDescriptor = AgentToolDescriptor(
    name = name.id,
    description = description,
    schema = AgentToolSchema.function(
        name = name.id,
        description = description,
        parameters = parameters ?: AgentToolSchema.parameters(properties, required),
    ),
)
