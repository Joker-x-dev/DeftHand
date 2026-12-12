package com.joker.defthand.feature.ai.impl.runtime.perception

import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import com.joker.defthand.core.designsystem.util.screen.ScreenMetrics
import com.joker.defthand.feature.ai.impl.markdown.child
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 无障碍节点提取器。
 *
 * 从给定根节点读取节点树，过滤出对模型有意义、且可供定位的元素：
 * 可交互节点、带文本或描述的节点；元素范围裁剪到屏幕内并丢弃屏幕外或过小的节点。
 * 焦点、控件状态与密码框三项语义移植自 Mika 的 UiElement
 * （com.wangzan101.mika.core.uistate.UiElement），按本项目的 ScreenElement 字段落地。
 *
 * @author Joker.X
 */
object NodeExtractor {

    /** 单次采集最大层级。 */
    private const val MAX_DEPTH = 24

    /** 单次采集默认最大元素数量。 */
    const val DEFAULT_MAX_ELEMENTS = 60

    /** 元素最小可用边长（像素），过小的目标难以稳定点击。 */
    private const val MIN_EDGE = 2

    /**
     * 采集当前界面的元素列表。
     *
     * @param root 根节点，为空时返回空列表
     * @param maxElements 最大元素数量
     * @return 元素列表
     * @author Joker.X
     */
    fun collect(
        root: AccessibilityNodeInfo?,
        maxElements: Int = DEFAULT_MAX_ELEMENTS,
    ): List<ScreenElement> {
        if (root == null) return emptyList()
        val size = ScreenMetrics.getScreenSize()
        val screen = Rect(0, 0, size.width, size.height)
        val raw = ArrayList<ScreenElement>()
        val bounds = Rect()
        val seen = HashSet<String>()
        collectNode(root, 0, bounds, screen, maxElements, seen, raw)
        return raw
    }

    /**
     * 递归采集节点。
     *
     * @param node 当前节点
     * @param depth 当前层级
     * @param bounds 复用的范围矩形
     * @param screen 屏幕范围，用于裁剪与过滤
     * @param maxElements 最大元素数量
     * @param seen 去重集合（标签 + 裁剪后范围）
     * @param out 结果集合
     * @author Joker.X
     */
    private fun collectNode(
        node: AccessibilityNodeInfo,
        depth: Int,
        bounds: Rect,
        screen: Rect,
        maxElements: Int,
        seen: MutableSet<String>,
        out: MutableList<ScreenElement>,
    ) {
        if (depth > MAX_DEPTH || out.size >= maxElements) return
        if (isRelevant(node)) {
            node.getBoundsInScreen(bounds)
            val clipped = Rect(bounds)
            // 与屏幕相交且裁剪后仍足够大：保留；完全在屏幕外或过小的丢弃。
            if (clipped.intersect(screen) && clipped.width() >= MIN_EDGE && clipped.height() >= MIN_EDGE) {
                val text = node.text?.toString()?.takeIf { it.isNotBlank() }
                val desc = node.contentDescription?.toString()?.takeIf { it.isNotBlank() }
                val key = "${text ?: desc ?: ""}#${clipped.left},${clipped.top},${clipped.right},${clipped.bottom}"
                if (seen.add(key)) {
                    out.add(
                        ScreenElement(
                            index = out.size + 1,
                            text = text,
                            desc = desc,
                            bounds = Rect(clipped),
                            source = ElementSource.NODE,
                            clickable = node.isClickable || node.isLongClickable,
                            editable = isEditableNode(node),
                            resourceId = shortResourceId(node.viewIdResourceName),
                            className = shortClassName(node.className?.toString()),
                            hint = node.hintText?.toString()?.takeIf { it.isNotBlank() },
                            error = node.error?.toString()?.takeIf { it.isNotBlank() },
                            focused = node.isFocused,
                            states = collectStates(node),
                            secret = node.isPassword,
                        )
                    )
                }
            }
        }
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            collectNode(child, depth + 1, bounds, screen, maxElements, seen, out)
        }
    }

    /**
     * 判断节点是否对模型有意义。
     *
     * 不依赖 [AccessibilityNodeInfo.isVisibleToUser]：部分应用（如微信）会把大量可交互节点
     * 标记为不可见，按可见性硬过滤会导致整棵节点树为空，改用非空范围在采集阶段过滤。
     *
     * @param node 节点
     * @return 需要保留时为 true
     * @author Joker.X
     */
    private fun isRelevant(node: AccessibilityNodeInfo): Boolean {
        val hasText = !node.text.isNullOrBlank() || !node.contentDescription.isNullOrBlank()
        return node.isClickable || node.isLongClickable || node.isScrollable ||
            isEditableNode(node) || hasText
    }

    /**
     * 判断节点是否为可输入控件。
     *
     * 部分应用（如抖音搜索框）使用自定义控件，[AccessibilityNodeInfo.isEditable] 可能为 false，
     * 因此再按类名兜底识别标准输入控件。
     *
     * @param node 节点
     * @return 可输入时为 true
     * @author Joker.X
     */
    private fun isEditableNode(node: AccessibilityNodeInfo): Boolean {
        if (node.isEditable) return true
        val className = node.className?.toString().orEmpty()
        return className.contains("EditText") || className.contains("AutoCompleteTextView")
    }

    /**
     * 读取控件此刻成立的状态集合。
     *
     * 状态名取值见 [ElementStates]，判定依据为无障碍节点的公开属性：
     * 勾选取 [AccessibilityNodeInfo.isChecked]，选中取 [AccessibilityNodeInfo.isSelected]，
     * 展开取 [AccessibilityNodeInfo.getExpandedState]，不可用取 [AccessibilityNodeInfo.isEnabled] 的取反；
     * 按下态没有对应的公开属性，不参与采集。
     *
     * @param node 节点
     * @return 状态集合，无状态时为空集
     * @author Joker.X
     */
    @Suppress("DEPRECATION")
    private fun collectStates(node: AccessibilityNodeInfo): Set<String> {
        val states = LinkedHashSet<String>(4)
        if (node.isChecked) states.add(ElementStates.CHECKED)
        if (node.isSelected) states.add(ElementStates.SELECTED)
        if (isExpandedNode(node)) states.add(ElementStates.EXPANDED)
        if (!node.isEnabled) states.add(ElementStates.DISABLED)
        return states
    }

    /**
     * 判断节点是否处于展开状态。
     *
     * 展开状态由 API 36 起的 [AccessibilityNodeInfo.getExpandedState] 提供，
     * 低版本节点没有该语义，按未展开处理；完整展开与部分展开都算展开。
     *
     * @param node 节点
     * @return 已展开时为 true
     * @author Joker.X
     */
    private fun isExpandedNode(node: AccessibilityNodeInfo): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) return false
        val state = node.expandedState
        return state == AccessibilityNodeInfo.EXPANDED_STATE_FULL ||
            state == AccessibilityNodeInfo.EXPANDED_STATE_PARTIAL
    }

    /**
     * 取资源标识的短名。
     *
     * 形如 `com.example:id/search` 取 `search`，便于模型辨识且不占过多 token。
     *
     * @param raw 原始资源标识
     * @return 短名，为空时返回 null
     * @author Joker.X
     */
    private fun shortResourceId(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val slash = raw.lastIndexOf('/')
        val name = if (slash >= 0) raw.substring(slash + 1) else raw
        return name.takeIf { it.isNotBlank() }
    }

    /**
     * 取类名的末段。
     *
     * 形如 `android.widget.Button` 取 `Button`。
     *
     * @param raw 原始类名
     * @return 末段类名，为空时返回 null
     * @author Joker.X
     */
    private fun shortClassName(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val dot = raw.lastIndexOf('.')
        val name = if (dot >= 0) raw.substring(dot + 1) else raw
        return name.takeIf { it.isNotBlank() }
    }
}
