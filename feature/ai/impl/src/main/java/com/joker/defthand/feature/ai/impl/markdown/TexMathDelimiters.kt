package com.joker.defthand.feature.ai.impl.markdown

/**
 * 模型常用 LaTeX 的圆括号与方括号公式定界符，GFM 不认识它们，反斜杠会被当作转义吃掉。
 *
 * 解析前把成对的定界符等长替换为 GFM 支持的美元符号定界符：源码偏移不变，块缓存、显现
 * 标识和流式快照都不受影响。只替换能确认的公式：跳过代码块与行内代码，不跨空行；
 * 方括号公式必须独占一行，以免把 Markdown 转义的方括号误判为公式。未闭合的定界符保持原文。
 *
 * @author Joker.X
 */
internal object TexMathDelimiters {

    /**
     * 归一化公式定界符。
     *
     * @param source 原始内容
     * @return 归一化后的内容
     * @author Joker.X
     */
    fun normalize(source: String): String {
        if ("\\(" !in source && "\\[" !in source) return source
        val output = StringBuilder(source)
        var fence: String? = null
        var lineStart = 0
        var index = 0
        while (index < source.length) {
            val char = source[index]
            // 先消费换行，保证围栏分支跳到行尾时游标一定前进。
            if (char == '\n') {
                index += 1
                lineStart = index
                continue
            }

            if (index == lineStart) {
                val lineEnd = source.indexOf('\n', index).let { if (it < 0) source.length else it }
                val marker = fenceMarker(source.substring(index, lineEnd))
                val open = fence
                if (open == null && marker != null) {
                    fence = marker
                } else if (open != null && marker != null && marker.first() == open.first() &&
                    marker.length >= open.length && source.substring(index, lineEnd).trim() == marker
                ) {
                    fence = null
                    index = lineEnd
                    continue
                }
                if (fence != null) {
                    index = lineEnd
                    continue
                }
            }
            when {
                char == '\u0060' -> {
                    val run = source.runLength(index, '\u0060')
                    index = codeSpanEnd(source, index + run, run) ?: (index + run)
                }
                char == '\\' && source.getOrNull(index + 1) == '(' -> {
                    val close = findClose(source, index + 2, ')')
                    if (close == null) {
                        index += 2
                    } else {
                        output.replaceDelimiters(index, close)
                        index = close + 2
                    }
                }
                char == '\\' && source.getOrNull(index + 1) == '[' && source.isLineStart(lineStart, index) -> {
                    val close = findClose(source, index + 2, ']')?.takeIf { source.isLineEnd(it + 2) }
                    if (close == null) {
                        index += 2
                    } else {
                        output.replaceDelimiters(index, close)
                        index = close + 2
                    }
                }
                // 其余反斜杠转义（包括双反斜杠）整体跳过，避免把转义后的圆括号当成定界符。
                char == '\\' -> index += 2
                else -> index += 1
            }
        }
        return output.toString()
    }

    /**
     * 在下一个空行之前寻找未转义的结束定界符。
     *
     * @param source 原始内容
     * @param from 起始下标
     * @param closer 结束定界符字符
     * @return 结束定界符位置，未找到时为 null
     * @author Joker.X
     */
    private fun findClose(source: String, from: Int, closer: Char): Int? {
        var index = from
        while (index < source.length - 1) {
            when {
                source[index] == '\n' && source.isBlankLineAfter(index) -> return null
                source[index] == '\\' && source[index + 1] == closer ->
                    return index.takeIf { source.substring(from, index).isNotBlank() }
                source[index] == '\\' -> index += 2
                else -> index += 1
            }
        }
        return null
    }

    /**
     * 寻找行内代码的闭合反引号串。
     *
     * @param source 原始内容
     * @param from 内容起点
     * @param run 起始反引号串长度
     * @return 闭合后的下标，未闭合时为 null
     * @author Joker.X
     */
    private fun codeSpanEnd(source: String, from: Int, run: Int): Int? {
        var index = from
        while (index < source.length) {
            when {
                source[index] == '\n' && source.isBlankLineAfter(index) -> return null
                source[index] == '\u0060' -> {
                    val length = source.runLength(index, '\u0060')
                    if (length == run) return index + length
                    index += length
                }
                else -> index += 1
            }
        }
        return null
    }

    /**
     * 等长替换一对公式定界符。
     *
     * @param open 起始定界符位置
     * @param close 结束定界符位置
     * @author Joker.X
     */
    private fun StringBuilder.replaceDelimiters(open: Int, close: Int) {
        replace(open, open + 2, "$$")
        replace(close, close + 2, "$$")
    }

    /**
     * 读取行首围栏标记。
     *
     * @param line 单行内容
     * @return 围栏标记，非围栏行时为 null
     * @author Joker.X
     */
    private fun fenceMarker(line: String): String? {
        val trimmed = line.trimStart(' ')
        if (line.length - trimmed.length > 3) return null
        val char = trimmed.firstOrNull()?.takeIf { it == '\u0060' || it == '~' } ?: return null
        val run = trimmed.runLength(0, char)
        return if (run >= 3) char.toString().repeat(run) else null
    }

    /**
     * 统计连续重复字符的长度。
     *
     * @param start 起始下标
     * @param char 目标字符
     * @return 连续长度
     * @author Joker.X
     */
    private fun String.runLength(start: Int, char: Char): Int {
        var end = start
        while (end < length && this[end] == char) end += 1
        return end - start
    }

    /**
     * 判断下标之前是否只有空白。
     *
     * @param lineStart 行首下标
     * @param index 当前下标
     * @return 位于行首时为 true
     * @author Joker.X
     */
    private fun String.isLineStart(lineStart: Int, index: Int): Boolean =
        substring(lineStart, index).isBlank()

    /**
     * 判断下标之后是否只有空白。
     *
     * @param index 当前下标
     * @return 位于行尾时为 true
     * @author Joker.X
     */
    private fun String.isLineEnd(index: Int): Boolean {
        val lineEnd = indexOf('\n', index).let { if (it < 0) length else it }
        return substring(index, lineEnd).isBlank()
    }

    /**
     * 判断换行之后是否紧跟空行。
     *
     * @param newline 换行符下标
     * @return 下一行为空白时为 true
     * @author Joker.X
     */
    private fun String.isBlankLineAfter(newline: Int): Boolean {
        val nextEnd = indexOf('\n', newline + 1).let { if (it < 0) length else it }
        return substring(newline + 1, nextEnd).isBlank()
    }
}
