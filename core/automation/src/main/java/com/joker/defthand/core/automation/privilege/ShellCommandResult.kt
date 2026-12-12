package com.joker.defthand.core.automation.privilege

/**
 * 特权服务 shell 命令执行结果。
 *
 * @param code 退出码
 * @param result 标准输出
 * @param error 标准错误
 * @author Joker.X
 */
data class ShellCommandResult(
    val code: Int,
    val result: String,
    val error: String?,
) {
    /** 退出码为 0 时表示执行成功。 */
    val ok: Boolean
        get() = code == 0
}
