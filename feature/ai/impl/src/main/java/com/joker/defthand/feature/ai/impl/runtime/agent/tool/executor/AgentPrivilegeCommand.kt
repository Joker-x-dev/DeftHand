package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 特权命令描述。
 *
 * 命令以参数数组表达，不经过 shell 解析：系统服务命令投递到对应服务 Binder，
 * 独立可执行文件按 argv 启动。模型输入只能落在已校验的单个参数位，
 * 无法通过引号、分号、管道或重定向改变命令结构。
 *
 * @author Joker.X
 */
internal sealed interface AgentPrivilegeCommand {

    /**
     * 通过系统服务 Binder 执行的命令，等价于 shell 中的 `cmd <service> <arguments>`。
     *
     * @param service 系统服务名
     * @param arguments 服务命令参数
     * @author Joker.X
     */
    data class SystemService(
        val service: String,
        val arguments: List<String>,
    ) : AgentPrivilegeCommand {

        init {
            require(SERVICE_PATTERN.matches(service)) { "系统服务名不符合约束" }
            require(arguments.isNotEmpty()) { "服务命令参数不能为空" }
            require(arguments.none { NUL in it }) { "服务命令参数不能包含 NUL" }
        }
    }

    /**
     * 以特权身份执行的独立可执行文件。
     *
     * @param executable 可执行文件的绝对路径
     * @param arguments 命令参数
     * @param maxOutputBytes 单路输出上限，超出部分截断
     * @author Joker.X
     */
    data class Program(
        val executable: String,
        val arguments: List<String>,
        val maxOutputBytes: Int = DEFAULT_MAX_OUTPUT_BYTES,
    ) : AgentPrivilegeCommand {

        init {
            require(executable.startsWith("/")) { "可执行文件必须是绝对路径" }
            require(NUL !in executable) { "可执行文件路径不能包含 NUL" }
            require(arguments.none { NUL in it }) { "命令参数不能包含 NUL" }
            require(maxOutputBytes > 0) { "输出上限必须为正数" }
        }
    }

    /** 命令构造入口与参数约束。 */
    companion object {

        /** 默认单路输出上限。 */
        const val DEFAULT_MAX_OUTPUT_BYTES = 256 * 1024

        /** NUL 字符，Binder 与 argv 都不接受。 */
        private const val NUL = '\u0000'

        /** 系统服务名允许的字符集合。 */
        private val SERVICE_PATTERN = Regex("^[a-z][a-z0-9_.]*$")

        /**
         * 构造系统服务命令。
         *
         * @param service 系统服务名
         * @param arguments 服务命令参数
         * @return 系统服务命令
         * @author Joker.X
         */
        fun service(service: String, vararg arguments: String): SystemService =
            SystemService(service = service, arguments = arguments.toList())

        /**
         * 构造独立可执行文件命令。
         *
         * @param executable 可执行文件的绝对路径
         * @param arguments 命令参数
         * @param maxOutputBytes 单路输出上限
         * @return 独立进程命令
         * @author Joker.X
         */
        fun program(
            executable: String,
            arguments: List<String>,
            maxOutputBytes: Int = DEFAULT_MAX_OUTPUT_BYTES,
        ): Program = Program(
            executable = executable,
            arguments = arguments,
            maxOutputBytes = maxOutputBytes,
        )
    }
}

/**
 * 特权命令的原始输出。
 *
 * 退出码、标准输出与标准错误分开保存：命令是否被接受由退出码判定，
 * 目标状态是否真的改变由调用方读回后判定，两者不互相替代。
 *
 * @param exitCode 进程或服务命令的退出码
 * @param stdout 标准输出
 * @param stderr 标准错误
 * @param truncated 输出是否因上限被截断
 * @author Joker.X
 */
internal data class AgentPrivilegeOutput(
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
    val truncated: Boolean = false,
) {

    /** 退出码为 0 时表示命令已接受。 */
    val accepted: Boolean
        get() = exitCode == 0

    /** 标准输出去掉首尾空白后的文本。 */
    val trimmedStdout: String
        get() = stdout.trim()
}

/**
 * 特权命令失败原因。
 *
 * 取值区分「通道未连接」「执行身份被拒绝」「系统不提供该接口」与「执行失败」，
 * 模型据此决定是提示用户连接特权服务、改用其它工具，还是稍后重试。
 *
 * @author Joker.X
 */
internal enum class AgentPrivilegeFailure {

    /** 特权通道未连接。 */
    CHANNEL_UNAVAILABLE,

    /** 特权通道已连接，但执行身份被系统拒绝。 */
    PERMISSION_DENIED,

    /** 系统不提供该命令或该系统能力。 */
    UNSUPPORTED,

    /** 命令未在限定时间内返回。 */
    TIMEOUT,

    /** 命令执行失败，原因不属于以上分类。 */
    EXECUTION_FAILED,
}

/**
 * 特权命令执行结果。
 *
 * @author Joker.X
 */
internal sealed interface AgentPrivilegeResult {

    /**
     * 命令已返回。
     *
     * @param output 原始输出，包含退出码与标准错误
     * @author Joker.X
     */
    data class Completed(val output: AgentPrivilegeOutput) : AgentPrivilegeResult

    /**
     * 命令未返回可用输出。
     *
     * @param reason 失败原因
     * @author Joker.X
     */
    data class Failed(val reason: AgentPrivilegeFailure) : AgentPrivilegeResult
}

/**
 * 特权命令执行接口。
 *
 * 生产实现复用既有的特权上下文与系统服务 Binder 通道，单元测试替换为假实现，
 * 使命令构造与读回判定可以脱离设备验证。
 *
 * @author Joker.X
 */
internal interface AgentPrivilegeCommandRunner {

    /**
     * 执行一条特权命令。
     *
     * @param command 特权命令
     * @return 执行结果
     * @author Joker.X
     */
    suspend fun run(command: AgentPrivilegeCommand): AgentPrivilegeResult
}

/**
 * 命令执行后的统一分发形态。
 *
 * 把「命令已接受」与「命令失败已转换为工具结果」收敛为两支，
 * 执行器只处理成功分支，失败分支直接返回，避免每个执行器重复错误映射。
 *
 * @author Joker.X
 */
internal sealed interface AgentCommandRun {

    /**
     * 命令已接受。
     *
     * @param output 原始输出
     * @author Joker.X
     */
    data class Accepted(val output: AgentPrivilegeOutput) : AgentCommandRun

    /**
     * 命令失败，已转换为工具结果。
     *
     * @param outcome 失败结果
     * @author Joker.X
     */
    data class Rejected(val outcome: AgentToolOutcome) : AgentCommandRun
}

/**
 * 执行特权命令并把失败转换为工具结果。
 *
 * @param command 特权命令
 * @param operation 面向模型的操作名，用于失败说明
 * @return 命令已接受或失败结果
 * @author Joker.X
 */
internal suspend fun AgentPrivilegeCommandRunner.execute(
    command: AgentPrivilegeCommand,
    operation: String,
): AgentCommandRun = when (val result = run(command)) {
    is AgentPrivilegeResult.Failed -> AgentCommandRun.Rejected(result.reason.toToolOutcome(operation))
    is AgentPrivilegeResult.Completed -> {
        val output = result.output
        if (output.accepted) {
            AgentCommandRun.Accepted(output)
        } else {
            val reason = AgentPrivilegeFailureClassifier.classify(output)
            AgentCommandRun.Rejected(reason.toToolOutcome(operation))
        }
    }
}

/**
 * 把特权命令失败原因转换为工具失败结果。
 *
 * 提示文本同时给出可执行动作，避免模型把通道缺失当成参数错误。
 *
 * @param operation 面向模型的操作名
 * @return 工具失败结果
 * @author Joker.X
 */
internal fun AgentPrivilegeFailure.toToolOutcome(operation: String): AgentToolOutcome = when (this) {
    AgentPrivilegeFailure.CHANNEL_UNAVAILABLE -> AgentToolOutcome.failure(
        code = AgentToolErrorCodes.PRIVILEGE_UNAVAILABLE,
        message = "特权通道未连接，无法执行" + operation +
            "；提示用户先在权限页启动 Shizuku、无线调试或 Root 特权服务。",
    )

    AgentPrivilegeFailure.PERMISSION_DENIED -> AgentToolOutcome.failure(
        code = AgentToolErrorCodes.PRIVILEGE_PERMISSION_DENIED,
        message = "特权通道已连接，但执行身份被系统拒绝" + operation +
            "；确认特权服务的授权状态与目标用户。",
    )

    AgentPrivilegeFailure.UNSUPPORTED -> AgentToolOutcome.failure(
        code = AgentToolErrorCodes.DEVICE_UNSUPPORTED,
        message = "当前系统未提供" + operation + "所需的系统接口；改用其它工具或引导用户手动操作。",
    )

    AgentPrivilegeFailure.TIMEOUT -> AgentToolOutcome.failure(
        code = AgentToolErrorCodes.ACTION_FAILED,
        message = operation + "超时，系统未在限定时间内响应；不要直接重复写操作。",
    )

    AgentPrivilegeFailure.EXECUTION_FAILED -> AgentToolOutcome.failure(
        code = AgentToolErrorCodes.ACTION_FAILED,
        message = operation + "执行失败，状态未确认；先读取当前状态再决定是否重试。",
    )
}

/**
 * 特权命令失败分类。
 *
 * 只读取标准错误中的稳定关键字，不把命令输出当作判断依据，也不记录输出内容。
 *
 * @author Joker.X
 */
internal object AgentPrivilegeFailureClassifier {

    /** 表示执行身份被系统拒绝的标记。 */
    private val PERMISSION_MARKERS = listOf(
        "Permission Denial",
        "SecurityException",
        "Permission denied",
        "permission denied",
        "does not have android.permission",
        "requires android.permission",
        "requires permission",
        "Operation not allowed",
        "not allowed to",
    )

    /** 表示系统未提供该能力的标记。 */
    private val UNSUPPORTED_MARKERS = listOf(
        "Can't find service",
        "Unknown command",
        "not supported",
        "No such file or directory",
        "unknown option",
        "Unknown option",
    )

    /**
     * 分类一条已返回但退出码非 0 的命令。
     *
     * @param output 命令输出
     * @return 失败原因
     * @author Joker.X
     */
    fun classify(output: AgentPrivilegeOutput): AgentPrivilegeFailure =
        classifyMessage(output.stderr, AgentPrivilegeFailure.EXECUTION_FAILED)

    /**
     * 按稳定关键字分类异常或错误文本。
     *
     * @param message 异常或错误文本
     * @param fallback 未命中关键字时的原因
     * @return 失败原因
     * @author Joker.X
     */
    fun classifyMessage(message: String, fallback: AgentPrivilegeFailure): AgentPrivilegeFailure {
        if (PERMISSION_MARKERS.any { marker -> message.contains(marker, ignoreCase = true) }) {
            return AgentPrivilegeFailure.PERMISSION_DENIED
        }
        if (UNSUPPORTED_MARKERS.any { marker -> message.contains(marker, ignoreCase = true) }) {
            return AgentPrivilegeFailure.UNSUPPORTED
        }
        return fallback
    }
}
