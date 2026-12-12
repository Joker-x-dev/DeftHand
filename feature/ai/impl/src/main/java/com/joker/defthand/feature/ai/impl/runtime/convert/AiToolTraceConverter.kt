
package com.joker.defthand.feature.ai.impl.runtime.convert

import com.joker.defthand.feature.ai.impl.model.AiToolActivity
import com.joker.defthand.feature.record.api.model.RecordMacro
import com.joker.defthand.feature.record.api.model.RecordStep
import com.joker.defthand.feature.record.api.model.RecordStepType
import com.joker.defthand.feature.rule.api.model.RawSubscription
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonObject

/**
 * 把 Agent 工具轨迹转换为录制或 gkd 规则。
 *
 * 只消费工具真实参数与结果；无法确定坐标或无选择器的步骤会跳过并返回原因。
 *
 * @author Joker.X
 */
internal object AiToolTraceConverter {

    /** 解析结果。 */
    data class Result<T>(val value: T?, val skipped: List<String>)

    /**
     * 转换为录制宏。
     *
     * @param task 用户任务
     * @param tools 工具活动
     * @return 录制结果
     * @author Joker.X
     */
    fun toMacro(task: String, tools: List<AiToolActivity>): Result<RecordMacro> {
        val steps = mutableListOf<RecordStep>()
        val skipped = mutableListOf<String>()
        var lastX = 0f
        var lastY = 0f
        tools.filter { it.success == true }.forEachIndexed { index, tool ->
            val args = args(tool)
            val result = result(tool)
            when (tool.toolName) {
                "tap", "tap_area" -> {
                    if (args.string("coordinate_space") == "normalized") {
                        skipped += "第 " + (index + 1) + " 步是归一化坐标，无法可靠转存"
                        return@forEachIndexed
                    }
                    val x = args.float("x")
                    val y = args.float("y")
                    if (x == null || y == null) {
                        skipped += "第 " + (index + 1) + " 步缺少点击坐标"
                        return@forEachIndexed
                    }
                    lastX = x
                    lastY = y
                    steps += RecordStep(RecordStepType.CLICK, x, y, delayMs = delay(steps.size))
                }

                "tap_element" -> {
                    val x = result.float("x") ?: return@forEachIndexed
                    val y = result.float("y") ?: return@forEachIndexed
                    lastX = x
                    lastY = y
                    steps += RecordStep(RecordStepType.CLICK, x, y, delayMs = delay(steps.size))
                }

                "type_text" -> {
                    val text = args.string("text").orEmpty()
                    steps += RecordStep(
                        RecordStepType.INPUT,
                        lastX,
                        lastY,
                        delayMs = delay(steps.size),
                        text = text,
                    )
                }

                "swipe" -> {
                    val x1 = args.float("x1") ?: return@forEachIndexed
                    val y1 = args.float("y1") ?: return@forEachIndexed
                    val x2 = args.float("x2") ?: return@forEachIndexed
                    val y2 = args.float("y2") ?: return@forEachIndexed
                    steps += RecordStep(RecordStepType.SWIPE, x1, y1, x2, y2, delayMs = delay(steps.size))
                }

                "press_key" -> if (args.string("key")?.uppercase() == "BACK") {
                    steps += RecordStep(RecordStepType.BACK, 0f, 0f, delayMs = delay(steps.size))
                }
            }
        }
        if (steps.isEmpty()) return Result(null, skipped.ifEmpty { listOf("没有可转换的屏幕操作") })
        return Result(
            RecordMacro(
                id = "",
                name = task.take(20).ifBlank { "AI 录制" },
                categoryId = "all",
                steps = steps,
            ),
            skipped,
        )
    }

    /**
     * 转换为 gkd 规则。
     *
     * @param task 用户任务
     * @param tools 工具活动
     * @return 订阅结果
     * @author Joker.X
     */
    fun toRule(task: String, tools: List<AiToolActivity>): Result<RawSubscription> {
        val rules = mutableListOf<RawSubscription.RawAppRule>()
        val skipped = mutableListOf<String>()
        val appId = tools.firstNotNullOfOrNull { tool ->
            result(tool).string("package_name")?.takeIf { it.isNotBlank() }
        }.orEmpty()
        var prev: Int? = null
        var key = 0
        tools.filter { it.success == true }.forEachIndexed { index, tool ->
            val result = result(tool)
            when (tool.toolName) {
                "tap_element" -> {
                    val label = result.string("label").orEmpty()
                    if (label.isBlank()) {
                        skipped += "第 " + (index + 1) + " 步无法生成选择器"
                        return@forEachIndexed
                    }
                    rules += RawSubscription.RawAppRule(
                        key = key,
                        matches = listOf("[text=" + quote(label) + "]"),
                        action = "click",
                        preKeys = prev?.let { listOf(it) },
                    )
                    prev = key
                    key++
                }

                "press_key" -> if (args(tool).string("key")?.uppercase() == "BACK") {
                    rules += RawSubscription.RawAppRule(
                        key = key,
                        action = "back",
                        preKeys = prev?.let { listOf(it) },
                    )
                    prev = key
                    key++
                }
            }
        }
        if (rules.isEmpty()) return Result(null, skipped.ifEmpty { listOf("没有可转换为规则的操作") })
        return Result(
            RawSubscription(
                id = System.currentTimeMillis(),
                name = "AI：" + task.take(30),
                version = 1,
                apps = listOf(
                    RawSubscription.RawApp(
                        id = appId,
                        name = null,
                        groups = listOf(
                            RawSubscription.RawAppGroup(key = 1, name = task.take(30), rules = rules),
                        ),
                    ),
                ),
            ),
            skipped,
        )
    }

    private fun args(tool: AiToolActivity): JsonObject =
        runCatching { Json.parseToJsonElement(tool.argsPreview).jsonObject }
            .getOrDefault(JsonObject(emptyMap()))

    private fun result(tool: AiToolActivity): JsonObject =
        runCatching { Json.parseToJsonElement(tool.rawResult).jsonObject }
            .getOrDefault(JsonObject(emptyMap()))

    private fun delay(index: Int): Long = if (index == 0) 0L else 300L

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.float(key: String): Float? =
        (this[key] as? JsonPrimitive)?.floatOrNull

    private fun quote(value: String): String = "\"" + value.replace("\"", "\\\"") + "\""
}
