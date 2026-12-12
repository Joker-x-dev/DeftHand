package com.joker.defthand.core.accessibility

/**
 * 文本编辑规划。
 *
 * 输入控件以 UTF-16 偏移描述选区，部分控件在空文本时用 -1 表示尚未创建光标；
 * 规划器按 Android 选区语义计算一次真实键入后的文本与光标位置，调用方据此判断
 * 能否用键入替代整段写入，以及写入后的预期内容。
 *
 * @author Joker.X
 */
object TextEditPlanner {

    /**
     * 一次键入的结果。
     *
     * @param text 键入后的完整文本
     * @param cursor 键入后的光标位置，按 UTF-16 偏移计
     * @author Joker.X
     */
    data class Plan(
        val text: String,
        val cursor: Int,
    )

    /**
     * 判断当前编辑状态能否安全重建文本。
     *
     * 密码输入框、文本不可读、文本长度非法或选区越界时都不满足重建条件；
     * 空文本允许选区为 -1，表示控件尚未创建光标。
     *
     * @param password 输入框是否为密码框
     * @param textAvailable 文本是否可读取
     * @param textLength 文本长度
     * @param selectionStart 选区起点，按 UTF-16 偏移计
     * @param selectionEnd 选区终点，按 UTF-16 偏移计
     * @return 可以安全重建时为 true
     * @author Joker.X
     */
    fun canSafelyReconstruct(
        password: Boolean,
        textAvailable: Boolean,
        textLength: Int,
        selectionStart: Int,
        selectionEnd: Int,
    ): Boolean {
        if (password || !textAvailable || textLength < 0) return false
        if (selectionStart in 0..textLength && selectionEnd in 0..textLength) return true
        // 空输入控件的 -1 选区只表示尚无光标，插入点固定为 0
        return textLength == 0 && selectionStart <= 0 && selectionEnd <= 0
    }

    /**
     * 计算在选区处插入文本后的内容与光标位置。
     *
     * 选区越界且当前文本非空时无法确定插入点，返回 null；空文本的非法选区按插入点 0 处理。
     *
     * @param currentText 当前文本
     * @param insertedText 待插入文本
     * @param selectionStart 选区起点，按 UTF-16 偏移计
     * @param selectionEnd 选区终点，按 UTF-16 偏移计
     * @return 键入结果，无法确定插入点时为 null
     * @author Joker.X
     */
    fun insertAtSelection(
        currentText: String,
        insertedText: String,
        selectionStart: Int,
        selectionEnd: Int,
    ): Plan? {
        val selectionIsValid =
            selectionStart in 0..currentText.length && selectionEnd in 0..currentText.length
        if (!selectionIsValid && currentText.isNotEmpty()) return null
        val start = if (selectionIsValid) selectionStart else 0
        val end = if (selectionIsValid) selectionEnd else 0
        val lower = minOf(start, end)
        val upper = maxOf(start, end)
        return Plan(
            text = currentText.substring(0, lower) + insertedText + currentText.substring(upper),
            cursor = lower + insertedText.length,
        )
    }
}
