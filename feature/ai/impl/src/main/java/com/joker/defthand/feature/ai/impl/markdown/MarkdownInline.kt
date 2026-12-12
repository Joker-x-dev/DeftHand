package com.joker.defthand.feature.ai.impl.markdown

import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.parser.LinkMap

/**
 * 行内样式中随主题变化的部分。
 *
 * 它在后台构建富文本时就要确定，因此作为解析输入的一部分：主题切换会让缓存失效并重建。
 *
 * @param linkColor 链接颜色
 * @param codeBackground 行内代码底色
 * @param strongColor 强调文字颜色
 * @param codeColor 行内代码文字颜色
 * @author Joker.X
 */
@Immutable
internal data class MarkdownInlineStyle(
    val linkColor: Color,
    val codeBackground: Color,
    val strongColor: Color = Color.Unspecified,
    val codeColor: Color = Color.Unspecified,
) {
    companion object {

        /** 缺省行内样式：只用于不参与绘制的解析场景，颜色由主题样式覆盖。 */
        val Default = MarkdownInlineStyle(
            linkColor = Color.Unspecified,
            codeBackground = Color.Unspecified,
        )
    }
}

/**
 * 行内文本的转换结果，包含富文本与行内公式规格。
 *
 * @param text 已把公式替换为占位符的富文本
 * @param inlineMath 行内公式规格列表，与 [text] 中的占位符一一对应
 * @author Joker.X
 */
internal data class MarkdownInlineContent(
    val text: AnnotatedString,
    val inlineMath: List<InlineMathSpec> = emptyList(),
)

/**
 * 把一组行内节点转换为富文本与行内公式规格。
 *
 * GFM 自带的数学解析只在公式紧邻 ASCII 空白时产出 `INLINE_MATH` 元素；中文标点紧贴的
 * `，$x$，` 只会留下孤立的 `DOLLAR` 记号。因此公式识别统一放在文本层完成：先按常规
 * 规则构建富文本，再扫描美元符号定界符并把命中片段替换为占位符。这样两类写法得到一致处理，
 * 也避免与 GFM 已识别的公式重复登记。
 *
 * @param source 文档源码，节点偏移据此切片
 * @param links 终态解析得到的引用链接表，流式期间为 null
 * @param style 行内样式
 * @param mathCache 公式布局缓存，测试可注入假引擎
 * @author Joker.X
 */
internal class MarkdownInlineBuilder(
    val source: String,
    val links: LinkMap?,
    val style: MarkdownInlineStyle,
    private val mathCache: MarkdownMathLayoutCache = markdownMathLayoutCache,
) {

    /**
     * 构建一段富文本，同时把行内公式替换为占位符并登记规格。
     *
     * @param nodes 行内节点
     * @return 富文本与行内公式规格
     * @author Joker.X
     */
    fun build(nodes: List<ASTNode>): MarkdownInlineContent {
        val builder = AnnotatedString.Builder()
        val state = MarkdownLineState()
        builder.appendMarkdownNodes(builder = this, nodes = nodes, parent = null, state = state)
        val plain = builder.toAnnotatedString().trimTrailingMarkdownWhitespace()
        return replaceInlineMath(plain)
    }

    /**
     * 扫描富文本中的行内公式定界符，把命中片段替换为占位符。
     *
     * 跳过 `$$`（块级公式）、反斜杠转义的美元符号与货币表达式；排版失败的公式保留原文。
     *
     * @param text 原始富文本
     * @return 替换后的富文本与公式规格
     * @author Joker.X
     */
    private fun replaceInlineMath(text: AnnotatedString): MarkdownInlineContent {
        val raw = text.text
        if (raw.indexOf('$') < 0) return MarkdownInlineContent(text)

        val specs = mutableListOf<InlineMathSpec>()
        val output = AnnotatedString.Builder()
        var cursor = 0
        var index = 0
        while (index < raw.length) {
            if (raw[index] == '\\' && index + 1 < raw.length) {
                index += 2
                continue
            }
            if (raw[index] != '$') {
                index += 1
                continue
            }
            // 块级定界符 `$$` 不在这里处理。
            if (index + 1 < raw.length && raw[index + 1] == '$') {
                index += 2
                continue
            }
            val close = findInlineMathClose(raw, index + 1)
            if (close == null) {
                index += 1
                continue
            }
            val latex = raw.substring(index + 1, close).trim()
            val rawSource = raw.substring(index, close + 1)
            if (latex.isEmpty() || isCurrency(latex)) {
                index = close + 1
                continue
            }
            val displayList = mathCache.layout(latex, displayMode = false)
            if (displayList == null || displayList.items.isEmpty()) {
                // 排版失败或引擎产出空显示列表：完整保留带定界符的原文，
                // 不生成占位符，避免留下宽度为零、内容却溢出的框。
                index = close + 1
                continue
            }
            output.append(text.subSequence(cursor, index))
            val id = INLINE_MATH_ID_PREFIX + specs.size
            val rangeStart = output.length
            val alternateText = rawSource.replace("\r\n", " ").replace('\n', ' ')
            output.appendInlineContent(id = id, alternateText = alternateText)
            val rangeEnd = output.length
            specs += InlineMathSpec(
                id = id,
                latex = latex,
                rawSource = rawSource,
                displayList = displayList,
                rangeStart = rangeStart,
                rangeEnd = rangeEnd,
            )
            cursor = close + 1
            index = close + 1
        }
        if (specs.isEmpty()) return MarkdownInlineContent(text)
        output.append(text.subSequence(cursor, raw.length))
        return MarkdownInlineContent(text = output.toAnnotatedString(), inlineMath = specs)
    }

    /**
     * 从指定位置起寻找行内公式的闭合美元符号。
     *
     * 公式不得跨空行；闭合符不能是 `$$` 的一部分，也不能紧跟在空白之后。
     *
     * @param raw 原始文本
     * @param from 公式内容起点
     * @return 闭合美元符号下标，未找到时为 null
     * @author Joker.X
     */
    private fun findInlineMathClose(raw: String, from: Int): Int? {
        var index = from
        while (index < raw.length) {
            val char = raw[index]
            when {
                char == '\n' && isBlankLineAfter(raw, index) -> return null
                char == '\\' -> index += 2
                char == '$' -> {
                    val closes = raw.getOrNull(index + 1) != '$' &&
                        index > from &&
                        !raw[index - 1].isWhitespace() &&
                        raw.substring(from, index).isNotBlank()
                    if (closes) return index
                    index += 1
                }
                else -> index += 1
            }
        }
        return null
    }

    /**
     * 判断公式内容是否为货币金额（如 4、1,234），避免把 `$4` 误判为公式。
     *
     * @param latex 公式内容
     * @return 是纯数字金额时为 true
     * @author Joker.X
     */
    private fun isCurrency(latex: String): Boolean {
        val first = latex.firstOrNull() ?: return true
        return first.isDigit() && latex.all { it.isDigit() || it == ',' || it == '.' }
    }

    /**
     * 判断换行之后是否紧跟空行。
     *
     * @param raw 原始文本
     * @param newline 换行符下标
     * @return 下一行为空白时为 true
     * @author Joker.X
     */
    private fun isBlankLineAfter(raw: String, newline: Int): Boolean {
        val nextEnd = raw.indexOf('\n', newline + 1).let { if (it < 0) raw.length else it }
        return raw.substring(newline + 1, nextEnd).isBlank()
    }

    private companion object {

        /** 行内公式占位符标识前缀。 */
        const val INLINE_MATH_ID_PREFIX = "inline_math_"
    }
}

/**
 * 构建行内文本的唯一入口，保证段落、标题与表格单元格规则一致。
 *
 * @param nodes 行内节点
 * @param source 文档源码
 * @param links 引用链接表
 * @param style 行内样式
 * @param mathCache 公式布局缓存
 * @return 富文本与行内公式规格
 * @author Joker.X
 */
internal fun inlineText(
    nodes: List<ASTNode>,
    source: String,
    links: LinkMap?,
    style: MarkdownInlineStyle,
    mathCache: MarkdownMathLayoutCache = markdownMathLayoutCache,
): MarkdownInlineContent = MarkdownInlineBuilder(source, links, style, mathCache).build(nodes)