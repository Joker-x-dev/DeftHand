package com.joker.defthand.feature.ai.impl.runtime.convert

import kotlinx.serialization.json.*

/** 将点击位置关联到本次观察中唯一可辨认的按钮或列表标题。 */
internal object TraceNodeLocator {
    /**
     * @param snapshot 操作前的完整观察
     * @param output 实际派发结果
     * @return 坐标对应的节点；无法确定、偏移修正或多层可点击区域时拒绝猜测
     */
    fun locate(snapshot: JsonObject, output: JsonObject): JsonObject? {
        if (output["healed"] == JsonPrimitive(true) || snapshot["ui_tree_truncated"] != JsonPrimitive(false)) return null
        val rows = (snapshot["ui_nodes"] as? JsonArray)?.filterIsInstance<JsonObject>() ?: return null
        val x = (output["x"] as? JsonPrimitive)?.intOrNull ?: return null
        val y = (output["y"] as? JsonPrimitive)?.intOrNull ?: return null
        val screen = snapshot["screen"] ?: return null
        if (output["screen"] != null && output["screen"] != screen) return null
        val button = rows.singleOrNull { node ->
            val rect = bounds(node) ?: return@singleOrNull false
            node["clickable"] == JsonPrimitive(true) && x in rect[0] until rect[2] && y in rect[1] until rect[3]
        } ?: return null
        if ("index" in output && button["index"] != output["index"]) return null
        if (button["secret"] == JsonPrimitive(true)) return null
        if (listOf("text", "desc").any { !(button[it] as? JsonPrimitive)?.contentOrNull.isNullOrBlank() }) return button
        val outer = bounds(button) ?: return null
        val labels = rows.filter { node ->
            val rect = bounds(node) ?: return@filter false
            node["secret"] != JsonPrimitive(true) && node["editable"] != JsonPrimitive(true) &&
                !(node["text"] as? JsonPrimitive)?.contentOrNull.isNullOrBlank() &&
                rect[0] >= outer[0] && rect[1] >= outer[1] && rect[2] <= outer[2] && rect[3] <= outer[3]
        }
        return labels.singleOrNull() ?: labels.singleOrNull { it["view_id"] == JsonPrimitive("title") }
            ?: button.takeIf { it["view_id"] != null }
    }

    /**
     * @param node 观察节点
     * @return 有效的屏幕矩形
     */
    private fun bounds(node: JsonObject): List<Int>? =
        (node["bounds"] as? JsonArray)?.map { (it as? JsonPrimitive)?.intOrNull ?: return null }
            ?.takeIf { it.size == 4 && it[0] < it[2] && it[1] < it[3] }
}
