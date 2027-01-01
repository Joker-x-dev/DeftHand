package com.joker.defthand.feature.ai.impl.model

/**
 * 中文答复中工具引用的展示转换。协议、历史消息与代码块保留原始标识。
 */
internal object ToolAnswerLabels {
    /** 授权、执行与目录诊断仅在展示层转换，运行协议保持稳定。 */
    private val labels = mapOf(
        "LISTENER" to "通知使用权", "NOTIFICATION_ACCESS_REQUIRED" to "通知使用权",
        "A11Y" to "无障碍权限", "ACCESSIBILITY_UNAVAILABLE" to "无障碍权限",
        "ROOT" to "Root 权限", "ROOT_REQUIRED" to "Root 权限",
        "PRIVILEGE" to "高级权限", "PRIVILEGE_REQUIRED" to "高级权限",
        "USAGE" to "使用情况访问权", "APP_USAGE_ACCESS_REQUIRED" to "使用情况访问权",
        "LOCATION" to "位置权限", "LOCATION_PERMISSION_REQUIRED" to "位置权限",
        "CALENDAR_READ" to "读取日历权限", "CALENDAR_WRITE" to "写入日历权限",
        "CALENDAR_PERMISSION_REQUIRED" to "日历权限", "LSPOSED_REQUIRED" to "需要启用 LSPosed",
        "TOOL_NOT_AVAILABLE" to "当前对话中工具不可用", "UNKNOWN_TOOL" to "未识别的工具",
        "BACKEND_NOT_AVAILABLE" to "服务暂不可用", "DEVICE_UNSUPPORTED" to "设备不支持",
        "TOOL_ERROR" to "工具执行失败", "TOOL_REJECTED" to "已拒绝执行",
        "TRUNCATED_TOOL_CALL" to "工具参数不完整", "UNEXPECTED_TOOL_CALL" to "未预期的工具请求",
        "ROUND_LIMIT_EXCEEDED" to "已达到执行轮数上限", "MODEL_EMPTY_RESPONSE" to "模型未返回内容",
        "MODEL_OUTPUT_LIMIT" to "已达到输出上限", "MODEL_CONTENT_FILTER" to "模型已过滤内容",
        "IMAGE_GEN_ERROR" to "图片生成失败", "WEB_DECODE_FAILED" to "网页内容解析失败",
        "MIND_ITEM_MISMATCH" to "记忆内容已变更", "MIND_RANGE_INVALID" to "记忆范围无效",
        "tool_enable_cancelled" to "工具开启或授权已取消",
        "AGENT_RUN_FAILED" to "任务执行失败",
    )

    /**
     * @param id 工具、权限或错误标识
     * @return 已登记的展示文本，保留未知扩展名称
     */
    fun label(id: String): String = labels[id] ?: AiToolDisplay.name(id)

    /** 技术说明中保留可复制的协议字段。 */
    private val technical = Regex("工具\\s*(ID|标识符)|函数名|接口名|协议字段|原始工具名", RegexOption.IGNORE_CASE)

    /** 跳过 Markdown 代码块、链接、网址与复合代码片段。 */
    private val tokens = Regex(
        """(?ms)^`{3,}.*?(?:^`{3,}|\z)|^~{3,}.*?(?:^~{3,}|\z)|https?://\S+|\[[^\n]*?]\([^\n]*?\)|`([a-zA-Z][a-zA-Z0-9_]+)`|`[^`\n]+`|(?<![a-zA-Z0-9_./])([a-zA-Z][a-zA-Z0-9_]+)(?![a-zA-Z0-9_/]|\.[a-zA-Z])""",
    )

    /**
     * 将已知工具引用转成用户可读名称，未知名称和技术示例原样显示。
     * @param text 助手的 Markdown 正文
     * @param thinking 英文思考步骤也展示中文工具名
     * @return 供界面渲染的正文
     */
    fun render(text: String, thinking: Boolean = false): String {
        if (text.none { it in 'a'..'z' || it in 'A'..'Z' }) return text
        if (technical.containsMatchIn(text)) return text
        return tokens.replace(text) { match ->
            val id = match.groups[1]?.value ?: match.groups[2]?.value ?: return@replace match.value
            // 普通英文句子里的同形动词保持原文，独立名称、中文过程与反引号引用使用中文名。
            if (id !in labels && !thinking && '_' !in id && match.groups[1] == null && text.trim() != id && text.none { it in '一'..'龥' }) {
                return@replace match.value
            }
            val label = label(id)
            if (label == id) match.value else "「$label」"
        }
    }
}
