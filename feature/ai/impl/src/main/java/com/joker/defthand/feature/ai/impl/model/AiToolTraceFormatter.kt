package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.impl.model.AiTraceJson.bool
import com.joker.defthand.feature.ai.impl.model.AiTraceJson.countOf
import com.joker.defthand.feature.ai.impl.model.AiTraceJson.int
import com.joker.defthand.feature.ai.impl.model.AiTraceJson.longValue
import com.joker.defthand.feature.ai.impl.model.AiTraceJson.parseObject
import com.joker.defthand.feature.ai.impl.model.AiTraceJson.displayHost
import com.joker.defthand.feature.ai.impl.model.AiTraceJson.safeHost
import com.joker.defthand.feature.ai.impl.model.AiTraceJson.schemeOf
import com.joker.defthand.feature.ai.impl.model.AiTraceJson.str
import java.util.Locale
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * 工具轨迹的中文化格式化。
 *
 * 把工具名与参数转换为「中文动作 + 关键参数/结果摘要」：列表与步骤行都从这里取文案，
 * 未知工具统一回落「执行操作」，机器字段名与错误码不直接进入界面。
 *
 * @author Joker.X
 */
internal object AiToolTraceFormatter {

    /**
     * 工具动作标题。
     *
     * @param toolName 工具名
     * @param argumentsJson 工具参数，浏览器等工具据此细分动作
     * @return 中文动作
     * @author Joker.X
     */
    fun actionLabel(toolName: String, argumentsJson: String? = null): String = when (toolName) {
        "browser_use" -> AiTraceLabels.browserAction(parseObject(argumentsJson)?.str("action"))
        "generate_image" -> {
            val args = parseObject(argumentsJson)
            val refs = (args?.get("reference_images") as? JsonArray)?.size ?: 0
            if (refs > 0) "编辑图片" else "生成图片"
        }
        "fetch_url" -> if (parseObject(argumentsJson)?.get("document_id") != null) {
            "继续读取网页"
        } else {
            "读取网页"
        }

        "type_text" -> typeTextLabel(parseObject(argumentsJson))
        else -> AiTraceLabels.actionLabel(toolName)
    }

    /**
     * 时间线行标题：中文动作，带关键参数时追加「· 参数摘要」。
     *
     * @param toolName 工具名
     * @param argumentsJson 工具参数
     * @param appLabel 包名到应用名的解析器
     * @return 行标题
     * @author Joker.X
     */
    fun rowTitle(
        toolName: String,
        argumentsJson: String?,
        appLabel: (String) -> String? = { null },
    ): String {
        val action = actionLabel(toolName, argumentsJson)
        val params = argumentSummary(toolName, argumentsJson, appLabel)
        return if (params.isNullOrBlank()) action else action + " · " + params
    }

    /**
     * 运行中副标题：只取有意义的参数。
     *
     * @param toolName 工具名
     * @param argumentsJson 工具参数
     * @param appLabel 包名到应用名的解析器
     * @return 副标题，没有可展示参数时为 null
     * @author Joker.X
     */
    fun argumentSummary(
        toolName: String,
        argumentsJson: String?,
        appLabel: (String) -> String? = { null },
    ): String? {
        val arguments = parseObject(argumentsJson) ?: return null
        return when (toolName) {
            "browser_use", "fetch_url" -> displayHost(arguments.str("url"))
            "generate_image" -> {
                val count = arguments.int("count")?.coerceIn(1, 4) ?: 1
                val ratio = arguments.str("aspect_ratio")?.takeIf { it.isNotBlank() }
                listOfNotNull(count.toString() + " 张", ratio).joinToString(" · ")
            }
            "open_uri" -> arguments.str("uri")?.let { uri ->
                listOfNotNull(schemeOf(uri), safeHost(uri)).joinToString(" · ").takeIf { it.isNotBlank() }
            }

            "web_search", "search_apps" -> arguments.str("query")
                ?.let { AiTraceFieldFormatter.truncate(it, MAX_QUERY_CHARS) }
                ?.takeIf { it.isNotBlank() }

            "type_text" -> arguments.str("text")?.length?.let { chars ->
                if (chars == 0) null else chars.toString() + " 字符"
            }

            "set_clipboard" -> arguments.str("text")?.length?.let { chars -> chars.toString() + " 字符" }
            "tap", "long_press" -> pointSummary(arguments)
            "tap_area" -> arguments.str("x1")?.let { x1 ->
                "(" + x1 + ", " + arguments.str("y1") + ") → (" +
                    arguments.str("x2") + ", " + arguments.str("y2") + ")"
            }

            "tap_element", "long_press_element" -> arguments.int("index")?.let { "元素 #" + it }
            "scroll" -> listOfNotNull(
                AiTraceFieldFormatter.translateDirection(arguments.str("direction")),
                amountLabel(arguments.str("amount")),
            ).joinToString(" · ").takeIf { it.isNotBlank() }

            "scroll_element" -> listOfNotNull(
                arguments.int("index")?.let { "元素 #" + it },
                AiTraceFieldFormatter.translateDirection(arguments.str("direction")),
            ).joinToString(" · ").takeIf { it.isNotBlank() }

            "press_key" -> AiTraceFieldFormatter.translateKeyButton(arguments.str("button"))
            "wait" -> AiTraceFieldFormatter.formatDuration(arguments.longValue("duration_ms") ?: 1_000L)
            "launch_app" -> resolveApp(arguments, appLabel)
            "observe_screen" -> listOfNotNull(
                if (arguments.bool("include_screenshot") == true) "含截图" else null,
                if (arguments.bool("include_ui_tree") == true) "含界面树" else null,
            ).joinToString(" · ").takeIf { it.isNotBlank() }

            "set_alarm", "set_timer" -> arguments.str("label")?.let { "「" + it + "」" }
            "set_volume" -> arguments.int("level")?.let { "音量 " + it }
            "set_brightness" -> arguments.int("level")?.let { "亮度 " + it }
            "get_setting", "set_setting" -> arguments.str("key")?.let(::settingLabel)
            else -> null
        }
    }

    /**
     * 完成后的副标题。
     *
     * @param toolName 工具名
     * @param argumentsJson 工具参数
     * @param resultJson 工具结果
     * @param success 是否成功，未知时为 null
     * @param elapsedMs 工具耗时
     * @param appLabel 包名到应用名的解析器
     * @return 副标题，没有可展示结论时为 null
     * @author Joker.X
     */
    fun resultSummary(
        toolName: String,
        argumentsJson: String?,
        resultJson: String?,
        success: Boolean?,
        elapsedMs: Long? = null,
        appLabel: (String) -> String? = { null },
    ): String? {
        if (success == false) return failureSummary(resultJson = resultJson, elapsedMs = elapsedMs)
        val result = parseObject(resultJson)
        return when (toolName) {
            "browser_use" -> browserSummary(result)?.let { summary ->
                // 导航成功时补一个中文完成态，和 Eta 的副标题一致。
                if (result?.str("action")?.lowercase(Locale.US) == "navigate") {
                    "已打开 · " + summary
                } else {
                    summary
                }
            } ?: argumentSummary(toolName, argumentsJson, appLabel)

            "observe_screen" -> result?.str("package_name")
                ?.let(appLabel)
                ?.let { "当前应用：" + it }
                ?: "已获取当前界面"

            "get_current_context" -> contextSummary(result)

            "web_search" -> result?.countOf("results")?.let { count ->
                if (count == 0) "未找到相关结果" else "找到 " + count + " 条搜索结果"
            }

            "fetch_url" -> result?.str("title")?.let { "《" + it + "》" }
                ?: result?.int("text_chars")?.let { "已读 " + it + " 字" }

            "launch_app" -> listOfNotNull(
                "已打开",
                result?.str("app_name") ?: result?.str("package_name")?.let(appLabel),
            ).joinToString(" · ")

            "search_apps" -> result?.countOf("apps")?.let { count ->
                if (count == 0) "未找到匹配应用" else "找到 " + count + " 个应用"
            }

            "tap", "tap_element", "tap_area" -> "已点击"
            "long_press", "long_press_element" -> "已长按"
            "swipe" -> "已滑动"
            "scroll", "scroll_element" -> "已滚动"
            "type_text", "set_clipboard" -> "已输入文本"
            "press_key" -> "已按键"
            "wait", "wait_for_text", "wait_for_package" -> "等待完成"
            "read_file", "stat_file" -> "已读取文件"
            "write_file", "edit_file" -> "已写入文件"
            "list_directory" -> result?.countOf("entries")?.let { "共 " + it + " 项" }
            "glob_files", "grep_files" -> result?.countOf("matches")?.let { "找到 " + it + " 处匹配" }
            "recent_notifications" -> result?.countOf("items")?.let { "共 " + it + " 条通知" }
            "device_status", "network_info", "get_display_state", "get_device_state" -> "已读取系统状态"
            "read_image" -> "已查看图片"
            "present_to_user" -> "已呈现到主屏"
            else -> null
        }
    }

    /**
     * 失败副标题：中文原因 + 耗时。
     *
     * @param resultJson 工具结果
     * @param elapsedMs 工具耗时
     * @return 中文失败短语
     * @author Joker.X
     */
    fun failureSummary(resultJson: String?, elapsedMs: Long?): String? {
        val reason = failureReason(resultJson) ?: return null
        val duration = AiTraceFieldFormatter.formatDuration(elapsedMs)
        return if (duration == null) reason else reason + "（" + duration + "）"
    }

    /**
     * 提取失败原因的中文短语。
     *
     * @param resultJson 工具结果
     * @return 中文原因
     * @author Joker.X
     */
    fun failureReason(resultJson: String?): String? {
        val result = parseObject(resultJson) ?: return null
        AiTraceFieldFormatter.translateFailure(result.str("code"))?.let { return it }
        val message = result.str("message")
        return message?.takeIf(AiTraceJson::containsChinese)
            ?: message?.let { AiTraceFieldFormatter.truncate(it, MAX_MESSAGE_CHARS) }
            ?: "操作失败"
    }

    /**
     * 浏览器结果摘要：域名与页面标题。
     *
     * @param result 浏览器结果
     * @return 摘要
     * @author Joker.X
     */
    private fun browserSummary(result: JsonObject?): String? {
        if (result == null) return null
        val host = result.str("host") ?: safeHost(result.str("url"))
        val title = result.str("title")
        return when {
            host != null && title != null -> host + " ·《" + title + "》"
            host != null -> host
            title != null -> "《" + title + "》"
            else -> null
        }
    }

    /**
     * 时间与位置摘要。
     *
     * @param result 上下文结果
     * @return 时间与位置摘要
     * @author Joker.X
     */
    private fun contextSummary(result: JsonObject?): String? {
        val time = result?.str("datetime")?.let(AiTraceFieldFormatter::formatDateTime)
        val location = (result?.get("location") as? JsonObject)
            ?.let(AiTraceFieldFormatter::formatLocation)
            ?.let { text -> "位置" + text }
        return listOfNotNull(time, location).joinToString(" · ").takeIf { it.isNotBlank() }
    }

    /**
     * 坐标摘要。
     *
     * @param arguments 参数对象
     * @return (x, y)
     * @author Joker.X
     */
    private fun pointSummary(arguments: JsonObject): String? {
        val x = arguments.str("x") ?: arguments.int("x")?.toString() ?: return null
        val y = arguments.str("y") ?: arguments.int("y")?.toString() ?: return null
        return "(" + x + ", " + y + ")"
    }

    /**
     * 应用名解析。
     *
     * @param arguments 参数对象
     * @param appLabel 包名到应用名的解析器
     * @return 应用名
     * @author Joker.X
     */
    private fun resolveApp(arguments: JsonObject, appLabel: (String) -> String?): String? {
        arguments.str("app_name")?.takeIf { it.isNotBlank() }?.let { return it }
        val packageName = arguments.str("package_name") ?: return null
        return appLabel(packageName)
    }

    /**
     * 文本输入动作。
     *
     * @param arguments 参数对象
     * @return 中文动作
     * @author Joker.X
     */
    private fun typeTextLabel(arguments: JsonObject?): String {
        if (arguments == null || !arguments.containsKey("text")) return "输入文本"
        val content = (arguments["text"] as? JsonPrimitive)?.content.orEmpty()
        return when {
            content.isEmpty() -> "清空文本"
            arguments.str("mode") == "append" -> "追加文本"
            else -> "输入文本"
        }
    }

    /**
     * 系统设置键名文案。
     *
     * @param key 设置键名
     * @return 中文键名，未收录时为 null
     * @author Joker.X
     */
    private fun settingLabel(key: String): String? = when (key.trim().lowercase(Locale.US)) {
        "screen_brightness" -> "屏幕亮度"
        "screen_off_timeout" -> "息屏时间"
        "volume", "volume_ring", "volume_music" -> "音量"
        "wifi", "wifi_enabled" -> "Wi-Fi"
        "bluetooth", "bluetooth_enabled" -> "蓝牙"
        "airplane_mode", "airplane_mode_on" -> "飞行模式"
        "auto_rotate", "accelerometer_rotation" -> "自动旋转"
        else -> null
    }

    /**
     * 滚动幅度文案。
     *
     * @param raw 幅度
     * @return 中文幅度
     * @author Joker.X
     */
    private fun amountLabel(raw: String?): String? = when (raw?.lowercase(Locale.US)) {
        "page" -> "整页"
        "small" -> "小幅"
        else -> null
    }

    /**
     * 把毫秒耗时格式化为列表用时长。
     *
     * @param ms 毫秒
     * @return 4.4 秒 / 25 秒
     * @author Joker.X
     */
    fun formatDuration(ms: Long?): String? = AiTraceFieldFormatter.formatDuration(ms)

    /** 查询词最大字符数。 */
    private const val MAX_QUERY_CHARS = 30

    /** 失败说明最大字符数。 */
    private const val MAX_MESSAGE_CHARS = 60
}