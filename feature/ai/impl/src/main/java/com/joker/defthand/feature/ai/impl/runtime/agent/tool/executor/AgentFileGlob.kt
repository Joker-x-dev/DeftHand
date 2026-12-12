package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

/**
 * 文件路径模式匹配器。
 *
 * 支持单星号（段内任意字符）、问号（段内单个字符）与双星号（跨目录任意层）；
 * 双星号后紧跟斜杠时可匹配零层目录，因此以双星号开头的模式同时命中根目录与子目录中的文件。
 * 模式按相对于搜索目录的路径匹配，其他字符按字面处理，不使用正则元字符。
 *
 * @param pattern 相对于搜索目录的路径模式
 * @throws AgentFileToolException 模式为空、过长或包含无效字符时
 * @author Joker.X
 */
internal class AgentFileGlob(pattern: String) {

    /** 编译后的匹配表达式。 */
    private val regex: Regex

    init {
        val normalized = pattern.trim().removePrefix("/")
        if (normalized.isEmpty()) {
            throw AgentFileToolException(AgentToolErrorCodes.INVALID_ARGUMENTS, "pattern 不能为空。")
        }
        if (normalized.length > MAX_PATTERN_CHARS) {
            throw AgentFileToolException(AgentToolErrorCodes.INVALID_ARGUMENTS, "pattern 超过 500 字符上限。")
        }
        if (normalized.indexOf('\u0000') >= 0) {
            throw AgentFileToolException(AgentToolErrorCodes.INVALID_ARGUMENTS, "pattern 包含无效字符。")
        }
        regex = Regex("^" + toRegexSource(normalized) + "$")
    }

    /**
     * 判断相对路径是否匹配模式。
     *
     * @param relativePath 相对于搜索目录的路径，使用 / 分隔
     * @return 匹配时为 true
     * @author Joker.X
     */
    fun matches(relativePath: String): Boolean = regex.matches(relativePath)

    /**
     * 把路径模式转换为正则表达式。
     *
     * @param pattern 路径模式
     * @return 正则表达式文本
     * @author Joker.X
     */
    private fun toRegexSource(pattern: String): String {
        val source = StringBuilder()
        var index = 0
        while (index < pattern.length) {
            val character = pattern[index]
            when {
                character == '*' && index + 1 < pattern.length && pattern[index + 1] == '*' -> {
                    if (index + 2 < pattern.length && pattern[index + 2] == '/') {
                        source.append("(?:[^/]+/)*")
                        index += 3
                    } else {
                        source.append(".*")
                        index += 2
                    }
                }

                character == '*' -> {
                    source.append("[^/]*")
                    index++
                }

                character == '?' -> {
                    source.append("[^/]")
                    index++
                }

                else -> {
                    source.append(Regex.escape(character.toString()))
                    index++
                }
            }
        }
        return source.toString()
    }

    private companion object {

        /** 模式字符上限，与工具 Schema 一致。 */
        const val MAX_PATTERN_CHARS = 500
    }
}
