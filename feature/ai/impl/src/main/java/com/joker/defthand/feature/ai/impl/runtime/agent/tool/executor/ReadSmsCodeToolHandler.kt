package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 短信验证码查询工具参数。
 *
 * @param maxAgeMinutes 只检查多少分钟内的短信，默认 10
 * @author Joker.X
 */
@Serializable
internal data class ReadSmsCodeArguments(
    @SerialName("max_age_minutes")
    val maxAgeMinutes: Int? = null,
)

/**
 * 读取最近短信验证码工具执行器。
 *
 * 经特权通道查询收件箱，只提取 4 到 8 位数字验证码、发送方与时间，不返回短信正文；
 * 结果标记为敏感，不写入持久会话。
 *
 * @param runner 特权命令执行接口
 * @author Joker.X
 */
internal class ReadSmsCodeToolHandler(
    private val runner: AgentPrivilegeCommandRunner,
) : AgentToolHandler<ReadSmsCodeArguments>(
    name = NAME,
    argumentsSerializer = ReadSmsCodeArguments.serializer(),
) {

    /**
     * 查询最近短信验证码。
     *
     * @param arguments 工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: ReadSmsCodeArguments): AgentToolOutcome {
        val maxAgeMinutes = (arguments.maxAgeMinutes ?: DEFAULT_MAX_AGE_MINUTES)
            .coerceIn(MIN_MAX_AGE_MINUTES, MAX_MAX_AGE_MINUTES)
        val sinceMillis = System.currentTimeMillis() - maxAgeMinutes * MILLIS_PER_MINUTE
        val run = runner.execute(QUERY_INBOX, "读取短信验证码")
        if (run is AgentCommandRun.Rejected) return run.outcome
        val output = (run as AgentCommandRun.Accepted).output
        val codes = AgentSmsCodeParser.parse(output.stdout, sinceMillis)
        return AgentToolOutcome.success(sensitive = true) {
            put("count", codes.size)
            put("max_age_minutes", maxAgeMinutes)
            put(
                "codes",
                buildJsonArray {
                    codes.forEach { code ->
                        add(buildJsonObject {
                            put("address", code.address)
                            put("code", code.code)
                            put("received_at", code.receivedAt)
                        })
                    }
                },
            )
            if (codes.isEmpty()) put("note", NOTE_EMPTY)
        }
    }

    /** 工具名与命令。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "read_sms_code"

        /** 默认回溯分钟数。 */
        const val DEFAULT_MAX_AGE_MINUTES = 10

        /** 最小回溯分钟数。 */
        const val MIN_MAX_AGE_MINUTES = 1

        /** 最大回溯分钟数。 */
        const val MAX_MAX_AGE_MINUTES = 1_440

        /** 每分钟毫秒数。 */
        private const val MILLIS_PER_MINUTE = 60_000L

        /** 无匹配时的说明。 */
        private const val NOTE_EMPTY =
            "最近没有包含 4 到 8 位数字验证码的短信；如需更早的短信请调大 max_age_minutes。"

        /** 收件箱查询命令，只投影发送方、正文与时间三列。 */
        private val QUERY_INBOX: AgentPrivilegeCommand.Program = AgentPrivilegeCommand.program(
            executable = "/system/bin/content",
            arguments = listOf(
                "query",
                "--uri", "content://sms/inbox",
                "--projection", "address:body:date",
            ),
            maxOutputBytes = 512 * 1024,
        )
    }
}

/**
 * 单条短信验证码。
 *
 * @param address 发送方号码
 * @param code 验证码
 * @param receivedAt 接收时间，ISO 8601 本地时间
 * @author Joker.X
 */
internal data class AgentSmsCode(
    val address: String,
    val code: String,
    val receivedAt: String,
)

/**
 * 短信查询结果解析。
 *
 * `content query` 每条记录输出一行 `Row: N address=..., body=..., date=...`；
 * 正文只在内存中用于提取验证码，不进入返回结果。
 *
 * @author Joker.X
 */
internal object AgentSmsCodeParser {

    /** 发送方字段。 */
    private val ADDRESS_FIELD = Regex("\\baddress=([^,]+)")

    /** 正文字段。 */
    private val BODY_FIELD = Regex("\\bbody=(.*?)(?:, date=|$)")

    /** 时间字段。 */
    private val DATE_FIELD = Regex("\\bdate=(\\d+)")

    /** 验证码：独立的 4 到 8 位数字。 */
    private val CODE = Regex("(?<!\\d)\\d{4,8}(?!\\d)")

    /** 返回条数上限。 */
    private const val MAX_CODES = 5

    /**
     * 解析验证码。
     *
     * @param output 命令输出
     * @param sinceMillis 最早有效时刻
     * @return 验证码列表，按时间倒序
     * @author Joker.X
     */
    fun parse(output: String, sinceMillis: Long): List<AgentSmsCode> {
        val results = mutableListOf<Pair<Long, AgentSmsCode>>()
        output.lineSequence().forEach { line ->
            if (!line.trimStart().startsWith("Row:")) return@forEach
            val date = DATE_FIELD.find(line)?.groupValues?.get(1)?.toLongOrNull() ?: return@forEach
            if (date < sinceMillis) return@forEach
            val body = BODY_FIELD.find(line)?.groupValues?.get(1).orEmpty()
            val address = ADDRESS_FIELD.find(line)?.groupValues?.get(1)?.trim().orEmpty()
            val code = CODE.find(body)?.value ?: return@forEach
            results += date to AgentSmsCode(
                address = address,
                code = code,
                receivedAt = DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(
                    Instant.ofEpochMilli(date).atZone(ZoneId.systemDefault()).toOffsetDateTime(),
                ),
            )
        }
        return results.sortedByDescending { entry -> entry.first }
            .take(MAX_CODES)
            .map { entry -> entry.second }
    }
}
