package com.joker.defthand.feature.ai.impl.runtime.voice

/**
 * 合并识别文本与输入框已有内容。
 *
 * 识别结果追加在开始识别前的文本之后：两侧都是英文或数字时补一个空格，中文与标点直接相连，
 * 避免出现「你好world」这类拼接。
 *
 * @param base 开始识别前的输入文本
 * @param addition 识别结果
 * @return 合并后的文本
 * @author Joker.X
 */
internal fun mergeVoiceText(base: String, addition: String): String {
    val additionText = addition.trim()
    if (additionText.isEmpty()) return base
    if (base.isBlank()) return additionText
    val tail = base.trimEnd()
    val needsSpace = !(tail.last().isCjkLike() && additionText.first().isCjkLike())
    return tail + (if (needsSpace) " " else "") + additionText
}

/**
 * 是否为中日韩文字或中文标点。
 *
 * @return 中文语境字符时为 true
 * @author Joker.X
 */
private fun Char.isCjkLike(): Boolean =
    this in '\u4E00'..'\u9FFF' ||
        this in '\u3400'..'\u4DBF' ||
        this in "，。！？；：、（）【】《》“”‘’…—"
