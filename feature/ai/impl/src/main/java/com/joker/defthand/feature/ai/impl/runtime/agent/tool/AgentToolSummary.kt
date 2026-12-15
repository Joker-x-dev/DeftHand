package com.joker.defthand.feature.ai.impl.runtime.agent.tool

/**
 * 工具说明摘要生成。
 *
 * 精简工具模式下目录条目只保留一句用途说明，完整说明仍通过 load_tools 按需加载。
 *
 * @author Joker.X
 */
internal object AgentToolSummary {

    /** 单条摘要的最大字符数。 */
    const val LIMIT = 60

    /**
     * 截取工具说明的首句作为目录摘要。
     *
     * 按句号、分号、换行与逗号切分，只在完整分句边界截断，避免截断到半个工具名或半个参数说明。
     *
     * @param description 完整工具说明
     * @return 不超过 [LIMIT] 字的摘要；说明为空时返回空串
     * @author Joker.X
     */
    fun of(description: String): String {
        val trimmed = description.trim()
        if (trimmed.isEmpty()) return ""
        val pieces = trimmed
            .split('。', '；', '\n', '，')
            .map { piece -> piece.trim() }
            .filter { piece -> piece.isNotEmpty() }
        val builder = StringBuilder()
        for (piece in pieces) {
            val next = if (builder.isEmpty()) piece else builder.toString() + "，" + piece
            if (next.length > LIMIT && builder.isNotEmpty()) break
            builder.setLength(0)
            builder.append(next)
            if (builder.length >= LIMIT) break
        }
        val text = builder.toString().ifEmpty { trimmed }
        return if (text.length <= LIMIT) text else text.take(LIMIT) + "…"
    }
}
