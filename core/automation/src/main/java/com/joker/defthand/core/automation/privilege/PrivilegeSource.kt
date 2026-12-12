package com.joker.defthand.core.automation.privilege

/**
 * 特权服务来源身份。
 *
 * 由特权服务进程自身的 uid 判定，取值用于展示与风险提示，不作为授权判断依据。
 *
 * @author Joker.X
 */
enum class PrivilegeSource {
    /** 未连接特权服务。 */
    NONE,

    /** Root 身份（uid 0）。 */
    ROOT,

    /** Shell 身份（uid 2000），由 ADB 或 Shizuku 启动。 */
    SHELL,

    /** 系统身份（uid 1000）。 */
    SYSTEM,

    /** 其他身份。 */
    OTHER,
}

/**
 * 解析特权上下文对应的来源身份。
 *
 * @return 来源身份，未连接时返回 [PrivilegeSource.NONE]
 * @author Joker.X
 */
fun PrivilegeContext?.toPrivilegeSource(): PrivilegeSource {
    val uid = this?.serverInfo?.uid ?: return PrivilegeSource.NONE
    return when (uid) {
        0 -> PrivilegeSource.ROOT
        1_000 -> PrivilegeSource.SYSTEM
        2_000 -> PrivilegeSource.SHELL
        else -> PrivilegeSource.OTHER
    }
}
