package com.joker.defthand.core.accessibility

import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 无障碍文本输入。
 *
 * 优先写入当前聚焦的可编辑节点，其次写入节点树中首个可编辑节点；
 * 供 AI 动作执行与录制宏回放共用，避免两处各写一套。
 *
 * @author Joker.X
 */
object A11yTextInput {

    /** 可编辑节点查找的最大递归深度，避免超深节点树栈溢出。 */
    private const val MAX_DEPTH = 30

    /**
     * 向当前输入框写入文本。
     *
     * @param text 文本
     * @return 成功时为 true
     * @author Joker.X
     */
    suspend fun input(text: String): Boolean = withContext(Dispatchers.Default) {
        val root = A11yRootProvider.root() ?: return@withContext false
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        val target = focused?.takeIf { it.isEditable } ?: findEditable(root)
        if (target == null) return@withContext false
        if (!target.isFocused) {
            target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        }
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    /**
     * 在节点树中查找首个可编辑节点。
     *
     * @param node 起始节点
     * @param depth 当前递归深度
     * @return 可编辑节点，未找到时为 null
     * @author Joker.X
     */
    private fun findEditable(node: AccessibilityNodeInfo, depth: Int = 0): AccessibilityNodeInfo? {
        if (depth > MAX_DEPTH) return null
        if (node.isEditable) return node
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            findEditable(child, depth + 1)?.let { return it }
        }
        return null
    }
}
