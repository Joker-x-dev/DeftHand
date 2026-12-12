package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

/**
 * 进程内存占用。
 *
 * @param pid 进程号
 * @param rssKb 常驻内存 KB 数
 * @param process 进程名
 * @author Joker.X
 */
internal data class AgentProcessUsage(
    val pid: Int,
    val rssKb: Long,
    val process: String,
) {

    /** 常驻内存字节数。 */
    val rssBytes: Long
        get() = rssKb * 1024L
}

/**
 * 进程占用排行命令与解析。
 *
 * 进程列表通过系统进程查看命令读取，输出按常驻内存倒序裁剪；解析只接受
 * 「进程号 常驻内存 进程名」三列，表头与不可解析行直接忽略。
 *
 * @author Joker.X
 */
internal object AgentProcessUsageContract {

    /** 进程列表输出上限。 */
    private const val MAX_OUTPUT_BYTES = 512 * 1024

    /** 进程列表命令。 */
    val command: AgentPrivilegeCommand.Program = AgentPrivilegeCommand.program(
        executable = "/system/bin/ps",
        arguments = listOf("-A", "-o", "PID,RSS,NAME"),
        maxOutputBytes = MAX_OUTPUT_BYTES,
    )

    /**
     * 解析进程列表。
     *
     * @param output 命令输出
     * @param limit 返回数量上限
     * @return 按常驻内存倒序的进程列表
     * @author Joker.X
     */
    fun parse(output: AgentPrivilegeOutput, limit: Int): List<AgentProcessUsage> =
        output.stdout.lineSequence()
            .mapNotNull { line -> parseLine(line) }
            .sortedByDescending(AgentProcessUsage::rssKb)
            .take(limit.coerceIn(1, 30))
            .toList()

    /**
     * 解析一行进程记录。
     *
     * @param line 输出行
     * @return 进程记录，表头或格式不符时为 null
     * @author Joker.X
     */
    private fun parseLine(line: String): AgentProcessUsage? {
        val parts = line.trim().split(WHITESPACE, limit = 3)
        if (parts.size != 3) return null
        val pid = parts[0].toIntOrNull() ?: return null
        val rssKb = parts[1].toLongOrNull() ?: return null
        val process = parts[2].trim()
        if (process.isEmpty()) return null
        return AgentProcessUsage(pid = pid, rssKb = rssKb, process = process)
    }

    /** 空白分隔。 */
    private val WHITESPACE = Regex("\\s+")
}
