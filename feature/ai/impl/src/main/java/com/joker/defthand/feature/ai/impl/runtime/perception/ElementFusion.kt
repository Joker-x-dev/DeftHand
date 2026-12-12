package com.joker.defthand.feature.ai.impl.runtime.perception

import android.graphics.Rect

/**
 * 元素融合器。
 *
 * 合并节点树与 OCR 两类元素：同一位置重叠时保留节点元素（信息更全、可判定可点击性），
 * OCR 只补充节点树缺失的文字目标；融合后重排编号。
 * 焦点、控件状态与密码框三个字段参考 Mika 的 UiElement
 * （com.wangzan101.mika.core.uistate.UiElement）；OCR 无法判定这三项，融合时回到默认值。
 *
 * @author Joker.X
 */
object ElementFusion {

    /** 融合后保留的最大元素数量。 */
    private const val MAX_ELEMENTS = 60

    /**
     * 合并两类元素。
     *
     * @param nodes 节点树元素
     * @param ocr OCR 元素
     * @return 融合并重新编号后的元素列表
     * @author Joker.X
     */
    /**
     * 给元素列表按顺序重新编号。
     *
     * OCR 元素本身没有节点编号，虚拟屏读不到节点时整张表都带着默认的 0，
     * 模型因此无法按编号点击；统一从 1 开始编号，与节点表的约定保持一致。
     *
     * @param elements 元素列表
     * @return 重新编号后的元素列表
     * @author Joker.X
     */
    fun renumber(elements: List<ScreenElement>): List<ScreenElement> =
        elements.mapIndexed { position, element -> element.copy(index = position + 1) }

    fun merge(nodes: List<ScreenElement>, ocr: List<ScreenElement>): List<ScreenElement> {
        if (ocr.isEmpty()) return nodes
        val merged = ArrayList<ScreenElement>(nodes.size + ocr.size)
        merged.addAll(nodes)
        for (element in ocr) {
            if (merged.size >= MAX_ELEMENTS) break
            if (isCovered(element, nodes)) continue
            if (hasDuplicate(element, merged)) continue
            merged.add(element.withOcrDefaults())
        }
        return merged.mapIndexed { position, element -> element.copy(index = position + 1) }
    }

    /**
     * 把 OCR 元素的三项节点专属字段复位为默认值。
     *
     * OCR 只识别画面文字，无法判定输入焦点、控件状态与密码框，保留原值会让模型把
     * 文字目标误认为可交互状态；统一回到默认值后，元素的交互语义只由节点树决定。
     *
     * @return 复位后的元素副本
     * @author Joker.X
     */
    private fun ScreenElement.withOcrDefaults(): ScreenElement = copy(
        focused = false,
        states = emptySet(),
        secret = false,
    )

    /**
     * 判断 OCR 元素是否已被节点元素覆盖。
     *
     * @param element OCR 元素
     * @param nodes 节点元素
     * @return 被覆盖时为 true
     * @author Joker.X
     */
    private fun isCovered(element: ScreenElement, nodes: List<ScreenElement>): Boolean {
        val centerX = element.bounds.exactCenterX()
        val centerY = element.bounds.exactCenterY()
        return nodes.any { node ->
            node.bounds.contains(centerX.toInt(), centerY.toInt()) ||
                overlapRatio(node.bounds, element.bounds) > OVERLAP_RATIO
        }
    }

    /**
     * 判断是否与已保留元素重复。
     *
     * 文本相同且中心距离很近时视为重复，避免同一文字被多次加入。
     *
     * @param element 候选元素
     * @param existing 已保留元素
     * @return 重复时为 true
     * @author Joker.X
     */
    private fun hasDuplicate(element: ScreenElement, existing: List<ScreenElement>): Boolean {
        val label = element.label
        if (label.isBlank()) return false
        return existing.any { other ->
            other.label == label &&
                kotlin.math.abs(other.centerX - element.centerX) < NEAR_DISTANCE &&
                kotlin.math.abs(other.centerY - element.centerY) < NEAR_DISTANCE
        }
    }

    /**
     * 计算两个矩形的重叠面积占比。
     *
     * @param a 矩形一
     * @param b 矩形二
     * @return 重叠面积占较小矩形面积的比例
     * @author Joker.X
     */
    private fun overlapRatio(a: Rect, b: Rect): Float {
        val intersection = Rect(a)
        if (!intersection.intersect(b)) return 0f
        val intersectionArea = intersection.width().toFloat() * intersection.height()
        val minArea = minOf(a.width().toFloat() * a.height(), b.width().toFloat() * b.height())
        if (minArea <= 0f) return 0f
        return intersectionArea / minArea
    }

    /** 判定重叠的重叠率阈值。 */
    private const val OVERLAP_RATIO = 0.6f

    /** 判定重复的中心距离阈值（像素）。 */
    private const val NEAR_DISTANCE = 8f
}