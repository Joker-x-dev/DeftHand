package com.joker.defthand.feature.ai.impl.runtime.perception

import android.graphics.Rect
import kotlin.math.hypot

/**
 * 遮挡分析器。
 *
 * 找出一组元素中相互遮挡的编号对，供元素表追加提示，降低模型点到被遮挡目标的风险。
 * 同心嵌套（父子容器）不算遮挡。
 *
 * @author Joker.X
 */
object OcclusionAdvisor {

    /** 判定相互遮挡的最小重叠率。 */
    private const val OVERLAP_THRESHOLD = 0.5f

    /** 判定同心嵌套的中心距系数。 */
    private const val CONCENTRIC_FACTOR = 0.2f

    /**
     * 计算相互遮挡的编号对。
     *
     * @param elements 元素列表
     * @return 元素编号到与之遮挡的编号列表
     * @author Joker.X
     */
    fun overlaps(elements: List<ScreenElement>): Map<Int, List<Int>> {
        if (elements.size < 2) return emptyMap()
        val result = HashMap<Int, MutableSet<Int>>()
        for (i in elements.indices) {
            val a = elements[i]
            for (j in i + 1 until elements.size) {
                val b = elements[j]
                if (isOccluding(a.bounds, b.bounds)) {
                    result.getOrPut(a.index) { mutableSetOf() }.add(b.index)
                    result.getOrPut(b.index) { mutableSetOf() }.add(a.index)
                }
            }
        }
        return result.mapValues { entry -> entry.value.sorted() }
    }

    /**
     * 判断两个范围是否构成相互遮挡。
     *
     * @param a 范围一
     * @param b 范围二
     * @return 构成遮挡时为 true
     * @author Joker.X
     */
    private fun isOccluding(a: Rect, b: Rect): Boolean {
        val inter = Rect(a)
        if (!inter.intersect(b)) return false
        val interArea = inter.width().toFloat() * inter.height()
        if (interArea <= 0f) return false
        val minArea = minOf(
            a.width().toFloat() * a.height(),
            b.width().toFloat() * b.height(),
        )
        if (minArea <= 0f) return false
        if (interArea / minArea < OVERLAP_THRESHOLD) return false
        // 同心嵌套按父子容器处理，不算遮挡。
        val dist = hypot(a.exactCenterX() - b.exactCenterX(), a.exactCenterY() - b.exactCenterY())
        val maxDim = maxOf(a.width(), b.width(), a.height(), b.height()).toFloat()
        return dist >= maxDim * CONCENTRIC_FACTOR
    }
}
