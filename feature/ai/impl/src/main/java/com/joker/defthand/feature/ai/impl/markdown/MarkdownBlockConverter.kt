package com.joker.defthand.feature.ai.impl.markdown

import androidx.compose.ui.text.AnnotatedString
import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.flavours.gfm.GFMElementTypes
import org.intellij.markdown.flavours.gfm.GFMTokenTypes
import org.intellij.markdown.parser.LinkMap

/**
 * 语法树到块模型的转换器。
 *
 * @param source 文档源码
 * @param links 引用链接表
 * @param style 行内样式
 * @param mathCache 公式布局缓存
 * @author Joker.X
 */
internal class BlockConverter(
    private val source: String,
    private val links: LinkMap?,
    private val style: MarkdownInlineStyle,
    private val mathCache: MarkdownMathLayoutCache = markdownMathLayoutCache,
) {

    /**
     * 转换单个块节点。
     *
     * @param node 语法树节点
     * @return 块模型，不参与渲染的节点为 null
     */
    fun convert(node: ASTNode): MarkdownBlock? = when (node.type) {
        MarkdownTokenTypes.EOL,
        MarkdownTokenTypes.WHITE_SPACE,
        MarkdownTokenTypes.BLOCK_QUOTE,
        MarkdownElementTypes.LINK_DEFINITION,
        -> null

        MarkdownElementTypes.PARAGRAPH -> paragraph(node)
        MarkdownElementTypes.ATX_1 -> heading(node, 1, MarkdownTokenTypes.ATX_CONTENT)
        MarkdownElementTypes.ATX_2 -> heading(node, 2, MarkdownTokenTypes.ATX_CONTENT)
        MarkdownElementTypes.ATX_3 -> heading(node, 3, MarkdownTokenTypes.ATX_CONTENT)
        MarkdownElementTypes.ATX_4 -> heading(node, 4, MarkdownTokenTypes.ATX_CONTENT)
        MarkdownElementTypes.ATX_5 -> heading(node, 5, MarkdownTokenTypes.ATX_CONTENT)
        MarkdownElementTypes.ATX_6 -> heading(node, 6, MarkdownTokenTypes.ATX_CONTENT)
        MarkdownElementTypes.SETEXT_1 -> heading(node, 1, MarkdownTokenTypes.SETEXT_CONTENT)
        MarkdownElementTypes.SETEXT_2 -> heading(node, 2, MarkdownTokenTypes.SETEXT_CONTENT)
        MarkdownElementTypes.CODE_FENCE -> codeFence(node)
        MarkdownElementTypes.CODE_BLOCK -> indentedCode(node)
        MarkdownElementTypes.BLOCK_QUOTE -> MarkdownQuote(node.startOffset, children(node))
        GFMElementTypes.ALERT -> alert(node)
        MarkdownElementTypes.UNORDERED_LIST -> list(node, ordered = false)
        MarkdownElementTypes.ORDERED_LIST -> list(node, ordered = true)
        GFMElementTypes.TABLE -> table(node)
        MarkdownTokenTypes.HORIZONTAL_RULE -> MarkdownRule(node.startOffset)
        // 未支持的块（HTML 块等）按原文显示：宁可露出标记，也不能让内容凭空消失。
        else -> raw(node)
    }

    /**
     * 转换全部子节点。
     *
     * @param node 父节点
     * @return 子块列表
     */
    private fun children(node: ASTNode): List<MarkdownBlock> = node.children.mapNotNull(::convert)

    /**
     * 转换段落。
     *
     * @param node 段落节点
     * @return 段落或公式块，没有可见文字时为 null
     */
    private fun paragraph(node: ASTNode): MarkdownBlock? {
        val meaningful = node.children.filterNot { it.isWhitespaceLike() }
        val math = meaningful.singleOrNull()?.takeIf {
            it.type == GFMElementTypes.BLOCK_MATH && !isInlineParenthesisMath(it)
        }
        if (math != null) {
            return blockMath(math, blockOffset = node.startOffset)
        }
        val content = inlineMathContent(node.children)
        return if (content.text.isEmpty()) null else MarkdownParagraph(node.startOffset, content.text, content.inlineMath)
    }

    /**
     * 转换标题。
     *
     * @param node 标题节点
     * @param level 标题层级
     * @param contentType 内容子节点类型
     * @return 标题块
     */
    private fun heading(node: ASTNode, level: Int, contentType: IElementType): MarkdownBlock {
        val content = node.child(contentType)?.children.orEmpty()
        val inlineContent = inlineMathContent(content)
        return MarkdownHeading(node.startOffset, level, inlineContent.text, inlineContent.inlineMath)
    }

    /**
     * 转换围栏代码块。
     *
     * 围栏内容由内容行与换行交替组成；列表或引用里的缩进是独立的空白节点，属于外层结构，拼接时跳过。
     *
     * @param node 围栏节点
     * @return 代码块
     */
    private fun codeFence(node: ASTNode): MarkdownBlock {
        val language = node.child(MarkdownTokenTypes.FENCE_LANG)
            ?.text()?.trim()?.substringBefore(' ')?.takeIf(String::isNotEmpty)
        val body = StringBuilder()
        var inBody = false
        for (child in node.children) {
            when (child.type) {
                MarkdownTokenTypes.CODE_FENCE_END -> break
                MarkdownTokenTypes.EOL -> if (inBody) body.append('\n') else inBody = true
                MarkdownTokenTypes.CODE_FENCE_CONTENT -> if (inBody) body.append(child.text())
            }
        }
        if (body.endsWith('\n')) body.setLength(body.length - 1)
        return MarkdownCode(node.startOffset, language, AnnotatedString(body.toString()))
    }

    /**
     * 转换缩进代码块。
     *
     * @param node 代码块节点
     * @return 代码块
     */
    private fun indentedCode(node: ASTNode): MarkdownBlock {
        val body = buildString {
            node.children.forEach { child ->
                when (child.type) {
                    MarkdownTokenTypes.CODE_LINE -> append(child.text().removeIndent(4))
                    MarkdownTokenTypes.EOL -> append('\n')
                }
            }
        }.trimEnd('\n')
        return MarkdownCode(node.startOffset, language = null, text = AnnotatedString(body))
    }

    /**
     * 转换提示块。
     *
     * @param node 提示节点
     * @return 提示块
     */
    private fun alert(node: ASTNode): MarkdownBlock {
        val title = node.child(GFMTokenTypes.ALERT_TITLE)?.text().orEmpty()
        val kind = when (title.removeSurrounding("[!", "]").uppercase()) {
            "TIP" -> MarkdownAlertKind.Tip
            "IMPORTANT" -> MarkdownAlertKind.Important
            "WARNING" -> MarkdownAlertKind.Warning
            "CAUTION" -> MarkdownAlertKind.Caution
            else -> MarkdownAlertKind.Note
        }
        val blocks = node.children.filterNot { it.type == GFMTokenTypes.ALERT_TITLE }.mapNotNull(::convert)
        return MarkdownAlert(node.startOffset, kind, blocks)
    }

    /**
     * 转换列表。
     *
     * @param node 列表节点
     * @param ordered 是否为有序列表
     * @return 列表块
     */
    private fun list(node: ASTNode, ordered: Boolean): MarkdownBlock {
        val itemNodes = node.children.filter { it.type == MarkdownElementTypes.LIST_ITEM }
        val start = if (ordered) {
            itemNodes.firstOrNull()?.child(MarkdownTokenTypes.LIST_NUMBER)
                ?.text()?.takeWhile(Char::isDigit)?.toIntOrNull() ?: 1
        } else {
            null
        }
        val items = itemNodes.mapIndexed { index, item ->
            val blocks = item.children.mapNotNull { child ->
                when (child.type) {
                    MarkdownTokenTypes.LIST_BULLET,
                    MarkdownTokenTypes.LIST_NUMBER,
                    GFMTokenTypes.CHECK_BOX,
                    -> null
                    else -> convert(child)
                }
            }
            MarkdownListItem(
                offset = item.startOffset,
                number = start?.plus(index),
                checked = item.child(GFMTokenTypes.CHECK_BOX)?.text()?.let { box -> 'x' in box || 'X' in box },
                blocks = blocks,
                markerRevealKey = blocks.firstRevealKey(),
            )
        }
        val loose = node.hasBlankLine() || itemNodes.any { it.hasBlankLine() }
        return MarkdownList(node.startOffset, ordered, loose, items)
    }

    /**
     * 转换表格。
     *
     * GFM 规则：多余的单元格丢弃，缺少的补空，所有行与表头列数一致。
     *
     * @param node 表格节点
     * @return 表格块，缺少表头时为 null
     */
    private fun table(node: ASTNode): MarkdownBlock? {
        val header = node.child(GFMElementTypes.HEADER)?.cells() ?: return null
        val columns = header.size
        val alignments = node.children
            .firstOrNull { it.type == GFMTokenTypes.TABLE_SEPARATOR && '-' in it.text() }
            ?.text()?.parseAlignments(columns)
            ?: List(columns) { MarkdownColumnAlign.Start }
        val rows = node.children.filter { it.type == GFMElementTypes.ROW }.map { row ->
            val cells = row.cells()
            List(columns) { column ->
                cells.getOrNull(column) ?: MarkdownTableCell(row.endOffset, AnnotatedString(""), emptyList())
            }
        }
        return MarkdownTable(node.startOffset, alignments, header, rows)
    }

    /**
     * 读取表格单元格。
     *
     * @return 单元格列表
     */
    private fun ASTNode.cells(): List<MarkdownTableCell> = children
        .filter { it.type == GFMTokenTypes.CELL }
        .map { cell ->
            val content = inlineMathContent(cell.children)
            MarkdownTableCell(cell.startOffset, content.text, content.inlineMath)
        }

    /**
     * 把未支持的节点按原文段落显示。
     *
     * @param node 节点
     * @return 段落块，空白内容为 null
     */
    private fun raw(node: ASTNode): MarkdownBlock? {
        val text = node.text().trim()
        return if (text.isEmpty()) null else MarkdownParagraph(node.startOffset, AnnotatedString(text), emptyList())
    }

    /**
     * 将行内节点转换为富文本与行内公式规格。
     *
     * @param nodes 行内节点
     * @return 富文本与行内公式规格
     */
    private fun inlineMathContent(nodes: List<ASTNode>): MarkdownInlineContent =
        inlineText(nodes, source, links, style, mathCache)

    /**
     * 判断公式节点是否为圆括号行内公式（需单独处理）。
     *
     * @param node 公式节点
     * @return 是否为圆括号行内公式
     */
    private fun isInlineParenthesisMath(node: ASTNode): Boolean {
        val openDollar = node.children.firstOrNull { it.type == GFMTokenTypes.DOLLAR } ?: return false
        return openDollar.startOffset + 2 <= source.length &&
            source.startsWith("\\(", openDollar.startOffset)
    }

    /**
     * 从段落节点中提取块级公式。
     *
     * @param node 块级公式节点
     * @param blockOffset 块在源码中的起始偏移
     * @return 块级公式块，空源码时返回 null
     */
    private fun blockMath(node: ASTNode, blockOffset: Int = node.startOffset): MarkdownBlock? {
        val latex = extractBlockMathLatex(node) ?: return null
        val displayList = mathCache.layout(latex, displayMode = true)
        return MarkdownMath(
            offset = blockOffset,
            latex = latex,
            rawSource = node.text(),
            displayList = displayList,
        )
    }

    /**
     * 提取块级公式的 LaTeX 源码，剥离外层引用与列表标记。
     *
     * @param node 块级公式节点
     * @return LaTeX 源码，空时返回 null
     */
    private fun extractBlockMathLatex(node: ASTNode): String? {
        val children = node.children
        val openIdx = children.indexOfFirst { it.type == GFMTokenTypes.DOLLAR }
        val closeIdx = children.indexOfLast { it.type == GFMTokenTypes.DOLLAR }
        if (openIdx < 0 || closeIdx <= openIdx) {
            return node.text().trim().takeIf(String::isNotEmpty)
        }
        val builder = StringBuilder()
        for (index in (openIdx + 1) until closeIdx) {
            val child = node.children[index]
            when (child.type) {
                MarkdownTokenTypes.BLOCK_QUOTE,
                MarkdownTokenTypes.LIST_BULLET,
                MarkdownTokenTypes.LIST_NUMBER,
                GFMTokenTypes.CHECK_BOX,
                -> Unit
                MarkdownTokenTypes.EOL -> builder.append('\n')
                else -> builder.append(child.text())
            }
        }
        return builder.toString().trim('\n', '\r', ' ', '\t').takeIf(String::isNotEmpty)
    }

    /**
     * 按源码偏移读取节点原文。
     *
     * @return 节点原文
     */
    private fun ASTNode.text(): String = source.substring(startOffset, endOffset)

    /**
     * 判断节点内是否存在空行。
     *
     * 两个连续换行即源码中的空行；出现在列表项之间或内部时该列表为松散列表，末尾空行不计入。
     *
     * @return 存在空行时为 true
     */
    private fun ASTNode.hasBlankLine(): Boolean {
        val lastContent = children.indexOfLast { it.type != MarkdownTokenTypes.EOL }
        return (1..lastContent).any { index ->
            children[index - 1].type == MarkdownTokenTypes.EOL && children[index].type == MarkdownTokenTypes.EOL
        }
    }

    /**
     * 是否为可忽略的空白节点。
     *
     * @return 空白或换行节点为 true
     */
    private fun ASTNode.isWhitespaceLike(): Boolean =
        type == MarkdownTokenTypes.WHITE_SPACE || type == MarkdownTokenTypes.EOL
}

/**
 * 解析表格列对齐方式。
 *
 * @param columns 列数
 * @return 每列对齐方式
 */
private fun String.parseAlignments(columns: Int): List<MarkdownColumnAlign> {
    val specs = trim().removePrefix("|").removeSuffix("|").split('|').map(String::trim)
    return List(columns) { index ->
        val spec = specs.getOrNull(index).orEmpty()
        when {
            spec.startsWith(':') && spec.endsWith(':') -> MarkdownColumnAlign.Center
            spec.endsWith(':') -> MarkdownColumnAlign.End
            else -> MarkdownColumnAlign.Start
        }
    }
}

/**
 * 去掉最多指定数量的行首缩进空格。
 *
 * @param max 最多去掉的空格数
 * @return 去掉缩进后的文本
 */
private fun String.removeIndent(max: Int): String {
    var index = 0
    while (index < length && index < max && this[index] == ' ') index += 1
    return substring(index)
}
