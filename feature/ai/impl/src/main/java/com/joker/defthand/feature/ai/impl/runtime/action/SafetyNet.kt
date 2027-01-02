package com.joker.defthand.feature.ai.impl.runtime.action

import com.joker.defthand.feature.ai.impl.runtime.perception.NodeExtractor
import com.joker.defthand.feature.ai.impl.runtime.perception.ScreenElement
import com.joker.defthand.core.accessibility.A11yRuntime
import kotlin.math.abs

/**
 * 执行前校验结果。
 *
 * @author Joker.X
 */
sealed interface SafetyVerdict {

    /** 校验通过，按原动作执行。 */
    data object Proceed : SafetyVerdict

    /**
     * 目标已位移，按新坐标点击。
     *
     * @param x 新中心横坐标（屏幕像素）
     * @param y 新中心纵坐标（屏幕像素）
     */
    data class Heal(val x: Float, val y: Float) : SafetyVerdict

    /**
     * 校验不通过，拒绝执行。
     *
     * @param reason 拒绝原因
     */
    data class Reject(val reason: String) : SafetyVerdict
}

/**
 * 执行前 Safety Net。
 *
 * 动作下发前用实时节点树复核目标：目标仍存在则通过，位移则吸附到新坐标，
 * 消失或不可输入则拒绝执行，避免在过期观察上误操作。
 *
 * @author Joker.X
 */
object SafetyNet {

    /** 触发坐标吸附的位移阈值（像素）。 */
    private const val MOVE_THRESHOLD = 8f

    /**
     * 校验动作目标。
     *
     * @param action 待执行动作
     * @param elements 当轮元素表
     * @return 校验结果
     * @author Joker.X
     */
    fun verify(action: AiAction, elements: List<ScreenElement>): SafetyVerdict = when (action) {
        is AiAction.TapElement -> verifyElement(action.index, elements)
        is AiAction.InputText -> if (action.index != null) verifyEditable(action.index, elements) else SafetyVerdict.Proceed
        else -> SafetyVerdict.Proceed
    }

    /**
     * 校验点击元素。
     *
     * @param index 元素编号
     * @param elements 当轮元素表
     * @return 校验结果
     * @author Joker.X
     */
    private fun verifyElement(index: Int, elements: List<ScreenElement>): SafetyVerdict {
        val target = elements.firstOrNull { it.index == index }
            ?: return SafetyVerdict.Reject("目标编号 $index 不在本轮元素表中")
        val live = NodeExtractor.collect(A11yRuntime.getRoot())
        val matched = findTarget(target, elements, live)
        if (matched == null) return SafetyVerdict.Reject("目标已变化或无法唯一识别，请重新观察屏幕")
        val dx = abs(matched.centerX - target.centerX)
        val dy = abs(matched.centerY - target.centerY)
        return if (dx > MOVE_THRESHOLD || dy > MOVE_THRESHOLD) {
            SafetyVerdict.Heal(matched.centerX, matched.centerY)
        } else {
            SafetyVerdict.Proceed
        }
    }

    /**
     * 校验输入框是否仍可输入。
     *
     * @param index 元素编号
     * @param elements 当轮元素表
     * @return 校验结果
     * @author Joker.X
     */
    private fun verifyEditable(index: Int, elements: List<ScreenElement>): SafetyVerdict {
        val target = elements.firstOrNull { it.index == index }
            ?: return SafetyVerdict.Reject("目标输入框编号 $index 不在本轮元素表中")
        val live = NodeExtractor.collect(A11yRuntime.getRoot())
        val matched = findTarget(target, elements, live)
        return if (matched?.editable != true) {
            SafetyVerdict.Reject("输入框已消失：${target.label.ifBlank { target.resourceId }.orEmpty()}")
        } else {
            SafetyVerdict.Proceed
        }
    }

    /**
     * 在实时元素中匹配目标。
     *
     * 重名节点仅允许原位置，匿名行还需核对内部文字。
     *
     * @param target 目标元素
     * @param snapshot 原观察元素
     * @param live 实时元素
     * @return 匹配到的元素，未匹配时为 null
     * @author Joker.X
     */
    internal fun findTarget(
        target: ScreenElement,
        snapshot: List<ScreenElement>,
        live: List<ScreenElement>,
    ): ScreenElement? {
        val candidates = live.filter {
            it.className == target.className && it.editable == target.editable &&
                it.clickable == target.clickable && it.secret == target.secret &&
                (target.resourceId.isNullOrBlank() || it.resourceId == target.resourceId) &&
                it.label == target.label
        }
        if (target.label.isBlank()) {
            val labels = snapshot.filter { target.bounds.contains(it.bounds) }.map { it.label }.filter(String::isNotBlank)
            val current = live.filter { target.bounds.contains(it.bounds) }.map { it.label }.filter(String::isNotBlank)
            if (labels != current) return null
        } else if (candidates.size == 1 && snapshot.count { it.label == target.label } == 1) {
            return candidates.single()
        }
        return candidates.singleOrNull { it.bounds == target.bounds }
    }
}
