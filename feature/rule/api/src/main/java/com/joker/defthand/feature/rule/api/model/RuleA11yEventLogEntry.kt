package com.joker.defthand.feature.rule.api.model

/**
 * 无障碍事件日志条目。
 *
 * 只保留排查规则未命中所需的最小字段，文本在写入前截断，避免日志表被长文本撑大。
 *
 * @param eventType 事件类型，取值见 `AccessibilityEvent` 的类型常量
 * @param appId 事件来源应用包名
 * @param className 事件节点类名
 * @param desc 事件内容描述
 * @param text 事件文本片段列表
 * @param ctime 事件时间
 * @author Joker.X
 */
data class RuleA11yEventLogEntry(
    val eventType: Int,
    val appId: String,
    val className: String?,
    val desc: String?,
    val text: List<String>,
    val ctime: Long,
) {
    /** 是否为窗口状态变化事件，用于在列表中标红强调。 */
    val isStateChanged: Boolean
        get() = eventType == android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED

    /**
     * 读取精简后的节点名称。
     *
     * 状态变化且类名以包名开头时去掉包名前缀；普通控件类名只保留最后一段，
     * 其余保留完整类名，便于在有限宽度内辨认节点。
     *
     * @return 精简节点名称
     * @author Joker.X
     */
    val fixedName: String
        get() {
            val name = className.orEmpty()
            if (name.isEmpty()) return ""
            if (isStateChanged && name.startsWith(appId)) {
                return name.substring(appId.length)
            }
            if (name.contains("View") || name.contains("Layout") ||
                VIEW_SUFFIXES.any(name::startsWith)
            ) {
                return name.substring(name.lastIndexOf('.') + 1)
            }
            return name
        }

    private companion object {
        /** 常见框架类名前缀，命中时只保留类名尾段。 */
        val VIEW_SUFFIXES = listOf(
            "android.widget.",
            "android.view.",
            "android.support.",
        )
    }
}
