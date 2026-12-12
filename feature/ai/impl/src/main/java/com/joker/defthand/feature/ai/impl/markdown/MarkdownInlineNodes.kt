package com.joker.defthand.feature.ai.impl.markdown

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.flavours.gfm.GFMElementTypes
import org.intellij.markdown.flavours.gfm.GFMTokenTypes

/**
 * 行内文本的换行状态。
 *
 * @author Joker.X
 */
internal class MarkdownLineState {

    /** 是否处于行首，行首的缩进与引用前缀属于块结构。 */
    var atLineStart = true

    /** 硬换行后紧跟的换行符已经由硬换行输出过。 */
    var afterHardBreak = false
}

/**
 * 按兄弟节点列表输出富文本。
 *
 * 模型输出里常见加粗句号后直接接下文这类写法：按 CommonMark 的 flanking 规则，
 * 分隔符夹在 CJK 标点与文字之间时不构成强调。聊天场景按书写意图处理，先做一次宽松配对。
 *
 * @param builder 节点构建器
 * @param nodes 兄弟节点
 * @param parent 父节点，顶层为 null
 * @param state 换行状态
 * @author Joker.X
 */
internal fun AnnotatedString.Builder.appendMarkdownNodes(
    builder: MarkdownInlineBuilder,
    nodes: List<ASTNode>,
    parent: ASTNode?,
    state: MarkdownLineState,
) {
    // 已是合法强调的子节点时，记号是真正的分隔符，不参与宽松配对。
    val pairs = if (parent?.type in REAL_EMPHASIS_TYPES) {
        emptyMap()
    } else {
        pairLooseInline(nodes = nodes, builder = builder)
    }
    var index = 0
    while (index < nodes.size) {
        val pair = pairs[index]
        if (pair != null) {
            withStyle(pair.style) {
                if (pair.padSpaces) append(' ')
                appendMarkdownNodes(builder, nodes.subList(pair.contentStart, pair.contentEnd), parent, state)
                if (pair.padSpaces) append(' ')
            }
            index = pair.nextIndex
        } else {
            appendMarkdownNode(builder = builder, node = nodes[index], parent = parent, state = state)
            index += 1
        }
    }
}

/**
 * 输出单个行内节点。
 *
 * @param builder 节点构建器
 * @param node 当前节点
 * @param parent 父节点
 * @param state 换行状态
 * @author Joker.X
 */
internal fun AnnotatedString.Builder.appendMarkdownNode(
    builder: MarkdownInlineBuilder,
    node: ASTNode,
    parent: ASTNode?,
    state: MarkdownLineState,
) {
    val type = node.type
    if (state.atLineStart && (type == MarkdownTokenTypes.WHITE_SPACE || type == MarkdownTokenTypes.BLOCK_QUOTE)) {
        return
    }
    if (type == MarkdownTokenTypes.EOL || type == MarkdownTokenTypes.HARD_LINE_BREAK) {
        // 聊天输出里的单个换行几乎总是作者想要的换行；折成空格会在中文之间插入多余空白。
        if (!(type == MarkdownTokenTypes.EOL && state.afterHardBreak)) append('\n')
        state.afterHardBreak = type == MarkdownTokenTypes.HARD_LINE_BREAK
        state.atLineStart = true
        return
    }
    state.afterHardBreak = false
    when (type) {
        MarkdownTokenTypes.WHITE_SPACE -> append(' ')
        MarkdownElementTypes.STRONG -> withStyle(
            SpanStyle(fontWeight = FontWeight.Bold, color = builder.style.strongColor),
        ) {
            appendMarkdownNodes(builder, node.children, node, state)
        }
        MarkdownElementTypes.EMPH -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
            appendMarkdownNodes(builder, node.children, node, state)
        }
        GFMElementTypes.STRIKETHROUGH -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
            appendMarkdownNodes(builder, node.children, node, state)
        }
        MarkdownElementTypes.CODE_SPAN -> appendMarkdownCode(builder, this, codeSpanText(builder.source, node))
        GFMElementTypes.INLINE_MATH, GFMElementTypes.BLOCK_MATH ->
            // 公式统一由 MarkdownInlineBuilder 在文本层配对并替换为占位符，
            // 这里只需原样输出定界符文本，避免重复登记。
            append(node.text(builder.source))
        MarkdownElementTypes.INLINE_LINK -> appendMarkdownInlineLink(builder, this, node, state)
        MarkdownElementTypes.FULL_REFERENCE_LINK -> appendMarkdownReferenceLink(
            builder = builder,
            target = this,
            node = node,
            textNode = node.child(MarkdownElementTypes.LINK_TEXT),
            labelNode = node.child(MarkdownElementTypes.LINK_LABEL),
            state = state,
        )
        MarkdownElementTypes.SHORT_REFERENCE_LINK -> appendMarkdownReferenceLink(
            builder = builder,
            target = this,
            node = node,
            textNode = node.child(MarkdownElementTypes.LINK_LABEL),
            labelNode = node.child(MarkdownElementTypes.LINK_LABEL),
            state = state,
        )
        MarkdownElementTypes.AUTOLINK -> {
            val url = node.children.firstOrNull { it.type == MarkdownTokenTypes.AUTOLINK }?.text(builder.source)
                ?: node.text(builder.source)
            appendMarkdownUrl(builder, this, url.removeSurrounding("<", ">"))
        }
        GFMTokenTypes.GFM_AUTOLINK, MarkdownTokenTypes.AUTOLINK, MarkdownTokenTypes.EMAIL_AUTOLINK ->
            appendMarkdownUrl(builder, this, node.text(builder.source))
        MarkdownElementTypes.IMAGE -> appendMarkdownImage(builder, this, node)
        MarkdownTokenTypes.HTML_TAG -> appendMarkdownHtmlTag(builder, this, node, state)
        else -> when {
            isDelimiterOf(type, parent) -> Unit
            node.children.isNotEmpty() -> appendMarkdownNodes(builder, node.children, node, state)
            else -> append(decodeMarkdownText(node.text(builder.source)))
        }
    }
    state.atLineStart = false
}
