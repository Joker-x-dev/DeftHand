package com.joker.defthand.core.automation.privilege

/**
 * 特权服务来源身份。
 *
 * 由特权服务进程自身的 uid 判定。身份是执行前提，具体操作仍需检查支持情况和执行结果。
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


/** 连接发起方式，执行身份始终由服务自身报告。 */
enum class PrivilegeTransport {
    /** 外部启动或无法确认的被动重连。 */
    UNKNOWN,
    /** 通过 Shizuku 启动。 */
    SHIZUKU,
    /** 应用内无线调试启动。 */
    WIRELESS,
    /** 直接请求 Root 启动。 */
    DIRECT_ROOT,
}

/**
 * 判断外部连接是否需要清除历史主动重连方式，执行身份相同也不能推断启动来源相同。
 * @receiver 当前服务的连接方式
 * @param starting 应用是否仍在确认启动结果
 * @param previous 最近一次成功启动服务的方式
 * @return 外部连接覆盖已知历史方式时返回 true
 */
internal fun PrivilegeTransport.invalidatesReconnect(starting: Boolean, previous: PrivilegeTransport): Boolean =
    !starting && this == PrivilegeTransport.UNKNOWN && previous != PrivilegeTransport.UNKNOWN
