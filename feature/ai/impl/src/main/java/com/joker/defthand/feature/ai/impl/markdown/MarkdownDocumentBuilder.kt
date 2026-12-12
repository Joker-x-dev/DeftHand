package com.joker.defthand.feature.ai.impl.markdown

import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.parser.LinkMap

/**
 * 把 GFM 语法树转换为文档模型。
 *
 * 同一会话内连续构建时，源码切片未变的顶层块直接复用上一次的实例：流式输出只改动尾部块，
 * 前面的段落、表格与代码块既不重新生成富文本，组合期也因实例相同而跳过。行内样式或链接表
 * 变化（主题切换、终态补齐引用链接）时缓存整体失效。
 *
 * @param mathCache 公式布局缓存，测试可注入假引擎
 * @author Joker.X
 */
internal class MarkdownDocumentBuilder(
    private val mathCache: MarkdownMathLayoutCache = markdownMathLayoutCache,
) {

    /** 上一次构建的块缓存，键为源码起始偏移。 */
    private var cache = emptyMap<Int, CachedBlock>()

    /** 缓存对应的行内样式。 */
    private var cacheStyle: MarkdownInlineStyle? = null

    /** 缓存对应的引用链接表。 */
    private var cacheLinks: LinkMap? = null

    /**
     * 构建文档。
     *
     * @param root 语法树根节点
     * @param source 文档源码
     * @param links 引用链接表，流式期间为 null
     * @param style 行内样式
     * @return 文档模型
     * @author Joker.X
     */
    fun build(
        root: ASTNode,
        source: String,
        links: LinkMap?,
        style: MarkdownInlineStyle,
    ): MarkdownDocument {
        if (style != cacheStyle || links !== cacheLinks) {
            cache = emptyMap()
            cacheStyle = style
            cacheLinks = links
        }
        val converter = BlockConverter(source, links, style, mathCache)
        val nextCache = HashMap<Int, CachedBlock>()
        val blocks = root.children.mapNotNull { node ->
            val slice = source.substring(node.startOffset, node.endOffset)
            val reused = cache[node.startOffset]?.takeIf { it.source == slice }?.block
            val block = reused ?: converter.convert(node) ?: return@mapNotNull null
            nextCache[node.startOffset] = CachedBlock(slice, block)
            block
        }
        cache = nextCache
        return MarkdownDocument(blocks = blocks, revealKeys = blocks.revealKeys(), inlineStyle = style)
    }

    /**
     * 缓存的块。
     *
     * @param source 块的源码切片
     * @param block 已构建的块
     * @author Joker.X
     */
    private class CachedBlock(val source: String, val block: MarkdownBlock)
}

/**
 * 收集文档内参与逐字显现的文本块标识。
 *
 * @return 文本块标识集合
 * @author Joker.X
 */
internal fun List<MarkdownBlock>.revealKeys(): Set<RevealBlockKey> = buildSet {
    fun collect(block: MarkdownBlock) {
        when (block) {
            is MarkdownTextBlock -> if (block.text.isNotEmpty()) add(block.revealKey)
            is MarkdownMath -> if (block.rawSource.isNotEmpty()) add(block.revealKey)
            is MarkdownQuote -> block.blocks.forEach(::collect)
            is MarkdownAlert -> block.blocks.forEach(::collect)
            is MarkdownList -> block.items.forEach { item -> item.blocks.forEach(::collect) }
            is MarkdownTable -> (block.header + block.rows.flatten()).forEach(::collect)
            is MarkdownRule -> Unit
        }
    }
    this@revealKeys.forEach(::collect)
}

/**
 * 列表项标记的显示时机：项内按源码顺序第一个有文字的块开始显现时。
 *
 * @return 首个文本块标识，没有文字时为 null
 * @author Joker.X
 */
internal fun List<MarkdownBlock>.firstRevealKey(): RevealBlockKey? = asSequence()
    .mapNotNull { block ->
        when (block) {
            is MarkdownTextBlock -> block.revealKey.takeIf { block.text.isNotEmpty() }
            is MarkdownMath -> block.revealKey.takeIf { block.rawSource.isNotEmpty() }
            is MarkdownQuote -> block.blocks.firstRevealKey()
            is MarkdownAlert -> block.blocks.firstRevealKey()
            is MarkdownList -> block.items.firstOrNull()?.markerRevealKey
            is MarkdownTable -> block.header.firstOrNull { it.text.isNotEmpty() }?.revealKey
            is MarkdownRule -> null
        }
    }
    .firstOrNull()
