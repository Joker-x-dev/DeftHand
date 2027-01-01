package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import kotlinx.serialization.json.JsonObject

/**
 * 为虚拟工具构造测试条目。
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
    name: String,
    description: String,
    properties: Map<String, JsonObject> = emptyMap(),
    required: List<String> = emptyList(),
    parameters: JsonObject? = null,
): AgentToolDescriptor = AgentToolDescriptor(
    name = name,
    description = description,
    schema = AgentToolSchema.function(
        name = name,
        description = description,
        parameters = parameters ?: AgentToolSchema.parameters(properties, required),
    ),
)
