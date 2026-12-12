package com.joker.defthand.feature.ai.impl.runtime.perception

/**
 * 元素表文本化。
 *
 * 把元素列表格式化为模型可读的编号清单，编号仅当轮有效。
 * 补充资源标识、输入框提示/错误、焦点标记、控件状态与相互遮挡提示，帮助模型更准确地选择目标。
 * 焦点、状态与密码框的呈现方式参考 Mika 的 UiElement 元素表文本
 * （com.wangzan101.mika.core.uistate.UiElement），按本项目的既有格式增量补充。
 *
 * @author Joker.X
 */
object ScreenDescriber {

    /** 持有输入焦点的元素行首标记。 */
    private const val FOCUS_MARK = "▶"

    /** 密码框的内容占位标记，替代文本与内容描述。 */
    private const val SECRET_PLACEHOLDER = "[密码框]"

    /** 状态短标记的输出顺序，不可用固定放在行尾。 */
    private val STATE_ORDER = listOf(
        ElementStates.CHECKED,
        ElementStates.SELECTED,
        ElementStates.EXPANDED,
        ElementStates.PRESSED,
        ElementStates.DISABLED,
    )

    /**
     * 生成元素表文本。
     *
     * 每行格式为编号、内容、附加信息与状态标记依次拼接，焦点元素在行首追加 [FOCUS_MARK]。
     * 密码框不输出文本与内容描述，仅保留 [SECRET_PLACEHOLDER] 占位，防止明文口令进入提示词。
     *
     * @param elements 元素列表
     * @return 每行一个元素的文本
     * @author Joker.X
     */
    fun describe(elements: List<ScreenElement>): String {
        if (elements.isEmpty()) return "（未采集到可交互元素）"
        val overlaps = OcclusionAdvisor.overlaps(elements)
        return elements.joinToString("\n") { element ->
            // 密码框的可见内容整体遮蔽，仅保留非敏感的结构信息。
            val hidden = isSensitiveHidden(element)
            buildString {
                if (element.focused) append(FOCUS_MARK).append(' ')
                append("[").append(element.index).append("] ")
                if (element.editable) {
                    // 输入框单独标注，并明确「当前内容」而非把内容当作可点击目标。
                    append("[输入框]")
                    if (hidden) {
                        append(' ').append(SECRET_PLACEHOLDER)
                    } else {
                        val current = element.label
                        if (current.isNotBlank()) append(" 当前内容:\"").append(current).append('"')
                    }
                    element.hint?.let { append(" 提示:\"").append(it).append('"') }
                    element.error?.let { append(" 错误:\"").append(it).append('"') }
                    append(" 可输入文字")
                } else {
                    if (hidden) {
                        append(SECRET_PLACEHOLDER)
                    } else {
                        val label = element.label
                        if (label.isNotBlank()) {
                            append('"').append(label).append('"')
                        } else {
                            append("(无文本)")
                        }
                    }
                    if (element.clickable) append(" 可点击")
                }
                element.resourceId?.let { append(" id=").append(it) }
                // 无文本时补充类名，帮助模型辨识图标类目标；遮蔽元素按实际展示内容判断。
                if (hidden || element.label.isBlank()) element.className?.let { append(" class=").append(it) }
                overlaps[element.index]?.let { others ->
                    append(" (可能与 ").append(others.joinToString("、") { "[" + it + "]" }).append(" 重叠)")
                }
                appendStates(element.states)
            }
        }
    }

    /**
     * 按固定顺序追加控件状态短标记。
     *
     * 每个状态渲染为方括号包裹的短标记，取值见 [ElementStates]，
     * 顺序固定且不可用位于行尾，便于模型逐行比对。
     *
     * @param states 控件状态集合
     * @author Joker.X
     */
    private fun StringBuilder.appendStates(states: Set<String>) {
        if (states.isEmpty()) return
        STATE_ORDER.forEach { name ->
            if (name in states) append(' ').append('[').append(name).append(']')
        }
    }
}
