package com.joker.defthand.feature.ai.impl.runtime.agent.loop

import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import com.joker.defthand.feature.ai.impl.model.BuiltinTool
import com.joker.defthand.feature.ai.impl.model.ModelToolGroup
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * 将同类内置动作投影为模型函数，执行层仍使用原动作标识。
 * @param source 当轮工具目录
 * @param combine 是否合并完整目录
 */
internal class ModelToolProjection(source: List<AgentToolDescriptor>, combine: Boolean = true) {
    /** 入口、动作及参数别名到原参数的映射。 */
    private val routes = mutableMapOf<String, Map<String, Map<String, String>>>()

    /** 各入口下动作的必填参数别名。 */
    private val requiredFields = mutableMapOf<String, Set<String>>()

    /** 模型可见的目录，保留扩展工具及未参与合并的条目。 */
    val descriptors: List<AgentToolDescriptor> = if (!combine) source else buildList {
        val unique = source.groupBy { it.name }
        val replacements = mutableMapOf<String, AgentToolDescriptor>()
        for (group in ModelToolGroup.entries) {
            val name = group.id
            val tools = group.actions
            // 同名扩展或重复动作无法安全区分，保留原始定义。
            if (name in unique) continue
            val members = tools.mapNotNull { unique[it.id]?.singleOrNull() }
                .filter { it.enabled && !it.external && it.schema != null }
            if (members.isEmpty()) continue
            val entry = merge(name, members) ?: continue
            members.forEach { replacements[it.name] = entry }
        }
        val emitted = mutableSetOf<String>()
        for (item in source) {
            val entry = replacements[item.name]
            if (entry == null) add(item) else if (emitted.add(entry.name)) add(entry)
        }
    }

    /**
     * 生成平铺参数，避免依赖端侧模型对嵌套联合类型的支持。
     * @param name 入口名
     * @param members 已启用的动作
     * @return 可发布的函数，无法无损映射时返回空
     */
    private fun merge(name: String, members: List<AgentToolDescriptor>): AgentToolDescriptor? {
        val domain = ModelToolGroup.byId.getValue(name)
        val selector = domain.discriminator
        val choices = members.map { domain.selectorById.getValue(it.name) }
        val fields = linkedMapOf(selector to AgentToolSchema.enumString("选择操作", *choices.toTypedArray()))
        val mapping = linkedMapOf<String, Map<String, String>>()
        val descriptions = members.map { member ->
            val function = member.schema?.get("function") as? JsonObject ?: return null
            val params = function["parameters"] as? JsonObject ?: return null
            val properties = params["properties"] as? JsonObject ?: return null
            val aliases = linkedMapOf<String, String>()
            for ((key, value) in properties) {
                val field = value as? JsonObject ?: return null
                // 同名异义参数分别保留约束，禁止覆盖动作选择器。
                val alias = when {
                    member.name == BuiltinTool.APP_STATE_CONTROL.id && key == selector -> "app_action"
                    key == selector -> "${domain.selectorById.getValue(member.name)}_$key"
                    key in fields && (fields.getValue(key) - "description") != (field - "description") -> "${member.name}_$key"
                    else -> key
                }
                if (alias in aliases || (alias != key && alias in fields)) return null
                // 小时、分钟等同约束参数只保留一份定义，文案差异不改变协议名。
                fields.getOrPut(alias) { field }
                aliases[alias] = key
            }
            mapping[member.name] = aliases
            val required = (params["required"] as? JsonArray).orEmpty().map { (it as JsonPrimitive).content }
            requiredFields[member.name] = aliases.filterValues { it in required }.keys
            val args = aliases.entries.joinToString(",") { (alias, key) -> if (key in required) alias else "$alias?" }
            "${domain.selectorById.getValue(member.name)}=${BuiltinTool.byId.getValue(member.name).title}($args)"
        }
        routes[name] = mapping
        val description = descriptions.joinToString("；", "${domain.title}，$selector 选一项，仅传对应参数，? 表示可选。")
        return AgentToolDescriptor(
            name = name,
            description = description,
            sensitive = members.any { it.sensitive },
            schema = AgentToolSchema.function(name, description, fields, listOf(selector)),
            group = members.first().group,
        )
    }

    /**
     * 将历史动作名转换为当轮可加载入口，未授权动作不能借助父入口加载。
     * @param name 请求的名称
     * @return 当轮入口名
     */
    fun entryFor(name: String): String = routes.entries.firstOrNull { name in it.value }?.key ?: name

    /**
     * 只还原属于当前入口的动作，非法选择保留未注册入口名，由执行层拒绝。
     * @param call 模型原始请求
     * @return 原子动作请求或未解析请求
     */
    fun resolve(call: ToolCall): ToolCall {
        val actions = routes[call.name] ?: return call
        val args = runCatching { Json.parseToJsonElement(call.argumentsJson) as? JsonObject }.getOrNull() ?: return call
        val domain = ModelToolGroup.byId.getValue(call.name)
        val selector = domain.discriminator
        val value = (args[selector] as? JsonPrimitive)?.content
        val operation = if (value != null) domain.selectors[value]?.id else (args["operation"] as? JsonPrimitive)?.content
        if (operation == null) return call
        val aliases = actions[operation] ?: return call
        val supplied = args - if (value != null) selector else "operation"
        // 历史会话中的旧参数仍可解析，新旧参数并存时拒绝歧义调用。
        val values = if (operation == BuiltinTool.APP_STATE_CONTROL.id && "app_state_action" in supplied) {
            if ("app_action" in supplied) return call
            supplied.mapKeys { if (it.key == "app_state_action") "app_action" else it.key }
        } else supplied
        if (!aliases.keys.containsAll(values.keys) || !values.keys.containsAll(requiredFields.getValue(operation))) return call
        return call.copy(name = operation, argumentsJson = JsonObject(values.mapKeys { aliases.getValue(it.key) }).toString())
    }
}
