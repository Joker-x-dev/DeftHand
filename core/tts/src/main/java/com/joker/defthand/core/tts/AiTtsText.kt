package com.joker.defthand.core.tts

/**
 * 一条待朗读的句子。
 *
 * [start] 与 [end] 指向**原始正文**中的位置，界面据此高亮；
 * [text] 是清洗后的可朗读文本（去掉 Markdown 标记）。
 *
 * @param text 朗读文本
 * @param start 原文起点
 * @param end 原文终点（不含）
 * @author Joker.X
 */
data class AiTtsSentence(val text: String, val start: Int, val end: Int)

/**
 * 正文的朗读切分结果。
 *
 * @param sentences 句子列表，按原文顺序
 * @author Joker.X
 */
data class AiTtsText(val sentences: List<AiTtsSentence>) {

    /** 是否没有可朗读内容。 */
    val isEmpty: Boolean get() = sentences.isEmpty()
}

/**
 * 朗读文本切分器。
 *
 * 朗读与高亮必须共用同一份切分结果，否则声音和高亮会错位；因此这里同时产出
 * 「送去朗读的纯文本」和「在原文中的区间」。
 *
 * 处理规则：
 * - 围栏代码块整段跳过，不朗读；
 * - 行内标记（`**`、`` ` ``、`~~`）与行首标记（`#`、`-`、`*`、`1.`）去掉，保留文字；
 * - 链接只读文字，不读地址；
 * - 句末标点断句，单句过长时在逗号处再切。
 *
 * @author Joker.X
 */
object AiTtsTextParser {

    /**
     * 切分正文。
     *
     * @param source 原始正文
     * @return 切分结果，没有可朗读内容时句子列表为空
     * @author Joker.X
     */
    fun parse(source: String): AiTtsText {
        if (source.isBlank()) return AiTtsText(emptyList())
        val sentences = ArrayList<AiTtsSentence>()
        var index = 0
        while (index < source.length) {
            // 跳过围栏代码块：整段不朗读，也不参与断句。
            if (source.startsWith(FENCE, index)) {
                val close = source.indexOf(FENCE, index + FENCE.length)
                index = if (close < 0) source.length else close + FENCE.length
                continue
            }
            val sentenceStart = index
            var cursor = index
            var spoken = StringBuilder()
            while (cursor < source.length) {
                if (source.startsWith(FENCE, cursor)) break
                // 链接地址整段跳过：方括号后紧跟的括号内是地址，不朗读。
                if (source.startsWith(LINK_TARGET_START, cursor)) {
                    val close = source.indexOf(')', cursor)
                    cursor = if (close < 0) source.length else close + 1
                    continue
                }
                val ch = source[cursor]
                if (ch == '\n' && spoken.isNotEmpty()) {
                    // 行尾即断句，保留换行位置作为句子边界。
                    cursor++
                    break
                }
                appendSpeakable(source, cursor, spoken)
                cursor++
                if (ch in SENTENCE_ENDINGS) break
            }
            val text = spoken.toString().trim()
            if (text.isNotEmpty()) {
                splitLong(text) { part ->
                    // 长句再切时沿用同一段原文区间：句子级高亮仍然指向整段，不会指到别处。
                    sentences.add(AiTtsSentence(part, sentenceStart, cursor))
                }
            }
            index = if (cursor > index) cursor else index + 1
        }
        return AiTtsText(sentences)
    }

    /**
     * 追加一个可朗读字符。
     *
     * 标记符号直接丢弃；链接只保留文字；其余字符原样追加。
     *
     * @param source 原文
     * @param index 当前下标
     * @param out 输出缓冲
     * @author Joker.X
     */
    private fun appendSpeakable(source: String, index: Int, out: StringBuilder) {
        val ch = source[index]
        // 行首标记：整行开头的 #、-、* 与有序列表编号都不朗读。
        if (ch == '#' || ch == '>' || ch == '*' || ch == '`' || ch == '~') {
            // 链接语法 `[文字](地址)` 在这里拆开：只保留方括号内的文字。
            return
        }
        if (ch == '[' || ch == ']') return
        // 链接地址整体跳过：紧跟在 `]` 后的括号内是地址，不朗读。
        if (ch == '(' && isLinkTarget(source, index)) return
        out.append(ch)
    }

    /**
     * 判断左括号是否是链接地址的起始。
     *
     * @param source 原文
     * @param index 左括号下标
     * @return 是链接地址起始时为 true
     * @author Joker.X
     */
    private fun isLinkTarget(source: String, index: Int): Boolean {
        if (index == 0) return false
        // 紧跟在 `]` 后的 `(` 视为链接地址开始，其余括号按普通文字处理。
        return source[index - 1] == ']'
    }

    /**
     * 拆分过长句子。
     *
     * 优先在逗号、分号处断开；仍超长时按字数硬切，保证每条 utterance 都在系统限制内。
     *
     * @param text 句子文本
     * @param emit 分块回调
     * @author Joker.X
     */
    private fun splitLong(text: String, emit: (String) -> Unit) {
        if (text.length <= MAX_CHUNK) {
            emit(text)
            return
        }
        var start = 0
        while (start < text.length) {
            val end = minOf(start + MAX_CHUNK, text.length)
            if (end == text.length) {
                emit(text.substring(start))
                break
            }
            val breakAt = text.lastIndexOfAny(SOFT_BREAKS, end - 1)
            val cut = if (breakAt > start) breakAt + 1 else end
            emit(text.substring(start, cut))
            start = cut
        }
    }

    /** 代码围栏。 */
    private const val FENCE = "```"

    /** 链接地址起始标记。 */
    private const val LINK_TARGET_START = "]("

    /** 断句标点。 */
    private const val SENTENCE_ENDINGS = "。！？!?…"

    /** 单句最大长度，超过后在柔和断点处再切。 */
    private const val MAX_CHUNK = 300

    /** 柔和断点。 */
    private val SOFT_BREAKS = charArrayOf('，', '、', '；', ';', ',')
}
