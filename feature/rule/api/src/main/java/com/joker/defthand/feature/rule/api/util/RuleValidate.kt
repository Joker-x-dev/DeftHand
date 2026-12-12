package com.joker.defthand.feature.rule.api.util

/**
 * 规则配置中的包名与界面名校验。
 *
 * 排除配置由用户以文本形式维护，非法行需要被忽略而不是污染匹配数据。
 *
 * @author Joker.X
 */

/**
 * 判断是否为合法应用包名。
 *
 * 规则与 Android 构建要求一致：至少包含一个点，每段以字母开头，其余字符为字母、数字或下划线。
 *
 * @return 合法时为 true
 * @author Joker.X
 */
fun String.isValidAppId(): Boolean {
    if (!contains('.')) return false
    if (!first().isAsciiLetter()) return false
    var index = 0
    while (index < length) {
        val char = this[index]
        if (char == '.') {
            index++
            if (getOrNull(index)?.isAsciiLetter() != true) return false
        } else if (!char.isAsciiVar()) {
            return false
        }
        index++
    }
    return true
}

/**
 * 判断是否为合法界面名。
 *
 * @return 合法时为 true
 * @author Joker.X
 */
fun String.isValidActivityId(): Boolean {
    if (isEmpty()) return false
    var index = 0
    while (index < length) {
        val char = this[index]
        if (char == '.') {
            index++
            if (getOrNull(index)?.isAsciiClassVar() == false) return false
        } else if (!char.isAsciiClassVar()) {
            return false
        }
        index++
    }
    return true
}

/** 判断是否为 ASCII 字母。 */
private fun Char.isAsciiLetter(): Boolean = this in 'a'..'z' || this in 'A'..'Z'

/** 判断是否为 ASCII 变量字符。 */
private fun Char.isAsciiVar(): Boolean = isAsciiLetter() || this in '0'..'9' || this == '_'

/** 判断是否为 ASCII 类名变量字符。 */
private fun Char.isAsciiClassVar(): Boolean = isAsciiVar() || this == '$'
