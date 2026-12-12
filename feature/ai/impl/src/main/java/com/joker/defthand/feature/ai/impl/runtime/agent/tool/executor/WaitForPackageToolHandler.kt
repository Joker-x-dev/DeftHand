package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * wait_for_package 工具参数。
 *
 * @param packageName 目标 Android 包名
 * @param timeoutMs 最长等待时间，取值 500 到 60000
 * @author Joker.X
 */
@Serializable
internal data class WaitForPackageArguments(
    @SerialName("package_name")
    val packageName: String,
    @SerialName("timeout_ms")
    val timeoutMs: Int = DEFAULT_TIMEOUT_MS,
) {

    /** 默认等待时间。 */
    companion object {

        /** 等待时间默认值（毫秒）。 */
        const val DEFAULT_TIMEOUT_MS = 10_000
    }
}

/**
 * 等待应用前台工具执行器。
 *
 * 轮询目标包名的窗口可见性：可见即返回耗时，其余状态继续等待直到超时。
 * 可见性未知不等同于窗口消失，因此未知状态不提前判定失败。
 *
 * @param gateway 动作执行接口
 * @param now 当前时刻读取入口，供轮询截止判定
 * @author Joker.X
 */
internal class WaitForPackageToolHandler(
    private val gateway: AgentToolActionGateway,
    private val now: () -> Long = System::currentTimeMillis,
) : AgentToolHandler<WaitForPackageArguments>(
    name = NAME,
    argumentsSerializer = WaitForPackageArguments.serializer(),
) {

    /**
     * 执行等待应用前台。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: WaitForPackageArguments): AgentToolOutcome {
        val packageName = arguments.packageName.trim()
        if (packageName.isEmpty()) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "package_name 不能为空白。",
            )
        }
        val timeout = arguments.timeoutMs.coerceIn(MIN_TIMEOUT_MS, MAX_TIMEOUT_MS)
        val started = now()
        val maxPolls = (timeout / POLL_INTERVAL_MILLIS + 1).toInt().coerceAtLeast(1)
        repeat(maxPolls) {
            if (gateway.packageVisible(packageName) == AgentPackageVisibility.VISIBLE) {
                return AgentToolOutcome.success {
                    put("package_name", packageName)
                    put("elapsed_ms", now() - started)
                }
            }
            if (now() - started >= timeout) {
                return timeoutResult(packageName, timeout, started)
            }
            gateway.pause(POLL_INTERVAL_MILLIS)
        }
        return timeoutResult(packageName, timeout, started)
    }

    /**
     * 构造等待超时结果。
     *
     * @param packageName 目标包名
     * @param timeout 等待时间上限
     * @param started 等待开始时刻
     * @return 工具执行结果
     * @author Joker.X
     */
    private fun timeoutResult(
        packageName: String,
        timeout: Int,
        started: Long,
    ): AgentToolOutcome = AgentToolOutcome.failure(
        code = AgentToolErrorCodes.WAIT_TIMEOUT,
        message = "等待包名前台超时：" + packageName + "，已等待 " + (now() - started) +
            " 毫秒（上限 " + timeout + " 毫秒）。",
    )

    /** 工具名与轮询参数。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "wait_for_package"

        /** 允许的最短等待时间（毫秒）。 */
        const val MIN_TIMEOUT_MS = 500

        /** 允许的最长等待时间（毫秒）。 */
        const val MAX_TIMEOUT_MS = 60_000

        /** 轮询间隔（毫秒）。 */
        const val POLL_INTERVAL_MILLIS = 150L
    }
}
