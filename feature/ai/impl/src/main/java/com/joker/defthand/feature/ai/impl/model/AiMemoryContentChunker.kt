package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemoryRepository

/**
 * 记忆写入分块器。
 *
 * 记忆仓库限制单次写入的字符数，而单个作用域允许远大于该上限的内容；整篇保存时按行把内容切成
 * 不超过上限的块，依次写入后由仓库按行拼接。分块只发生在行边界：仓库的追加写入会在块之间插入
 * 换行，按行切分时拼接结果与草稿逐字一致。
 *
 * @author Joker.X
 */
internal object AiMemoryContentChunker {

    /**
     * 把整篇记忆内容切成可直接写入的单次写入块。
     *
     * @param content 完整记忆内容
     * @return 写入块列表，空内容返回空列表
     * @author Joker.X
     */
    fun chunk(content: String): List<String> {
        if (content.isEmpty()) return emptyList()
        val chunks = mutableListOf<String>()
        val current = StringBuilder()
        // 空行也是内容的一部分，块内是否已写入行必须单独记录，不能用块长度判断。
        var started = false
        for (line in content.split(LINE_SEPARATOR)) {
            // 加入下一行会超出单次写入上限时，先结束当前块。
            if (started && current.length + SEPARATOR_LENGTH + line.length > AgentMemoryRepository.MAX_WRITE_CONTENT_CHARS) {
                chunks += current.toString()
                current.setLength(0)
                started = false
            }
            if (started) current.append(LINE_SEPARATOR)
            current.append(line)
            started = true
        }
        if (started) chunks += current.toString()
        return chunks
    }

    /**
     * 判断内容是否包含超过单次写入上限的行。
     *
     * 单行超过上限时任何写入方式都会改变换行结构，只能由用户换行后再保存。
     *
     * @param content 完整记忆内容
     * @return 存在超长行时返回 true
     * @author Joker.X
     */
    fun hasOverlongLine(content: String): Boolean =
        content.split(LINE_SEPARATOR).any { line -> line.length > AgentMemoryRepository.MAX_WRITE_CONTENT_CHARS }

    /** 记忆文本的行分隔符。 */
    private const val LINE_SEPARATOR = '\n'

    /** 行分隔符长度，用于计算块内累积长度。 */
    private const val SEPARATOR_LENGTH = 1
}
