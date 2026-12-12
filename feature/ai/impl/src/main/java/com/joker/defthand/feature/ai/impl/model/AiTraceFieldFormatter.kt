package com.joker.defthand.feature.ai.impl.model

import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/**
 * 工具轨迹字段的本地化。
 *
 * 把工具参数与结果里的机器字段翻译成中文键名与中文短语：布尔值、方向、按键、浏览器动作、
 * 时间、时区与位置状态都转换为用户可读文本；无法翻译的字段返回 null，由调用方跳过并收进原始数据。
 *
 * @author Joker.X
 */
internal object AiTraceFieldFormatter {

    /** 时间展示格式：2026年11月19日 15:48。 */
    private val DATE_TIME_FORMAT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm", Locale.SIMPLIFIED_CHINESE)

    /**
     * 读取字段的中文键名。
     *
     * @param key 原始键名
     * @return 中文键名，机器字段或未知字段为 null
     * @author Joker.X
     */
    fun fieldLabel(key: String): String? {
        if (key in AiTraceLabels.MACHINE_ONLY_KEYS) return null
        return AiTraceLabels.FIELD_LABELS[key]
    }

    /**
     * 判断键是否只应出现在原始数据里。
     *
     * @param key 原始键名
     * @return 机器字段为 true
     * @author Joker.X
     */
    fun isMachineOnly(key: String): Boolean = key in AiTraceLabels.MACHINE_ONLY_KEYS

    /**
     * 把原始字段值本地化为展示文本。
     *
     * @param key 原始键名
     * @param value 原始值
     * @return 展示文本，无法本地化时为 null
     * @author Joker.X
     */
    fun formatValue(key: String, value: JsonElement): String? = when (value) {
        JsonNull -> null
        is JsonPrimitive -> if (value.isString) {
            formatStringValue(key = key, raw = value.content)
        } else {
            formatPrimitiveValue(key = key, value = value)
        }

        is JsonArray -> formatArrayValue(value)
        is JsonObject -> formatObjectValue(key = key, value = value)
    }

    /**
     * 字符串值本地化。
     *
     * @param key 原始键名
     * @param raw 原始字符串
     * @return 展示文本
     * @author Joker.X
     */
    private fun formatStringValue(key: String, raw: String): String? {
        val text = raw.trim().takeIf { it.isNotEmpty() } ?: return null
        return when (key) {
            "datetime" -> formatDateTime(text)
            "timezone" -> formatTimezone(text)
            "action" -> AiTraceLabels.actionValue(text)
            "url", "uri", "display_url" -> AiTraceJson.safeHost(text) ?: truncate(text)
            "direction" -> translateDirection(text)
            "button" -> translateKeyButton(text)
            "mode" -> translateMode(text)
            "status", "ok", "ui_tree_status" -> translateStatus(text)
            else -> truncate(text)
        }
    }

    /**
     * 非字符串原始值本地化。
     *
     * @param key 原始键名
     * @param value 原始值
     * @return 展示文本
     * @author Joker.X
     */
    private fun formatPrimitiveValue(key: String, value: JsonPrimitive): String? {
        value.booleanOrNull?.let { boolean -> return if (boolean) "是" else "否" }
        val number = value.content.toLongOrNull()
        return when {
            key.endsWith("_ms") && number != null -> formatDuration(number) ?: value.content
            key == "http_status" -> "HTTP " + value.content
            else -> value.content
        }
    }

    /**
     * 数组值本地化：只给可读条目或数量，不把 JSON 拼进界面。
     *
     * @param value 原始数组
     * @return 展示文本
     * @author Joker.X
     */
    private fun formatArrayValue(value: JsonArray): String {
        if (value.isEmpty()) return "空"
        if (value.size > MAX_LISTED_ITEMS) return value.size.toString() + " 项"
        val items = value.mapNotNull { item -> formatNestedItem(item) }
        return items.joinToString("、").ifBlank { value.size.toString() + " 项" }
    }

    /**
     * 嵌套对象本地化。
     *
     * @param key 原始键名
     * @param value 原始对象
     * @return 展示文本
     * @author Joker.X
     */
    private fun formatObjectValue(key: String, value: JsonObject): String? {
        if (key == "location") return formatLocation(value)
        val status = (value["status"] as? JsonPrimitive)?.content
        if (status != null) return translateStatus(status)
        return value.size.toString() + " 字段"
    }

    /**
     * 数组元素本地化。
     *
     * @param item 数组元素
     * @return 展示文本
     * @author Joker.X
     */
    private fun formatNestedItem(item: JsonElement): String? = when (item) {
        JsonNull -> null
        is JsonPrimitive -> if (item.isString) truncate(item.content) else item.content
        is JsonObject -> (item["name"] as? JsonPrimitive)?.content?.let(::truncate)
            ?: (item["title"] as? JsonPrimitive)?.content?.let(::truncate)

        is JsonArray -> null
    }

    /**
     * 时间格式化为中文日期。
     *
     * @param raw ISO 时间
     * @return 2026年11月19日 15:48，解析失败时原样返回
     * @author Joker.X
     */
    fun formatDateTime(raw: String?): String? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return runCatching { OffsetDateTime.parse(text).format(DATE_TIME_FORMAT) }
            .getOrElse { truncate(text) }
    }

    /**
     * 时区标识格式化为中文名称。
     *
     * @param raw 时区标识
     * @return 中文时区名，未收录时原样返回
     * @author Joker.X
     */
    fun formatTimezone(raw: String?): String? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return when (text) {
            "Asia/Shanghai", "Asia/Chongqing", "Asia/Harbin" -> "中国标准时间"
            "Asia/Hong_Kong" -> "香港时间"
            "Asia/Taipei" -> "台北时间"
            "Asia/Tokyo" -> "日本标准时间"
            "Asia/Seoul" -> "韩国标准时间"
            "Asia/Singapore" -> "新加坡时间"
            "UTC", "Etc/UTC", "GMT" -> "协调世界时"
            else -> truncate(text)
        }
    }

    /**
     * 位置状态本地化。
     *
     * @param location 位置对象
     * @return 位置描述
     * @author Joker.X
     */
    fun formatLocation(location: JsonObject): String {
        val status = (location["status"] as? JsonPrimitive)?.content.orEmpty()
        return when (status) {
            "available" -> "已获取"
            "permission_denied" -> "未授权"
            "location_disabled" -> "定位已关闭"
            "unavailable" -> "不可用"
            "" -> "未知"
            else -> translateStatus(status)
        }
    }

    /**
     * 把毫秒耗时格式化为中文时长。
     *
     * @param ms 毫秒
     * @return 4.4 秒 / 25 秒 / 800 毫秒，缺失时为 null
     * @author Joker.X
     */
    fun formatDuration(ms: Long?): String? {
        val value = ms?.takeIf { it > 0L } ?: return null
        if (value < 1_000L) return value.toString() + " 毫秒"
        val seconds = value / 1_000.0
        val text = String.format(Locale.US, "%.1f", seconds).trimEnd('0').trimEnd('.')
        return text + " 秒"
    }

    /**
     * 详情页耗时长格式：固定保留一位小数。
     *
     * @param ms 毫秒
     * @return 25.0 秒 / 0.8 秒
     * @author Joker.X
     */
    fun formatElapsedLong(ms: Long?): String? {
        val value = ms?.takeIf { it > 0L } ?: return null
        return String.format(Locale.US, "%.1f", value / 1_000.0) + " 秒"
    }

    /**
     * 失败码翻译为中文短语。
     *
     * @param code 失败码
     * @return 中文短语，未知时为 null
     * @author Joker.X
     */
    fun translateFailure(code: String?): String? = AiTraceLabels.failurePhrase(code)

    /**
     * 滚动方向翻译。
     *
     * @param raw 方向
     * @return 中文方向
     * @author Joker.X
     */
    fun translateDirection(raw: String?): String? = when (raw?.trim()?.lowercase(Locale.US)) {
        "up" -> "向上"
        "down" -> "向下"
        "left" -> "向左"
        "right" -> "向右"
        else -> null
    }

    /**
     * 系统按键翻译。
     *
     * @param raw 按键名
     * @return 中文按键名
     * @author Joker.X
     */
    fun translateKeyButton(raw: String?): String? = when (raw?.trim()?.lowercase(Locale.US)) {
        "back" -> "返回"
        "home" -> "主页"
        "recents", "recent" -> "最近任务"
        "notifications" -> "通知栏"
        "quick_settings" -> "控制中心"
        "power" -> "电源"
        "volume_up" -> "音量加"
        "volume_down" -> "音量减"
        "mute" -> "静音"
        else -> null
    }

    /**
     * 输入模式翻译。
     *
     * @param raw 模式
     * @return 中文模式
     * @author Joker.X
     */
    private fun translateMode(raw: String): String? = when (raw.lowercase(Locale.US)) {
        "append" -> "追加"
        "replace" -> "替换"
        else -> null
    }

    /**
     * 通用状态翻译。
     *
     * @param raw 状态
     * @return 中文状态
     * @author Joker.X
     */
    fun translateStatus(raw: String?): String = when (raw?.trim()?.lowercase(Locale.US)) {
        "ok", "success" -> "成功"
        "error", "failed", "failure" -> "失败"
        "timeout" -> "超时"
        "running" -> "进行中"
        "available" -> "可用"
        "permission_denied" -> "未授权"
        "location_disabled" -> "定位已关闭"
        "unavailable" -> "不可用"
        "empty" -> "空"
        "not_requested" -> "未采集"
        "ok_tree" -> "已采集"
        "" -> "未知"
        else -> "已更新"
    }

    /**
     * 单行化并截断过长文本。
     *
     * @param text 原始文本
     * @param maxChars 最大字符数
     * @return 展示文本
     * @author Joker.X
     */
    fun truncate(text: String, maxChars: Int = MAX_VALUE_CHARS): String {
        val oneLine = text.replace(Regex("\\s+"), " ").trim()
        return if (oneLine.length <= maxChars) oneLine else oneLine.take(maxChars) + "…"
    }

    /** 单个值保留的最大字符数。 */
    private const val MAX_VALUE_CHARS = 120

    /** 数组最多展开的条目数。 */
    private const val MAX_LISTED_ITEMS = 6
}
