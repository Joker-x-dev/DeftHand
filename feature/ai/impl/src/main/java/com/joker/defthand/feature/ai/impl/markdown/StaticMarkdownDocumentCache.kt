package com.joker.defthand.feature.ai.impl.markdown

import android.util.LruCache

/** 进程级静态文档缓存。 */
internal val staticMarkdownDocumentCache = StaticMarkdownDocumentCache()

/**
 * 已完成内容的文档缓存。
 *
 * 缓存权重使用源码字符数，并为短文档计入最低权重来限制条目数；这不是精确的堆字节预算，
 * 语法树与富文本对象的放大率随内容结构变化。
 *
 * @param sourceCharBudget 源码字符预算
 * @param maxEntries 最大条目数
 * @author Joker.X
 */
internal class StaticMarkdownDocumentCache(
    sourceCharBudget: Int = 512 * 1024,
    maxEntries: Int = 96,
    private val maxDocumentSourceChars: Int = (sourceCharBudget / 4).coerceAtLeast(1),
) {

    init {
        require(sourceCharBudget > 0 && maxEntries > 0)
        require(maxDocumentSourceChars in 1..sourceCharBudget)
    }

    /** 单条缓存的最低权重，避免大量短文档挤满缓存。 */
    private val minimumEntryWeight =
        ((sourceCharBudget.toLong() + maxEntries - 1) / maxEntries).toInt()

    /** 按内容与行内样式缓存的文档。 */
    private val cache = object : LruCache<Pair<String, MarkdownInlineStyle>, MarkdownDocument>(sourceCharBudget) {

        /**
         * 计算条目权重。
         *
         * @return 源码字符数与最低权重中的较大值
         * @author Joker.X
         */
        override fun sizeOf(key: Pair<String, MarkdownInlineStyle>, value: MarkdownDocument): Int =
            key.first.length.coerceAtLeast(minimumEntryWeight)
    }

    /**
     * 读取缓存的文档。
     *
     * @param content 内容
     * @param style 行内样式
     * @return 缓存文档，未命中时为 null
     * @author Joker.X
     */
    fun get(content: String, style: MarkdownInlineStyle): MarkdownDocument? = cache.get(content to style)

    /**
     * 写入终态快照的文档。
     *
     * @param snapshot 解析快照
     * @author Joker.X
     */
    fun put(snapshot: StreamingGfmSnapshot) {
        if (snapshot.isComplete) admit(snapshot.originalSource, snapshot.document)
    }

    /**
     * 解析并缓存一段已完成内容。
     *
     * @param content 内容
     * @param style 行内样式
     * @return 解析出的文档
     * @author Joker.X
     */
    fun parse(content: String, style: MarkdownInlineStyle): MarkdownDocument =
        StreamingGfmParserSession().parse(content, isComplete = true, style = style).document
            .also { admit(content, it) }

    /**
     * 按长度准入缓存。
     *
     * 巨型回复仍完整显示，但不挤出整批小文档；流式交接与静态解析共用同一准入边界。
     *
     * @param content 内容
     * @param document 文档
     * @author Joker.X
     */
    private fun admit(content: String, document: MarkdownDocument) {
        if (content.length > maxDocumentSourceChars) return
        cache.put(content to document.inlineStyle, document)
    }
}
