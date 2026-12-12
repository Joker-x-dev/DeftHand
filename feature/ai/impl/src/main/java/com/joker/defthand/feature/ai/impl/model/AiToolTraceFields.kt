package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.impl.model.AiTraceJson.parseObject
import com.joker.defthand.feature.ai.impl.model.AiTraceJson.safeHost
import com.joker.defthand.feature.ai.impl.model.AiTraceJson.str
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

/**
 * 工具轨迹详情字段的中文化。
 *
 * 参数与结果各自输出「中文键名 + 中文值」的字段行：地址只展示域名，正文只展示长度，
 * 机器字段（观察编号、时间戳、坐标空间、错误码）不进入结构化字段，只保留在原始数据折叠区。
 *
 * @author Joker.X
 */
internal object AiToolTraceFields {

    /** 参数字段展示顺序。 */
    private val PARAM_ORDER = listOf(
        "action",
        "query",
        "url",
        "uri",
        "package_name",
        "app_name",
        "text",
        "index",
        "x",
        "y",
        "x1",
        "y1",
        "x2",
        "y2",
        "direction",
        "amount",
        "button",
        "duration_ms",
        "include_screenshot",
        "include_ui_tree",
        "submit",
        "mode",
        "path",
        "content",
    )

    /** 结果字段展示顺序。 */
    private val RESULT_ORDER = listOf(
        "datetime",
        "timezone",
        "weekday",
        "location",
        "host",
        "title",
        "http_status",
        "package_name",
        "node_count",
        "ui_tree_status",
        "count",
        "results",
        "items",
        "matches",
        "apps",
        "entries",
        "bytes_read",
        "status",
    )

    /**
     * 参数的中文字段列表。
     *
     * @param toolName 工具名
     * @param argumentsJson 工具参数
     * @param appLabel 包名到应用名的解析器
     * @return 中文键值对
     * @author Joker.X
     */
    fun parameterFields(
        toolName: String,
        argumentsJson: String?,
        appLabel: (String) -> String? = { null },
    ): List<TraceField> {
        val arguments = parseObject(argumentsJson) ?: return emptyList()
        val fields = mutableListOf<TraceField>()
        PARAM_ORDER.forEach { key ->
            if (fields.size >= MAX_FIELDS) return@forEach
            val element = arguments[key] ?: return@forEach
            val label = AiTraceFieldFormatter.fieldLabel(key) ?: return@forEach
            val value = parameterValue(toolName = toolName, key = key, element = element, appLabel = appLabel)
                ?: return@forEach
            fields += TraceField(key = label, value = value)
        }
        // 未命中优先顺序的字段按原始顺序补充，仍未翻译的键不展示。
        arguments.forEach { (key, element) ->
            if (fields.size >= MAX_FIELDS) return@forEach
            if (key in PARAM_ORDER) return@forEach
            val label = AiTraceFieldFormatter.fieldLabel(key) ?: return@forEach
            val value = AiTraceFieldFormatter.formatValue(key, element) ?: return@forEach
            fields += TraceField(key = label, value = value)
        }
        return fields.distinctBy { field -> field.key }
    }

    /**
     * 结果的中文字段列表。
     *
     * @param toolName 工具名
     * @param resultJson 工具结果
     * @param success 是否成功
     * @param elapsedMs 工具耗时
     * @param appLabel 包名到应用名的解析器
     * @return 中文键值对
     * @author Joker.X
     */
    fun resultFields(
        toolName: String,
        resultJson: String?,
        success: Boolean?,
        elapsedMs: Long? = null,
        appLabel: (String) -> String? = { null },
    ): List<TraceField> {
        val result = parseObject(resultJson)
        val fields = mutableListOf<TraceField>()
        // 浏览器失败也保留地址，用户才能判断是哪次导航超时。
        if (toolName == "browser_use" && result != null) {
            addIfPresent(fields, "地址", result.str("host") ?: safeHost(result.str("url")))
            addIfPresent(fields, "标题", result.str("title")?.let { "《" + it + "》" })
        }
        if (success == false) {
            AiToolTraceFormatter.failureReason(resultJson)?.let { reason ->
                fields += TraceField(key = "结果", value = reason)
            }
        } else if (result != null) {
            if (toolName == "browser_use") {
                addIfPresent(fields, "状态", result.str("status")?.let(AiTraceFieldFormatter::translateStatus))
            }
            RESULT_ORDER.forEach { key ->
                if (fields.size >= MAX_FIELDS) return@forEach
                val element = result[key] ?: return@forEach
                val label = AiTraceFieldFormatter.fieldLabel(key) ?: return@forEach
                val value = resultValue(key = key, element = element, appLabel = appLabel)
                    ?: return@forEach
                fields += TraceField(key = label, value = value)
            }
        }
        AiTraceFieldFormatter.formatElapsedLong(elapsedMs)?.let { duration ->
            fields += TraceField(key = "耗时", value = duration)
        }
        return fields.distinctBy { field -> field.key }.take(MAX_FIELDS + 1)
    }

    /**
     * 参数字段值本地化。
     *
     * @param toolName 工具名
     * @param key 原始键名
     * @param element 原始值
     * @param appLabel 包名到应用名的解析器
     * @return 展示文本
     * @author Joker.X
     */
    private fun parameterValue(
        toolName: String,
        key: String,
        element: JsonElement,
        appLabel: (String) -> String?,
    ): String? = when (key) {
        // 地址只展示域名，避免把带查询串的完整 URL 铺进详情。
        "url", "uri" -> safeHost(element.contentOrEmpty())
        // 输入与剪贴板正文可能是密码，只展示长度。
        "text" -> element.contentOrEmpty().length.toString() + " 字符"
        "app_name" -> element.contentOrEmpty().takeIf { it.isNotBlank() }
        "package_name" -> appLabel(element.contentOrEmpty())
        else -> AiTraceFieldFormatter.formatValue(key, element)
    }

    /**
     * 结果字段值本地化。
     *
     * @param key 原始键名
     * @param element 原始值
     * @param appLabel 包名到应用名的解析器
     * @return 展示文本
     * @author Joker.X
     */
    private fun resultValue(
        key: String,
        element: JsonElement,
        appLabel: (String) -> String?,
    ): String? = when (key) {
        "package_name" -> appLabel(element.contentOrEmpty())
        "status" -> AiTraceFieldFormatter.translateStatus(element.contentOrEmpty())
        else -> AiTraceFieldFormatter.formatValue(key, element)
    }

    /**
     * 元素文本。
     *
     * @return 展示文本
     * @author Joker.X
     */
    private fun JsonElement.contentOrEmpty(): String = (this as? JsonPrimitive)?.content.orEmpty()

    /**
     * 新增非空字段。
     *
     * @param fields 目标列表
     * @param key 中文键名
     * @param value 值
     * @author Joker.X
     */
    private fun addIfPresent(fields: MutableList<TraceField>, key: String, value: String?) {
        if (!value.isNullOrBlank()) fields += TraceField(key = key, value = value)
    }

    /** 详情页最多展示的字段数。 */
    private const val MAX_FIELDS = 6
}
