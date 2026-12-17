package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderClient
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.runtime.debug.AgentDebugPayloads
import com.joker.defthand.feature.ai.impl.runtime.debug.AgentDebugTrace

/**
 * 模型请求重试。
 *
 * 重试只包围单次模型请求：完整响应返回前不提交会话历史、不执行本地工具，因此失败尝试的
 * 中间输出可以被安全丢弃。指数退避期间通过运行控制协同取消与暂停；已经触发服务商托管工具的
 * 请求不再重试，避免重复执行服务端副作用。
 *
 * @param waitBeforeRetry 重试等待实现，测试可替换为立即返回
 * @author Joker.X
 */
internal class AgentModelRetry(
    private val waitBeforeRetry: (AgentRunControl, Long) -> Unit = { runControl, delayMs ->
        runControl.awaitRetryDelay(delayMs)
    },
) {

    /**
     * 一次成功请求的结果。
     *
     * @param round 成功请求所属轮次
     * @param response 模型响应
     * @author Joker.X
     */
    data class Result(
        val round: Int,
        val response: ProviderResponse,
    )

    /**
     * 执行带重试的模型请求。
     *
     * @param initialRound 起始轮次
     * @param request 模型请求
     * @param provider Provider 协议客户端
     * @param runControl 运行控制入口
     * @param onEvent Agent 事件回调
     * @param onProviderEvent Provider 流式事件回调，携带事件所属轮次
     * @param discardAttemptReasoning 丢弃失败尝试思考内容的回调
     * @param debugRunId 本次运行的唯一调试标识，仅供同一次运行的调试记录归并
     * @return 成功请求的结果
     * @throws AgentModelFailure 重试预算耗尽或错误不可重试时
     * @author Joker.X
     */
    fun complete(
        initialRound: Int,
        request: ProviderRequest,
        provider: AgentProviderClient,
        runControl: AgentRunControl,
        onEvent: (AgentEvent) -> Unit,
        onProviderEvent: (Int, ProviderEvent) -> Unit,
        discardAttemptReasoning: () -> Unit,
        debugRunId: String = "",
    ): Result {
        var round = initialRound
        var retries = 0
        while (true) {
            runControl.throwIfCancelled()
            if (AgentDebugTrace.available && request.sessionId.isNotBlank()) {
                AgentDebugTrace.record(
                    conversationId = request.sessionId,
                    kind = AgentDebugTrace.Kind.REQUEST,
                    title = "第 " + round + " 轮请求",
                    detail = AgentDebugPayloads.request(request, round),
                    round = round,
                    runId = debugRunId,
                )
            }
            onEvent(AgentEvent.RoundStarted(round, request.messages.size))
            var hostedToolStarted = false
            var callbackFailed = false
            try {
                val response = provider.complete(request, runControl) { event ->
                    if (event is ProviderEvent.HostedToolStarted) hostedToolStarted = true
                    try {
                        onProviderEvent(round, event)
                    } catch (failure: Exception) {
                        callbackFailed = true
                        throw failure
                    }
                }
                if (AgentDebugTrace.available && request.sessionId.isNotBlank()) {
                    AgentDebugTrace.record(
                        conversationId = request.sessionId,
                        kind = AgentDebugTrace.Kind.RESPONSE,
                        title = "第 " + round + " 轮响应",
                        detail = AgentDebugPayloads.response(request, round, response),
                        round = round,
                        runId = debugRunId,
                    )
                }
                return Result(round, response)
            } catch (failure: Exception) {
                runControl.throwIfCancelled()
                if (callbackFailed || Thread.currentThread().isInterrupted) throw failure
                val classified = AgentModelFailure.transport(failure)
                if (AgentDebugTrace.available && request.sessionId.isNotBlank()) {
                    val detail = if (classified != null) {
                        AgentDebugPayloads.modelFailure(
                            round = round,
                            code = classified.code,
                            retryable = classified.retryable,
                            message = classified.message.orEmpty(),
                            cause = classified.cause ?: failure,
                        )
                    } else {
                        AgentDebugPayloads.failure(round, failure)
                    }
                    AgentDebugTrace.record(
                        conversationId = request.sessionId,
                        kind = AgentDebugTrace.Kind.ERROR,
                        title = "第 " + round + " 轮请求失败",
                        detail = detail,
                        round = round,
                        runId = debugRunId,
                    )
                }
                if (classified == null) throw failure
                if (hostedToolStarted) {
                    throw AgentModelFailure(
                        classified.code,
                        false,
                        classified.message.orEmpty(),
                        classified,
                    )
                }
                if (!classified.retryable) throw classified
                if (retries == MAX_RETRIES) {
                    throw AgentModelFailure(
                        classified.code,
                        false,
                        "${classified.message} 已重试 $MAX_RETRIES 次仍未恢复，已保留此前完成的工具结果。",
                        classified,
                    )
                }
                retries += 1
                val delayMs = BASE_DELAY_MS shl (retries - 1)
                onEvent(
                    AgentEvent.ModelRetryScheduled(
                        round = round,
                        attempt = retries,
                        maxAttempts = MAX_RETRIES,
                        delayMs = delayMs.toInt(),
                        reasonCode = classified.code,
                    ),
                )
                waitBeforeRetry(runControl, delayMs)
                runControl.throwIfCancelled()
                // 失败尝试的输出只用于展示，模型上下文与最终思考摘要只接纳成功尝试。
                discardAttemptReasoning()
                round += 1
            }
        }
    }

    companion object {

        /** 最大重试次数。 */
        private const val MAX_RETRIES = 3

        /** 首次重试等待毫秒数。 */
        private const val BASE_DELAY_MS = 2_000L
    }
}
