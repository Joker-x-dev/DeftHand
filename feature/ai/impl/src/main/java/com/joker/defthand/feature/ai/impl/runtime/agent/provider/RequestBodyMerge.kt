package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomBody
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * 自定义请求体字段合并。
 *
 * 用户声明的字段递归并入最终请求 JSON：同名对象逐字段递归合并，其余情况由用户声明整体覆盖，
 * 使服务商扩展参数无需改动协议实现。
 *
 * @author Joker.X
 */
internal object RequestBodyMerge {

    /**
     * 把自定义请求体字段合并到请求构建器。
     *
     * @param target 请求构建器
     * @param customBody 用户声明的请求体字段
     * @author Joker.X
     */
    fun mergeCustomBody(target: MutableMap<String, JsonElement>, customBody: List<ProviderCustomBody>) {
        customBody.forEach { body ->
            mergeElement(target, body.key, body.value)
        }
    }

    /**
     * 合并单个字段。
     *
     * @param target 目标键值容器
     * @param key 字段名
     * @param value 字段值
     * @author Joker.X
     */
    private fun mergeElement(
        target: MutableMap<String, JsonElement>,
        key: String,
        value: JsonElement,
    ) {
        val existing = target[key] as? JsonObject
        if (value !is JsonObject || existing == null) {
            target[key] = value
            return
        }
        val merged = existing.toMutableMap()
        value.forEach { (childKey, childValue) -> mergeElement(merged, childKey, childValue) }
        target[key] = JsonObject(merged)
    }
}
