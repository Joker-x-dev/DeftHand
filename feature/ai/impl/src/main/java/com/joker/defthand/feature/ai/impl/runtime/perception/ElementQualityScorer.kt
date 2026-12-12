package com.joker.defthand.feature.ai.impl.runtime.perception

/**
 * 元素表质量评分。
 *
 * 用于判断当前界面是否适合走纯文本元素表路径：元素过少、缺少文本或几乎不可点击时，
 * 视为信息不足，需要升级到视觉路径。
 *
 * @author Joker.X
 */
object ElementQualityScorer {

    /**
     * 计算元素表质量分。
     *
     * @param elements 元素列表
     * @return 0..1 的质量分，越高越适合文本路径
     * @author Joker.X
     */
    fun score(elements: List<ScreenElement>): Float {
        if (elements.isEmpty()) return 0f
        val labelRatio = elements.count { it.label.isNotBlank() }.toFloat() / elements.size
        val clickableRatio = elements.count { it.clickable }.toFloat() / elements.size
        val density = (elements.size / 20f).coerceAtMost(1f)
        return labelRatio * 0.5f + clickableRatio * 0.3f + density * 0.2f
    }
}