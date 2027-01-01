package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.core.automation.privilege.toPrivilegeSource
import com.joker.defthand.core.automation.privilege.PrivilegeSource
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.AbstractCoroutineContextElement
import com.joker.defthand.core.automation.privilege.privilegeContextFlow
import com.joker.defthand.core.automation.privilege.shellCommand
import java.nio.charset.StandardCharsets
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import priv.kit.core.Privilege
import priv.kit.core.binder.PrivilegeBinderWrapper
import priv.kit.core.command.PrivilegeCommand
import priv.kit.core.command.PrivilegeCommandTimeoutException
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 特权命令执行器。
 *
 * 复用既有特权能力，不新增命令通道：
 * 系统服务命令经 [PrivilegeBinderWrapper] 投递到对应服务 Binder 执行，等价于 shell 的 `cmd <service>`；
 * 独立可执行文件经特权服务的命令执行接口启动。两条通道都以特权服务进程身份运行，
 * 不需要为每个调用方单独申请 Root 授权。
 *
 * 通道未连接时返回 [AgentPrivilegeFailure.CHANNEL_UNAVAILABLE]，系统不提供该服务时返回
 * [AgentPrivilegeFailure.UNSUPPORTED]，两者与「执行身份被拒绝」分开报告。
 * 命令输出只在内存中用于解析，不写入日志。
 *
 * @author Joker.X
 */
internal class PrivilegeCommandRunner : AgentPrivilegeCommandRunner {

    /**
     * 执行一条特权命令。
     *
     * @param command 特权命令
     * @return 执行结果
     * @author Joker.X
     */
    override suspend fun run(command: AgentPrivilegeCommand): AgentPrivilegeResult {
        val source = privilegeContextFlow.value.toPrivilegeSource()
        if (source == PrivilegeSource.NONE) return AgentPrivilegeResult.Failed(AgentPrivilegeFailure.CHANNEL_UNAVAILABLE)
        if ((source != PrivilegeSource.SHELL && source != PrivilegeSource.ROOT) ||
            coroutineContext[AgentExecutionPolicy]?.allows?.invoke(source) == false
        ) {
            return AgentPrivilegeResult.Failed(AgentPrivilegeFailure.PERMISSION_DENIED)
        }
        return when (command) {
            is AgentPrivilegeCommand.SystemService -> runSystemService(command)
            is AgentPrivilegeCommand.Program -> runProgram(command)
        }
    }

    /**
     * 通过系统服务 Binder 执行服务命令。
     *
     * 服务命令同步返回，投递失败与执行被拒绝分别映射为通道不可用与权限被拒。
     *
     * @param command 系统服务命令
     * @return 执行结果
     * @author Joker.X
     */
    private suspend fun runSystemService(
        command: AgentPrivilegeCommand.SystemService,
    ): AgentPrivilegeResult {
        if (privilegeContextFlow.value == null) {
            return AgentPrivilegeResult.Failed(AgentPrivilegeFailure.CHANNEL_UNAVAILABLE)
        }
        val binder = try {
            PrivilegeBinderWrapper.fromSystemService(command.service)
        } catch (failure: Throwable) {
            return AgentPrivilegeResult.Failed(classify(failure))
        } ?: return AgentPrivilegeResult.Failed(AgentPrivilegeFailure.UNSUPPORTED)
        return try {
            val result = withContext(Dispatchers.IO) {
                binder.shellCommand(*command.arguments.toTypedArray())
            }
            AgentPrivilegeResult.Completed(
                AgentPrivilegeOutput(
                    exitCode = result.code,
                    stdout = result.result,
                    stderr = result.error.orEmpty(),
                ),
            )
        } catch (cancel: CancellationException) {
            // 调用协程取消时传播取消，由上层按运行取消处理
            throw cancel
        } catch (failure: Throwable) {
            AgentPrivilegeResult.Failed(classify(failure))
        }
    }

    /**
     * 以特权身份执行独立可执行文件。
     *
     * @param command 独立进程命令
     * @return 执行结果
     * @author Joker.X
     */
    private suspend fun runProgram(command: AgentPrivilegeCommand.Program): AgentPrivilegeResult {
        if (privilegeContextFlow.value == null) {
            return AgentPrivilegeResult.Failed(AgentPrivilegeFailure.CHANNEL_UNAVAILABLE)
        }
        val process = try {
            Privilege.startCommand(
                command = PrivilegeCommand(
                    arguments = listOf(command.executable) + command.arguments,
                ),
                timeoutMillis = PROGRAM_TIMEOUT_MILLIS,
            )
        } catch (failure: Throwable) {
            return AgentPrivilegeResult.Failed(classify(failure))
        }
        return try {
            val result = process.awaitResult(command.maxOutputBytes)
            AgentPrivilegeResult.Completed(
                AgentPrivilegeOutput(
                    exitCode = result.exitCode,
                    stdout = decode(result.stdout),
                    stderr = decode(result.stderr),
                    truncated = result.stdoutTruncated || result.stderrTruncated,
                ),
            )
        } catch (_: PrivilegeCommandTimeoutException) {
            AgentPrivilegeResult.Failed(AgentPrivilegeFailure.TIMEOUT)
        } catch (cancel: CancellationException) {
            // 进程随 awaitResult 的 finally 关闭，取消信号继续向上传播
            throw cancel
        } catch (failure: Throwable) {
            AgentPrivilegeResult.Failed(classify(failure))
        } finally {
            runCatching { process.close() }
        }
    }

    /**
     * 把异常分类为失败原因。
     *
     * 异常消息只用于匹配稳定关键字；未命中关键字时按通道不可用处理，
     * 因为投递失败的常见原因是特权服务未连接或已断开。
     *
     * @param failure 抛出的异常
     * @return 失败原因
     * @author Joker.X
     */
    private fun classify(failure: Throwable): AgentPrivilegeFailure =
        AgentPrivilegeFailureClassifier.classifyMessage(
            message = failure.message.orEmpty(),
            fallback = AgentPrivilegeFailure.CHANNEL_UNAVAILABLE,
        )

    /**
     * 把输出字节解码为文本。
     *
     * @param bytes 输出字节
     * @return UTF-8 文本
     * @author Joker.X
     */
    private fun decode(bytes: ByteArray): String = String(bytes, StandardCharsets.UTF_8)

    /** 执行约束。 */
    private companion object {

        /** 独立进程命令的执行期限。 */
        const val PROGRAM_TIMEOUT_MILLIS = 20_000L
    }
}

/**
 * 单次调用的执行身份上限。每次命令投递前按当前服务身份复检。
 * @param allows 外部授权和敏感工具身份策略的交集
 */
internal class AgentExecutionPolicy(
    val allows: (PrivilegeSource) -> Boolean,
) : AbstractCoroutineContextElement(Key) {
    /** 在工具协程中查找执行策略。 */
    companion object Key : CoroutineContext.Key<AgentExecutionPolicy>
}
