package com.joker.defthand.feature.ai.impl.markdown

import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.em
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.flavours.gfm.GFMElementTypes
import org.intellij.markdown.flavours.gfm.GFMTokenTypes

/** 这些节点的记号子节点是已被消费的真正分隔符，不参与宽松配对。 */
internal val REAL_EMPHASIS_TYPES = setOf(
    MarkdownElementTypes.STRONG,
    MarkdownElementTypes.EMPH,
    GFMElementTypes.STRIKETHROUGH,
)

/**
 * 一对被重新解释为样式的兄弟节点区间。
 *
 * 两端记号自身不输出文本。
 *
 * @param contentStart 内容起始下标
 * @param contentEnd 内容结束下标，不含
 * @param nextIndex 下一段的起始下标
 * @param style 应用到内容上的行内样式
 * @param padSpaces 是否在内容两侧补空格，行内代码底色需要撑开
 * @author Joker.X
 */
internal class LooseInlinePair(
    val contentStart: Int,
    val contentEnd: Int,
    val nextIndex: Int,
    val style: SpanStyle,
    val padSpaces: Boolean = false,
)

/**
 * 宽松配对同一级的行内记号。
 *
 * @param nodes 兄弟节点
 * @param builder 节点构建器，用于读取行内样式
 * @return 以起点下标为键的配对结果
 * @author Joker.X
 */
internal fun pairLooseInline(
    nodes: List<ASTNode>,
    builder: MarkdownInlineBuilder,
): Map<Int, LooseInlinePair> = pairLooseDelimiters(nodes, builder) + pairLooseKbdTags(nodes, builder)

/**
 * 配对落单的星号、波浪线与行内强调记号。
 *
 * @param nodes 兄弟节点
 * @param builder 节点构建器
 * @return 配对结果
 * @author Joker.X
 */
private fun pairLooseDelimiters(
    nodes: List<ASTNode>,
    builder: MarkdownInlineBuilder,
): Map<Int, LooseInlinePair> {
    data class Run(val start: Int, val char: Char, val length: Int)

    val runs = mutableListOf<Run>()
    var index = 0
    while (index < nodes.size) {
        val char = when (nodes[index].type) {
            MarkdownTokenTypes.EMPH -> '*'
            GFMTokenTypes.TILDE -> '~'
            else -> null
        }
        if (char == null) {
            index += 1
            continue
        }
        var end = index
        while (end + 1 < nodes.size && nodes[end + 1].type == nodes[index].type) end += 1
        val length = end - index + 1
        // 单个星号配对为斜体、双星号配对为粗体、双波浪线配对为删除线；单个波浪线常见于路径，不配对。
        val eligible = if (char == '*') length <= 2 else length == 2
        if (eligible) runs += Run(index, char, length)
        index = end + 1
    }

    fun ASTNode?.isBlankLike(): Boolean = when (this?.type) {
        null -> true
        MarkdownTokenTypes.WHITE_SPACE,
        MarkdownTokenTypes.EOL,
        MarkdownTokenTypes.HARD_LINE_BREAK,
        -> true

        else -> text(builder.source).isBlank()
    }

    val openers = ArrayDeque<Run>()
    val pairs = mutableMapOf<Int, LooseInlinePair>()
    for (run in runs) {
        val canOpen = !nodes.getOrNull(run.start + run.length).isBlankLike()
        val canClose = !nodes.getOrNull(run.start - 1).isBlankLike()
        val opener = if (canClose) {
            openers.lastOrNull { it.char == run.char && it.length == run.length }
        } else {
            null
        }
        if (opener != null) {
            openers.remove(opener)
            val style = when {
                run.char == '~' -> SpanStyle(textDecoration = TextDecoration.LineThrough)
                run.length == 2 -> SpanStyle(
                    fontWeight = FontWeight.Bold,
                    color = builder.style.strongColor,
                )

                else -> SpanStyle(fontStyle = FontStyle.Italic)
            }
            pairs[opener.start] = LooseInlinePair(
                contentStart = opener.start + opener.length,
                contentEnd = run.start,
                nextIndex = run.start + run.length,
                style = style,
            )
        } else if (canOpen) {
            openers.addLast(run)
        }
    }
    return pairs
}

/**
 * 配对聊天输出里常见的行内键盘标签。
 *
 * 配对后按行内代码样式显示内容。
 *
 * @param nodes 兄弟节点
 * @param builder 节点构建器
 * @return 配对结果
 * @author Joker.X
 */
private fun pairLooseKbdTags(
    nodes: List<ASTNode>,
    builder: MarkdownInlineBuilder,
): Map<Int, LooseInlinePair> {
    val open = ArrayDeque<Int>()
    val pairs = mutableMapOf<Int, LooseInlinePair>()
    nodes.forEachIndexed { index, node ->
        if (node.type != MarkdownTokenTypes.HTML_TAG) return@forEachIndexed
        val tag = node.text(builder.source)
        when {
            KBD_OPEN.matches(tag) -> open.addLast(index)
            KBD_CLOSE.matches(tag) && open.isNotEmpty() -> {
                val start = open.removeLast()
                if (start + 1 < index) {
                    pairs[start] = LooseInlinePair(
                        contentStart = start + 1,
                        contentEnd = index,
                        nextIndex = index + 1,
                        style = SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 0.87.em,
                            color = builder.style.codeColor,
                            background = builder.style.codeBackground,
                        ),
                        padSpaces = true,
                    )
                }
            }
        }
    }
    return pairs
}

/** 行内键盘标签起始标记。 */
private val KBD_OPEN = Regex("""<kbd\s*>""", RegexOption.IGNORE_CASE)

/** 行内键盘标签结束标记。 */
private val KBD_CLOSE = Regex("""</kbd\s*>""", RegexOption.IGNORE_CASE)
