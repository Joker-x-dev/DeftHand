package com.joker.defthand.feature.ai.impl.markdown

import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.parser.LinkMap
import org.intellij.markdown.parser.MarkdownParser
import com.joker.defthand.feature.ai.impl.state.project

/**
 * 面向追加式模型输出的 GFM 解析会话。
 *
 * 每次提交都在调用线程完成一次完整 GFM 解析，再转换为文档模型；调用方应把会话限制在后台
 * 串行调度器。完整解析让块级语法遵循同一套 CommonMark/GFM 规则，而不是由界面猜测节点类型。
 * 流尚未结束时，仅在虚拟 EOF 上补齐仍在等待闭合的结构，虚拟字符不会写回消息，也不会进入
 * 最终快照。
 *
 * @param mathCache 公式布局缓存，测试可注入假引擎
 * @author Joker.X
 */
internal class StreamingGfmParserSession(
    mathCache: MarkdownMathLayoutCache = markdownMathLayoutCache,
) {

    /** GFM 解析器。 */
    private val parser = MarkdownParser(GFMFlavourDescriptor())

    /** 语法树到文档模型的转换器。 */
    private val documentBuilder = MarkdownDocumentBuilder(mathCache)

    /**
     * 解析一次流式快照。
     *
     * @param source 原始内容
     * @param isComplete 是否为终态内容
     * @param style 行内样式
     * @return 解析快照
     * @author Joker.X
     */
    fun parse(
        source: String,
        isComplete: Boolean,
        style: MarkdownInlineStyle = MarkdownInlineStyle.Default,
    ): StreamingGfmSnapshot {
        val renderedSource = StreamingGfmProjection.project(
            source = TexMathDelimiters.normalize(source),
            isComplete = isComplete,
        )
        val root = parser.buildMarkdownTreeFromString(renderedSource)
        // 引用式链接的定义可能出现在文末，只在终态整体解析一次；流式期间引用暂按原文显示。
        val links = if (isComplete) LinkMap.buildLinkMap(root, renderedSource) else null
        return StreamingGfmSnapshot(
            originalSource = source,
            renderedSource = renderedSource,
            isComplete = isComplete,
            document = documentBuilder.build(root, renderedSource, links, style),
        )
    }
}

/**
 * 一次流式解析的结果。
 *
 * @param originalSource 原始内容
 * @param renderedSource 补齐虚拟闭合符后的内容
 * @param isComplete 是否为终态
 * @param document 解析出的文档
 * @author Joker.X
 */
internal data class StreamingGfmSnapshot(
    val originalSource: String,
    val renderedSource: String,
    val isComplete: Boolean,
    val document: MarkdownDocument,
) {

    /**
     * 读取与给定内容完全一致的终态文档。
     *
     * @param content 当前内容
     * @return 内容一致且为终态时的文档，否则为 null
     * @author Joker.X
     */
    fun completedDocumentFor(content: String): MarkdownDocument? =
        document.takeIf { isComplete && originalSource == content }
}
