package com.joker.defthand.feature.ai.impl.runtime.perception

import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import com.joker.defthand.feature.ai.impl.markdown.text

/*
 * 移植自 Mika（Apache-2.0, Copyright 2026 wangzan101）
 * 原文件：core/src/main/kotlin/com/wangzan101/mika/core/uistate/ActionEffect.kt
 * 改动：仅保留 InterfaceDiff 与 EffectKind 两段纯逻辑；UiElement 换成本项目 ScreenElement；
 * bounds 由 List<Int> 改为 Rect 并按四边取值；major 阈值由 EffectTuning 内联为本类常量；
 * 控件状态与输入焦点改由调用方传入读取器，元素模型对应字段落地后接入不再改动本类。
 */

/**
 * 动作对界面的实际效果。
 *
 * 用于区分「动作确实推进了界面」与「界面只是动了动、或根本没变」：
 * 只看文字拼接会把拨开关、勾选判成无变化，把时钟、计数器判成有进展。
 *
 * @author Joker.X
 */
enum class EffectKind {
    /** 界面明显变化，且与动作对得上。 */
    DONE,

    /** 只有局部小变化：焦点、开关、一两个元素，可能仍在加载。 */
    SMALL_CHANGE,

    /** 界面没有任何变化，动作没有生效。 */
    NO_EFFECT,

    /** 换了地方：前台换成另一个应用或另一页。 */
    PLACE_CHANGED,
}

/**
 * 动作前后界面元素表的按内容对齐差分。
 *
 * 元素按内容（文本、内容描述、资源标识）对齐，不看当轮编号：同内容同位置同状态算没变；
 * 只有控件状态变化（拨开关、勾选）记为 [toggled]；同内容换了位置（滚动、重排）记为 [moved]；
 * 同一个输入框里的字变了记为 [edited]；其余是 [added] 与 [removed]。
 * [focusMoved] 表示持有输入焦点的元素换了位置或换了元素。只统计有信息量的元素。
 *
 * @param added 新增元素数量
 * @param removed 消失元素数量
 * @param moved 换了位置的元素数量
 * @param edited 输入框内容变化的数量
 * @param toggled 仅控件状态变化的数量
 * @param focusMoved 输入焦点是否发生转移
 * @param total 参与比较的元素数量，取前后两表的较大者
 * @author Joker.X
 */
data class InterfaceDiff(
    val added: Int,
    val removed: Int,
    val moved: Int,
    val edited: Int,
    val toggled: Int,
    val focusMoved: Boolean,
    val total: Int,
) {
    /** 发生变化的元素数量合计。 */
    val changes: Int get() = added + removed + moved + edited + toggled

    /** 界面完全没有变化：既没有元素变化，焦点也没有移动。 */
    val none: Boolean get() = changes == 0 && !focusMoved

    /** 变化是否达到「明显改变界面」的门槛。 */
    val major: Boolean get() = changes >= max(MAJOR_MIN, ceil(total * MAJOR_SHARE).toInt())

    companion object {
        /** 判定明显变化所需的最少变化元素数。 */
        const val MAJOR_MIN = 3

        /** 判定明显变化所需的变化元素占比。 */
        const val MAJOR_SHARE = 0.3

        /** 输入框换字时允许的中心点偏移上限（像素）。 */
        const val NEAR = 80f

        /** 元素模型未提供控件状态时的默认读取结果。 */
        private val NO_STATES: (ScreenElement) -> Set<String> = { emptySet() }

        /** 元素模型未提供输入焦点时的默认读取结果。 */
        private val NO_FOCUS: (ScreenElement) -> Boolean = { false }

        /**
         * 计算动作前后的界面差分。
         *
         * 控件状态与输入焦点由调用方按元素模型的实际字段传入读取器；元素模型尚未
         * 提供这两项时默认按无状态、无焦点处理，此时只按内容与位置判差分。
         * 元素表带上这两个字段后，接线写法为
         * `InterfaceDiff.between(before, after, statesOf = { it.states }, focusedOf = { it.focused })`。
         *
         * @param before 动作前的元素表
         * @param after 动作后的元素表
         * @param statesOf 控件状态读取器
         * @param focusedOf 输入焦点读取器
         * @return 前后界面的结构差分
         * @author Joker.X
         */
        fun between(
            before: List<ScreenElement>,
            after: List<ScreenElement>,
            statesOf: (ScreenElement) -> Set<String> = NO_STATES,
            focusedOf: (ScreenElement) -> Boolean = NO_FOCUS,
        ): InterfaceDiff {
            val a = before.filter(::meaningful)
            val b = after.filter(::meaningful)
            val left = a.toMutableList()
            val right = b.toMutableList()
            // 配对顺序：完全一致 → 只差控件状态 → 只差位置 → 同一个输入框换了字
            pairOff(left, right) { x, y -> key(x) == key(y) && sameBounds(x, y) && statesOf(x) == statesOf(y) }
            val toggled = pairOff(left, right) { x, y -> key(x) == key(y) && sameBounds(x, y) }
            val moved = pairOff(left, right) { x, y -> key(x) == key(y) }
            val edited = pairOff(left, right) { x, y ->
                x.editable && y.editable && x.className == y.className && x.resourceId == y.resourceId && near(x, y)
            }
            // 焦点未出现与焦点消失都按转移处理，二者都没有时视为没动
            val focusBefore = a.firstOrNull(focusedOf)?.let(::place)
            val focusAfter = b.firstOrNull(focusedOf)?.let(::place)
            return InterfaceDiff(
                added = right.size,
                removed = left.size,
                moved = moved,
                edited = edited,
                toggled = toggled,
                focusMoved = focusBefore != focusAfter,
                total = max(a.size, b.size),
            )
        }

        /**
         * 按动作效果分类界面的变化程度。
         *
         * 换了应用或页面时以换地方为准；其余按差分是否为空、是否达到明显变化门槛归类。
         *
         * @param diff 前后界面差分
         * @param packageChanged 前台应用是否发生切换
         * @return 动作效果类别
         * @author Joker.X
         */
        fun classify(diff: InterfaceDiff, packageChanged: Boolean): EffectKind = when {
            packageChanged -> EffectKind.PLACE_CHANGED
            diff.none -> EffectKind.NO_EFFECT
            diff.major -> EffectKind.DONE
            else -> EffectKind.SMALL_CHANGE
        }

        /**
         * 按 [match] 两两配对，配上的元素从前后两表同时移除。
         *
         * @param a 动作前剩余元素
         * @param b 动作后剩余元素
         * @param match 配对判定
         * @return 配上的元素对数
         * @author Joker.X
         */
        private fun pairOff(
            a: MutableList<ScreenElement>,
            b: MutableList<ScreenElement>,
            match: (ScreenElement, ScreenElement) -> Boolean,
        ): Int {
            var count = 0
            val iterator = a.iterator()
            while (iterator.hasNext()) {
                val x = iterator.next()
                val index = b.indexOfFirst { y -> match(x, y) }
                if (index >= 0) {
                    b.removeAt(index)
                    iterator.remove()
                    count++
                }
            }
            return count
        }

        /**
         * 元素的内容标识，用于跨两次采集对齐同一元素。
         *
         * @param element 屏幕元素
         * @return 由文本、内容描述与资源标识组成的内容键，不含当轮编号
         * @author Joker.X
         */
        private fun key(element: ScreenElement): Triple<String, String, String> =
            Triple(element.text.orEmpty(), element.desc.orEmpty(), element.resourceId.orEmpty())

        /**
         * 元素在界面上的位置标识，用于判定焦点是否转移。
         *
         * @param element 屏幕元素
         * @return 内容键与四边坐标
         * @author Joker.X
         */
        private fun place(element: ScreenElement): FocusPlace = FocusPlace(
            key = key(element),
            left = element.bounds.left,
            top = element.bounds.top,
            right = element.bounds.right,
            bottom = element.bounds.bottom,
        )

        /**
         * 判断两个元素的范围是否相同。
         *
         * @param x 动作前元素
         * @param y 动作后元素
         * @return 四边坐标完全一致时为 true
         * @author Joker.X
         */
        private fun sameBounds(x: ScreenElement, y: ScreenElement): Boolean =
            x.bounds.left == y.bounds.left &&
                x.bounds.top == y.bounds.top &&
                x.bounds.right == y.bounds.right &&
                x.bounds.bottom == y.bounds.bottom

        /**
         * 判断两个元素的中心点距离是否在输入框换字的容许范围内。
         *
         * @param x 动作前元素
         * @param y 动作后元素
         * @return 距离不超过 [NEAR] 时为 true
         * @author Joker.X
         */
        private fun near(x: ScreenElement, y: ScreenElement): Boolean {
            val dx = centerX(x) - centerX(y)
            val dy = centerY(x) - centerY(y)
            return hypot(dx, dy) <= NEAR
        }

        /**
         * 元素中心的横坐标。
         *
         * @param element 屏幕元素
         * @return 中心横坐标
         * @author Joker.X
         */
        private fun centerX(element: ScreenElement): Float = (element.bounds.left + element.bounds.right) / 2f

        /**
         * 元素中心的纵坐标。
         *
         * @param element 屏幕元素
         * @return 中心纵坐标
         * @author Joker.X
         */
        private fun centerY(element: ScreenElement): Float = (element.bounds.top + element.bounds.bottom) / 2f

        /**
         * 判断元素是否带有界面信息，无信息量的容器不参与差分。
         *
         * @param element 屏幕元素
         * @return 有文本、内容描述、可点击或可输入时为 true
         * @author Joker.X
         */
        private fun meaningful(element: ScreenElement): Boolean =
            !element.text.isNullOrBlank() || !element.desc.isNullOrBlank() || element.clickable || element.editable
    }
}

/**
 * 元素在界面上的位置标识。
 *
 * @param key 元素内容键
 * @param left 左边界
 * @param top 上边界
 * @param right 右边界
 * @param bottom 下边界
 * @author Joker.X
 */
private data class FocusPlace(
    val key: Triple<String, String, String>,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
)
