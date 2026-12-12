package com.joker.defthand.feature.ai.impl.runtime.util
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * Token 估算器。
 *
 * 粗略估算文本 token 数：中日韩字符约 1 字 = 1 token，其余字符约 4 字 = 1 token。
 * 比统一的"字符 / 4"更贴近中文场景，避免低估导致上下文超出。
 *
 * @author Joker.X
 */
object TokenEstimator {

    /**
     * 估算单段文本的 token 数。
     *
     * @param text 文本
     * @return 估算 token 数
     * @author Joker.X
     */
    fun estimate(text: String): Int {
        if (text.isEmpty()) return 0
        var cjk = 0
        var other = 0
        for (char in text) {
            if (isCjk(char)) cjk++ else other++
        }
        return cjk + other / 4 + 1
    }

    /**
     * 估算多段文本的 token 总数。
     *
     * @param texts 文本集合
     * @return 估算 token 数
     * @author Joker.X
     */
    fun estimateAll(texts: Iterable<String>): Int = texts.sumOf { estimate(it) }

    /**
     * 判断字符是否属于中日韩范围。
     *
     * @param char 字符
     * @return 属于时为 true
     * @author Joker.X
     */
    private fun isCjk(char: Char): Boolean {
        val code = char.code
        return (code in 0x4E00..0x9FFF) || // CJK 统一表意
            (code in 0x3400..0x4DBF) || // 扩展 A
            (code in 0x3000..0x303F) || // CJK 标点
            (code in 0xFF00..0xFFEF) || // 全角
            (code in 0x3040..0x30FF) // 平假名 / 片假名
    }
}