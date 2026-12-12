package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 基于特权通道的通知来源。
 *
 * 读取 `dumpsys notification --noredact` 的通知列表：普通 `dumpsys notification` 会把标题与
 * 正文替换成 `String [length=N]`，只有 `--noredact` 才输出真实内容，因此必须经特权通道执行。
 *
 * 特权通道不可用时返回 [AgentNotificationRead.Denied]，由执行器给出授权引导，
 * 不返回空列表冒充"没有通知"。
 *
 * @param runner 特权命令执行接口
 * @author Joker.X
 */
internal class PrivilegeAgentNotificationRepository(
    private val runner: AgentPrivilegeCommandRunner,
) : AgentNotificationRepository {

    /**
     * 读取当前通知栏通知。
     *
     * @param packageName 可选的包名过滤
     * @param limit 最多返回数量
     * @return 读取结果
     * @author Joker.X
     */
    override suspend fun currentNotifications(
        packageName: String?,
        limit: Int,
    ): AgentNotificationRead {
        val run = runner.execute(DUMP_NOTIFICATION, "读取通知栏")
        val output = when (run) {
            is AgentCommandRun.Rejected -> return AgentNotificationRead.Denied
            is AgentCommandRun.Accepted -> run.output.stdout
        }
        return AgentNotificationRead.Granted(
            notifications = AgentNotificationDumpParser.parse(output, packageName, limit),
            source = AgentNotificationDumpParser.SOURCE,
        )
    }

    /** 数据来源标记与命令。 */
    companion object {

        /** 转储命令：必须带 --noredact 才能读到标题与正文。 */
        private val DUMP_NOTIFICATION: AgentPrivilegeCommand.Program = AgentPrivilegeCommand.program(
            executable = "/system/bin/dumpsys",
            arguments = listOf("notification", "--noredact"),
            maxOutputBytes = 4 * 1024 * 1024,
        )
    }
}

/**
 * 通知转储解析。
 *
 * 每条通知以 `NotificationRecord(0x... : pkg=<包名> ...` 开头，随后缩进的
 * `extras={` 块中包含 `android.title=String (...)` 与 `android.text=String (...)`；
 * 只取标题与正文两行，其余字段忽略。
 *
 * @author Joker.X
 */
internal object AgentNotificationDumpParser {

    /** 数据来源标记。 */
    const val SOURCE = "dumpsys_notification"

    /** 通知记录起始行的包名。 */
    private val RECORD_PACKAGE = Regex("NotificationRecord\\(0x[0-9a-fA-F]+: pkg=([^\\s,]+)")

    /** 标题行。 */
    private val TITLE_LINE = Regex("^\\s*android\\.title=String \\((.*)\\)$")

    /** 正文行。 */
    private val TEXT_LINE = Regex("^\\s*android\\.text=String \\((.*)\\)$")

    /** 发送时刻行。 */
    private val WHEN_LINE = Regex("^\\s*when=(\\d+)/")

    /**
     * 解析通知列表。
     *
     * @param dump 转储文本
     * @param packageFilter 可选包名过滤
     * @param limit 最多返回数量
     * @return 通知列表，保持转储顺序
     * @author Joker.X
     */
    fun parse(dump: String, packageFilter: String?, limit: Int): List<AgentNotificationEntry> {
        val entries = mutableListOf<AgentNotificationEntry>()
        var currentPackage: String? = null
        var title = ""
        var text = ""
        var whenMillis: Long? = null
        fun flush() {
            val pkg = currentPackage ?: return
            if (packageFilter == null || pkg == packageFilter) {
                entries += AgentNotificationEntry(
                    packageName = pkg,
                    title = title,
                    text = text,
                    postTimeMillis = whenMillis,
                )
            }
            currentPackage = null
            title = ""
            text = ""
            whenMillis = null
        }
        dump.lineSequence().forEach { line ->
            RECORD_PACKAGE.find(line)?.let { match ->
                flush()
                currentPackage = match.groupValues[1]
                return@forEach
            }
            if (currentPackage == null) return@forEach
            TITLE_LINE.find(line)?.let { match -> title = match.groupValues[1] }
            TEXT_LINE.find(line)?.let { match -> text = match.groupValues[1] }
            WHEN_LINE.find(line)?.let { match -> whenMillis = match.groupValues[1].toLongOrNull() }
        }
        flush()
        return entries.take(limit)
    }
}
