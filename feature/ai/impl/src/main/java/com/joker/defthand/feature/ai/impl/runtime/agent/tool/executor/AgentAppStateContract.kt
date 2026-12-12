package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 应用状态读写命令。
 *
 * 停止、冻结与解冻分别对应系统应用管理服务的固定子命令；状态读取解析应用包转储中的
 * 目标用户行，读回口径与写入动作一致。包名在构造命令前通过 [AgentPackagePolicy] 校验，
 * 命令以参数数组投递，包名不参与文本拼接。
 *
 * @author Joker.X
 */
internal object AgentAppStateContract {

    /** 包转储中目标用户行的标记。 */
    private val USER_LINE = Regex("^\\s*User (\\d+):(.*)$")

    /** 停止标记。 */
    private val STOPPED_FLAG = Regex("stopped=(true|false)")

    /** 启用状态标记。 */
    private val ENABLED_FLAG = Regex("enabled=(\\d+)")

    /**
     * 构造应用包转储命令。
     *
     * @param packageName 已校验的包名
     * @return 系统服务命令
     * @author Joker.X
     */
    fun dumpCommand(packageName: String): AgentPrivilegeCommand.SystemService =
        AgentPrivilegeCommand.service("package", "dump", packageName)

    /**
     * 构造应用状态写入命令。
     *
     * @param action 目标动作
     * @param packageName 已校验的包名
     * @param userId 应用所属用户
     * @return 系统服务命令
     * @author Joker.X
     */
    fun writeCommand(
        action: AgentAppStateAction,
        packageName: String,
        userId: Int,
    ): AgentPrivilegeCommand.SystemService = when (action) {
        AgentAppStateAction.FORCE_STOP -> AgentPrivilegeCommand.service(
            "activity",
            "force-stop",
            "--user",
            userId.toString(),
            packageName,
        )

        AgentAppStateAction.FREEZE -> AgentPrivilegeCommand.service(
            "package",
            "disable-user",
            "--user",
            userId.toString(),
            packageName,
        )

        AgentAppStateAction.UNFREEZE -> AgentPrivilegeCommand.service(
            "package",
            "enable",
            "--user",
            userId.toString(),
            packageName,
        )
    }

    /**
     * 解析目标用户行的应用状态。
     *
     * @param output 包转储输出
     * @param userId 目标用户
     * @return 状态快照，找不到目标用户行时为 null
     * @author Joker.X
     */
    fun parseState(output: AgentPrivilegeOutput, userId: Int): AgentAppState? {
        if (output.truncated) return null
        val line = output.stdout.lineSequence()
            .mapNotNull { text -> USER_LINE.find(text) }
            .firstOrNull { match -> match.groupValues[1].toIntOrNull() == userId }
            ?: return null
        val body = line.groupValues[2]
        val stopped = STOPPED_FLAG.find(body)?.groupValues?.get(1)?.toBooleanStrictOrNull()
        val enabled = ENABLED_FLAG.find(body)?.groupValues?.get(1)?.toIntOrNull()
        return AgentAppState(stopped = stopped, enabledState = enabled)
    }

    /**
     * 判断读回状态是否达到目标动作。
     *
     * @param action 目标动作
     * @param state 读回状态
     * @return 达到目标状态时为 true
     * @author Joker.X
     */
    fun satisfied(action: AgentAppStateAction, state: AgentAppState): Boolean = when (action) {
        AgentAppStateAction.FORCE_STOP -> state.stopped == true
        AgentAppStateAction.FREEZE -> state.enabledState != null && state.enabledState != ENABLED_DEFAULT &&
            state.enabledState != ENABLED_ENABLED

        AgentAppStateAction.UNFREEZE -> state.enabledState != null &&
            (state.enabledState == ENABLED_DEFAULT || state.enabledState == ENABLED_ENABLED)
    }

    /** 系统默认启用状态。 */
    const val ENABLED_DEFAULT = 0

    /** 显式启用状态。 */
    const val ENABLED_ENABLED = 1
}

/**
 * 应用状态快照。
 *
 * @param stopped 应用是否处于停止状态
 * @param enabledState 系统给出的启用状态码
 * @author Joker.X
 */
internal data class AgentAppState(
    val stopped: Boolean?,
    val enabledState: Int?,
)

/**
 * Android 包名校验。
 *
 * 只接受至少两段、以字母开头的包名；系统框架包 android 不参与冻结与停止，
 * 避免一次工具调用让整台设备的系统服务退出。
 *
 * @author Joker.X
 */
internal object AgentPackagePolicy {

    /** 包名最大长度。 */
    const val MAX_LENGTH = 255

    /** 系统框架包名。 */
    const val FRAMEWORK_PACKAGE = "android"

    /** 合法包名形态。 */
    private val PACKAGE_PATTERN = Regex("^[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z][A-Za-z0-9_]*)*$")

    /**
     * 校验包名格式。
     *
     * @param packageName 包名
     * @return 拒绝原因，合法时为 null
     * @author Joker.X
     */
    fun formatRejectionReason(packageName: String): String? = when {
        packageName.isEmpty() -> "包名不能为空"
        packageName.length > MAX_LENGTH -> "包名超过 " + MAX_LENGTH + " 个字符"
        !PACKAGE_PATTERN.matches(packageName) -> "包名不符合 Android 包名格式"
        else -> null
    }

    /**
     * 校验可写入状态的包名。
     *
     * @param packageName 包名
     * @return 拒绝原因，合法时为 null
     * @author Joker.X
     */
    fun rejectionReason(packageName: String): String? {
        formatRejectionReason(packageName)?.let { reason -> return reason }
        if (packageName.equals(FRAMEWORK_PACKAGE, ignoreCase = true)) {
            return "包名 android 属于系统框架，不能停止或冻结"
        }
        return null
    }
}
