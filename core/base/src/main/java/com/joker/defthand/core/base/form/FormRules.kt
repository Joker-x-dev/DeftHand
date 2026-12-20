package com.joker.defthand.core.base.form

/** 与界面和错误文案无关的字段规则，跨字段条件由业务校验器决定。 */
object FormRules {
    /**
     * @param value 输入原文
     * @param minLength 最少字符数
     * @param optional 空字符串是否允许跳过校验
     * @return 非空白且达到长度要求，或允许留空
     */
    fun validText(value: String, minLength: Int = 1, optional: Boolean = false): Boolean =
        (optional && value.isEmpty()) || (value.isNotBlank() && value.length >= minLength)

    /**
     * @param value 输入原文
     * @param pattern 由业务提供的格式
     * @return 空白选填项或清理首尾空白后符合格式
     */
    fun optionalPattern(value: String, pattern: Regex): Boolean =
        value.isBlank() || pattern.matches(value.trim())

    /**
     * 解析整数字段并限制取值范围，空值是否允许由调用方决定。
     * @param value 输入原文
     * @param range 包含两端的有效范围
     * @return 合法整数，格式错误、溢出或越界时为空
     */
    fun integerInRange(value: String, range: IntRange): Int? =
        value.trim().toIntOrNull()?.takeIf { it in range }

    /**
     * @param rows 按显示顺序排列的动态文本
     * @return 忽略空白行、去除首尾空白后所有重复项的稳定标识
     */
    fun <K> duplicateKeys(rows: Map<K, String>): List<K> {
        val counts = rows.values.groupingBy { it.trim() }.eachCount()
        return rows.keys.filter { key ->
            val text = rows.getValue(key).trim()
            text.isNotEmpty() && counts.getValue(text) > 1
        }
    }
}
