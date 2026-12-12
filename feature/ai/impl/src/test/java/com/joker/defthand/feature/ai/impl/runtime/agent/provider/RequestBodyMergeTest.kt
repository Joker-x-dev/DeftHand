package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomBody
import kotlin.test.assertEquals
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Test

/**
 * 自定义请求体合并测试。
 *
 * 服务商扩展参数依赖该合并规则，递归覆盖行为错误会让用户自定义参数静默失效。
 *
 * @author Joker.X
 */
class RequestBodyMergeTest {

    /** 新字段直接写入。 */
    @Test
    fun `新字段直接写入`() {
        val target = mutableMapOf<String, JsonElement>()
        RequestBodyMerge.mergeCustomBody(target, listOf(ProviderCustomBody("top_k", JsonPrimitive(40))))
        assertEquals(JsonPrimitive(40), target["top_k"])
    }

    /** 同名对象递归合并而非整体替换。 */
    @Test
    fun `同名对象递归合并`() {
        val target = mutableMapOf<String, JsonElement>(
            "reasoning" to buildJsonObject {
                put("effort", "high")
                put("summary", "auto")
            },
        )
        RequestBodyMerge.mergeCustomBody(
            target,
            listOf(
                ProviderCustomBody(
                    "reasoning",
                    buildJsonObject {
                        put("effort", "low")
                        put("budget", 1024)
                    },
                ),
            ),
        )
        val merged = target["reasoning"] as JsonObject
        assertEquals(JsonPrimitive("low"), merged["effort"])
        assertEquals(JsonPrimitive("auto"), merged["summary"])
        assertEquals(JsonPrimitive(1024), merged["budget"])
    }

    /** 数组字段由用户声明整体覆盖。 */
    @Test
    fun `数组字段整体覆盖`() {
        val target = mutableMapOf<String, JsonElement>(
            "stop" to buildJsonArray { add(JsonPrimitive("默认")) },
        )
        val custom = buildJsonArray { add(JsonPrimitive("自定义")) }
        RequestBodyMerge.mergeCustomBody(target, listOf(ProviderCustomBody("stop", custom)))
        assertEquals(1, target.size)
        assertEquals(JsonArray(listOf(JsonPrimitive("自定义"))), target["stop"])
    }
}
