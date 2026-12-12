package com.joker.defthand.feature.ai.impl.markdown

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.AnnotatedString
import io.ratex.DisplayList

/**
 * 行内公式规格。
 *
 * [displayList] 由 RaTeX 后台预排版；解析失败时为 null，界面退回按原文显示。
 *
 * @param id 占位符标识，与 AnnotatedString 中的 inline content id 一致
 * @param latex 原始 LaTeX 源码（不含定界符）
 * @param rawSource 含原始定界符的源码，用于划词复制
 * @param displayList 已排版显示列表，null 表示解析失败
 * @param rangeStart 在 [MarkdownTextBlock.text] 中的起始字符偏移
 * @param rangeEnd 在 [MarkdownTextBlock.text] 中的结束字符偏移
 * @author Joker.X
 */
@Immutable
internal data class InlineMathSpec(
    val id: String,
    val latex: String,
    val rawSource: String,
    val displayList: DisplayList?,
    val rangeStart: Int,
    val rangeEnd: Int,
)

/**
 * 解析后的 Markdown 文档。
 *
 * 后台线程从 GFM 语法树构建，Compose 只负责绘制。所有块都以源码起始偏移 [MarkdownBlock.offset]
 * 作为身份：流式输出只在尾部追加，已完成块的偏移与内容都不再变化，构建器会复用同一实例，
 * 组合期据此直接跳过。
 *
 * @param blocks 顶层块，按源码顺序排列
 * @param revealKeys 参与逐字显现的文本块标识，供显现协调器清理已消失的块
 * @param inlineStyle 构建时写入的行内样式，主题变化后旧文档不能直接复用
 * @author Joker.X
 */
@Immutable
internal class MarkdownDocument(
    val blocks: List<MarkdownBlock>,
    val revealKeys: Set<RevealBlockKey>,
    val inlineStyle: MarkdownInlineStyle,
)

/**
 * 文档块。
 *
 * @author Joker.X
 */
@Immutable
internal sealed interface MarkdownBlock {

    /** 块在源码中的起始偏移，同时充当块身份。 */
    val offset: Int
}

/**
 * 承载一段富文本的叶子块。
 *
 * @author Joker.X
 */
internal sealed interface MarkdownTextBlock : MarkdownBlock {

    /** 已排版的富文本。 */
    val text: AnnotatedString

    /** 行内公式规格列表；不含公式的块为空列表。 */
    val inlineMath: List<InlineMathSpec>

    /** 逐字显现使用的块标识，与源码偏移一致。 */
    val revealKey: RevealBlockKey
        get() = RevealBlockKey(offset)
}

/**
 * 普通段落。
 *
 * @param offset 源码起始偏移
 * @param text 段落富文本
 * @param inlineMath 行内公式规格列表
 * @author Joker.X
 */
internal data class MarkdownParagraph(
    override val offset: Int,
    override val text: AnnotatedString,
    override val inlineMath: List<InlineMathSpec> = emptyList(),
) : MarkdownTextBlock

/**
 * 标题。
 *
 * @param offset 源码起始偏移
 * @param level 标题层级，从 1 开始
 * @param text 标题富文本
 * @param inlineMath 行内公式规格列表
 * @author Joker.X
 */
internal data class MarkdownHeading(
    override val offset: Int,
    val level: Int,
    override val text: AnnotatedString,
    override val inlineMath: List<InlineMathSpec> = emptyList(),
) : MarkdownTextBlock

/**
 * 代码块。
 *
 * @param offset 源码起始偏移
 * @param language 围栏标注的语言，缩进代码块为 null
 * @param text 代码原文
 * @param isMath 是否为块级公式；公式暂不排版，按原文以代码样式显示
 * @author Joker.X
 */
internal data class MarkdownCode(
    override val offset: Int,
    val language: String?,
    override val text: AnnotatedString,
    val isMath: Boolean = false,
    override val inlineMath: List<InlineMathSpec> = emptyList(),
) : MarkdownTextBlock

/**
 * 块级数学公式。
 *
 * [displayList] 由后台线程经 RaTeX 预排版；解析失败或原生引擎不可用时为 null，
 * 界面退回按原文显示 [rawSource]，确保公式内容不丢失且始终可复制。
 *
 * @param offset 源码起始偏移
 * @param latex 原始 LaTeX 源码（不含定界符）
 * @param rawSource 含原始定界符的源码
 * @param displayList 已排版显示列表，null 表示解析失败
 * @author Joker.X
 */
internal data class MarkdownMath(
    override val offset: Int,
    val latex: String,
    val rawSource: String,
    val displayList: DisplayList?,
) : MarkdownBlock {
    val revealKey: RevealBlockKey get() = RevealBlockKey(offset)
}

/**
 * 引用块。
 *
 * @param offset 源码起始偏移
 * @param blocks 引用内的块
 * @author Joker.X
 */
internal data class MarkdownQuote(
    override val offset: Int,
    val blocks: List<MarkdownBlock>,
) : MarkdownBlock

/**
 * 提示块。
 *
 * @param offset 源码起始偏移
 * @param kind 提示类型
 * @param blocks 提示内的块
 * @author Joker.X
 */
internal data class MarkdownAlert(
    override val offset: Int,
    val kind: MarkdownAlertKind,
    val blocks: List<MarkdownBlock>,
) : MarkdownBlock

/**
 * 提示块类型。
 *
 * @author Joker.X
 */
internal enum class MarkdownAlertKind { Note, Tip, Important, Warning, Caution }

/**
 * 列表。
 *
 * @param offset 源码起始偏移
 * @param ordered 是否为有序列表
 * @param loose 松散列表的项之间保留段落级留白
 * @param items 列表项
 * @author Joker.X
 */
internal data class MarkdownList(
    override val offset: Int,
    val ordered: Boolean,
    val loose: Boolean,
    val items: List<MarkdownListItem>,
) : MarkdownBlock

/**
 * 列表项。
 *
 * @param offset 项起始偏移
 * @param number 有序列表的序号，无序列表为 null
 * @param checked 任务列表的勾选状态，普通列表项为 null
 * @param blocks 项内的块
 * @param markerRevealKey 项标记的显现时机：项内首个文本块开始显现时
 * @author Joker.X
 */
internal data class MarkdownListItem(
    val offset: Int,
    val number: Int?,
    val checked: Boolean?,
    val blocks: List<MarkdownBlock>,
    val markerRevealKey: RevealBlockKey?,
)

/**
 * 表格。
 *
 * @param offset 源码起始偏移
 * @param alignments 每列对齐方式
 * @param header 表头单元格
 * @param rows 数据行
 * @author Joker.X
 */
internal data class MarkdownTable(
    override val offset: Int,
    val alignments: List<MarkdownColumnAlign>,
    val header: List<MarkdownTableCell>,
    val rows: List<List<MarkdownTableCell>>,
) : MarkdownBlock

/**
 * 表格单元格。
 *
 * @param offset 单元格起始偏移
 * @param text 单元格富文本
 * @param inlineMath 行内公式规格列表
 * @author Joker.X
 */
internal data class MarkdownTableCell(
    override val offset: Int,
    override val text: AnnotatedString,
    override val inlineMath: List<InlineMathSpec> = emptyList(),
) : MarkdownTextBlock

/**
 * 表格列对齐方式。
 *
 * @author Joker.X
 */
internal enum class MarkdownColumnAlign { Start, Center, End }

/**
 * 分割线。
 *
 * @param offset 源码起始偏移
 * @author Joker.X
 */
internal data class MarkdownRule(override val offset: Int) : MarkdownBlock
