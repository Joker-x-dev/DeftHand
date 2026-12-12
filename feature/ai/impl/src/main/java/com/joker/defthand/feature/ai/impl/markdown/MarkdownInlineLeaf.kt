package com.joker.defthand.feature.ai.impl.markdown

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.flavours.gfm.GFMElementTypes
import org.intellij.markdown.flavours.gfm.GFMTokenTypes

/**
 * 输出行内代码样式的内容。
 *
 * @param builder 节点构建器
 * @param target 富文本构建目标
 * @param code 代码文本
 * @author Joker.X
 */
internal fun appendMarkdownCode(
    builder: MarkdownInlineBuilder,
    target: AnnotatedString.Builder,
    code: String,
) {
    target.withStyle(
        SpanStyle(
            fontFamily = FontFamily.Monospace,
            fontSize = 0.87.em,
            color = builder.style.codeColor,
            background = builder.style.codeBackground,
        ),
    ) {
        // 前后窄空格让底色不紧贴字形边缘，读起来像独立的代码标记。
        append(' ')
        append(code)
        append(' ')
    }
}

/**
 * 输出行内链接。
 *
 * @param builder 节点构建器
 * @param target 富文本构建目标
 * @param node 链接节点
 * @param state 换行状态
 * @author Joker.X
 */
internal fun appendMarkdownInlineLink(
    builder: MarkdownInlineBuilder,
    target: AnnotatedString.Builder,
    node: ASTNode,
    state: MarkdownLineState,
) {
    val textNode = node.child(MarkdownElementTypes.LINK_TEXT)
    val destination = node.child(MarkdownElementTypes.LINK_DESTINATION)?.text(builder.source)
        ?.removeSurrounding("<", ">")
        ?.let(::decodeMarkdownText)
    appendMarkdownLink(
        builder = builder,
        target = target,
        url = destination,
        textNode = textNode,
        fallback = node,
        state = state,
    )
}

/**
 * 输出引用式链接。
 *
 * @param builder 节点构建器
 * @param target 富文本构建目标
 * @param node 原始节点
 * @param textNode 链接文字节点
 * @param labelNode 引用标签节点
 * @param state 换行状态
 * @author Joker.X
 */
internal fun appendMarkdownReferenceLink(
    builder: MarkdownInlineBuilder,
    target: AnnotatedString.Builder,
    node: ASTNode,
    textNode: ASTNode?,
    labelNode: ASTNode?,
    state: MarkdownLineState,
) {
    val destination = labelNode
        ?.let { label -> builder.links?.getLinkInfo(label.text(builder.source)) }
        ?.destination?.toString()
    if (destination == null) {
        // 没有对应定义时它只是带方括号的普通文字，原样保留。
        target.append(decodeMarkdownText(node.text(builder.source)))
        return
    }
    appendMarkdownLink(
        builder = builder,
        target = target,
        url = destination,
        textNode = textNode,
        fallback = node,
        state = state,
    )
}

/**
 * 输出带安全跳转的链接文字。
 *
 * @param builder 节点构建器
 * @param target 富文本构建目标
 * @param url 目标地址
 * @param textNode 链接文字节点
 * @param fallback 缺省文字来源
 * @param state 换行状态
 * @author Joker.X
 */
private fun appendMarkdownLink(
    builder: MarkdownInlineBuilder,
    target: AnnotatedString.Builder,
    url: String?,
    textNode: ASTNode?,
    fallback: ASTNode,
    state: MarkdownLineState,
) {
    val safeUrl = url?.let(::safeLinkUrl)
    val label: AnnotatedString.Builder.() -> Unit = {
        if (textNode != null) {
            appendMarkdownNodes(
                builder = builder,
                nodes = textNode.children.filterNot {
                    it.type == MarkdownTokenTypes.LBRACKET || it.type == MarkdownTokenTypes.RBRACKET
                },
                parent = textNode,
                state = state,
            )
        } else {
            append(decodeMarkdownText(fallback.text(builder.source)))
        }
    }
    if (safeUrl == null) {
        target.label()
    } else {
        target.withLink(linkAnnotation(builder.style, safeUrl)) { label() }
    }
}

/**
 * 输出裸链接。
 *
 * @param builder 节点构建器
 * @param target 富文本构建目标
 * @param raw 原始地址
 * @author Joker.X
 */
internal fun appendMarkdownUrl(
    builder: MarkdownInlineBuilder,
    target: AnnotatedString.Builder,
    raw: String,
) {
    val url = if (raw.startsWith("www.", ignoreCase = true)) "https://" + raw else raw
    val safeUrl = safeLinkUrl(url)
    if (safeUrl == null) {
        target.append(raw)
    } else {
        target.withLink(linkAnnotation(builder.style, safeUrl)) { append(raw) }
    }
}

/**
 * 输出图片替代文字。
 *
 * 聊天不加载远程图片：以替代文字作为可点开的链接，内容不丢失也不产生网络请求。
 *
 * @param builder 节点构建器
 * @param target 富文本构建目标
 * @param node 图片节点
 * @author Joker.X
 */
internal fun appendMarkdownImage(
    builder: MarkdownInlineBuilder,
    target: AnnotatedString.Builder,
    node: ASTNode,
) {
    val link = node.child(MarkdownElementTypes.INLINE_LINK)
    val alt = link?.child(MarkdownElementTypes.LINK_TEXT)?.text(builder.source)?.removeSurrounding("[", "]").orEmpty()
    val destination = link?.child(MarkdownElementTypes.LINK_DESTINATION)?.text(builder.source)
        ?.removeSurrounding("<", ">")
    val label = alt.ifBlank { destination.orEmpty() }
    val safeUrl = destination?.let(::safeLinkUrl)
    if (safeUrl == null) {
        target.append(label)
    } else {
        target.withLink(linkAnnotation(builder.style, safeUrl)) { append(label) }
    }
}

/**
 * 输出行内 HTML 标签。
 *
 * @param builder 节点构建器
 * @param target 富文本构建目标
 * @param node 标签节点
 * @param state 换行状态
 * @author Joker.X
 */
internal fun appendMarkdownHtmlTag(
    builder: MarkdownInlineBuilder,
    target: AnnotatedString.Builder,
    node: ASTNode,
    state: MarkdownLineState,
) {
    val tag = node.text(builder.source)
    if (BR_TAG.matches(tag)) {
        target.append('\n')
        state.atLineStart = true
    } else {
        target.append(tag)
    }
}

/**
 * 构造链接注解。
 *
 * @param style 行内样式
 * @param url 安全地址
 * @return 链接注解
 * @author Joker.X
 */
private fun linkAnnotation(style: MarkdownInlineStyle, url: String) = LinkAnnotation.Url(
    url = url,
    styles = TextLinkStyles(
        style = SpanStyle(color = style.linkColor, fontWeight = FontWeight.Medium),
        pressedStyle = SpanStyle(
            color = style.linkColor,
            fontWeight = FontWeight.Medium,
            background = style.linkColor.copy(alpha = 0.12f),
        ),
    ),
)

/**
 * 读取行内代码内容。
 *
 * @param source 文档源码
 * @param node 代码节点
 * @return 代码文本
 * @author Joker.X
 */
internal fun codeSpanText(source: String, node: ASTNode): String {
    val children = node.children
    if (children.size < 2) return ""
    val inner = source.substring(children.first().endOffset, children.last().startOffset).replace('\n', ' ')
    // CommonMark：两端各有一个空格且内容不全是空格时各去掉一个，用于包裹反引号。
    return if (inner.length >= 2 && inner.first() == ' ' && inner.last() == ' ' && inner.isNotBlank()) {
        inner.substring(1, inner.length - 1)
    } else {
        inner
    }
}

/**
 * 读取行内公式内容。
 *
 * @param source 文档源码
 * @param node 公式节点
 * @return 公式文本
 * @author Joker.X
 */
internal fun mathText(source: String, node: ASTNode): String {
    val children = node.children
    if (children.size < 2) return node.text(source)
    return source.substring(children.first().endOffset, children.last().startOffset).trim()
}

/**
 * 判断记号是否为父强调节点的合法分隔符。
 *
 * @param type 记号类型
 * @param parent 父节点
 * @return 属于已消费分隔符时为 true
 * @author Joker.X
 */
internal fun isDelimiterOf(type: IElementType, parent: ASTNode?): Boolean = when (parent?.type) {
    MarkdownElementTypes.STRONG, MarkdownElementTypes.EMPH -> type == MarkdownTokenTypes.EMPH
    GFMElementTypes.STRIKETHROUGH -> type == GFMTokenTypes.TILDE
    else -> false
}

/**
 * 按源码偏移读取节点原文。
 *
 * @param source 文档源码
 * @return 节点原文
 * @author Joker.X
 */
internal fun ASTNode.text(source: String): String = source.substring(startOffset, endOffset)

/**
 * 查找指定类型的直接子节点。
 *
 * @param type 子节点类型
 * @return 首个匹配节点，不存在时为 null
 * @author Joker.X
 */
internal fun ASTNode.child(type: IElementType): ASTNode? = children.firstOrNull { it.type == type }

/** 行内换行标签。 */
private val BR_TAG = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
