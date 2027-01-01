package com.joker.defthand.feature.ai.impl.coordinator

import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalDecision
import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalRequest
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.AgentToolRequirementRegistry
import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentPendingApproval
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentToolArguments
import com.joker.defthand.feature.ai.impl.state.AgentCapabilitySource
import com.joker.defthand.feature.ai.impl.state.authorizationRequest
import com.joker.defthand.feature.ai.impl.state.canRequestAuthorization
import java.util.UUID
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 主对话授权等待器。调用参数仅保留在原调用协程，进程退出时不重放。
 * @param registry 本地工具需求
 * @param source 最新授权状态
 * @param validate 对待授权调用执行无副作用的参数校验
 * @param timeoutMillis 单次请求有效期（毫秒）
 */
internal class ChatToolAuthorization(
    private val registry: AgentToolRequirementRegistry,
    private val source: AgentCapabilitySource,
    private val timeoutMillis: Long = AUTHORIZATION_TIMEOUT_MS,
    private val validate: (ToolCall) -> String? = { call ->
        if (AgentToolArguments.parse(call.argumentsJson) == null) "参数无效，未申请权限。" else null
    },
) {
    /** 当前等待用户处理的授权卡片。 */
    private val active = MutableStateFlow<AgentPendingApproval?>(null)

    /** 聊天界面只读入口。 */
    val pending = active.asStateFlow()

    /**
     * 暂停单次调用并重新校验会话、工具意愿、服务和系统授权。
     * @param call 当前模型请求
     * @param control 绑定到当前运行的审批通道
     * @param allowed 当前会话和开关是否仍允许执行
     * @return 拒绝原因，空值表示可进入操作审批
     */
    suspend fun check(call: ToolCall, control: AgentRunControl, allowed: () -> Boolean): String? {
        val requirement = registry.find(call.name) ?: return null
        if (!allowed() || control.isCancelled) return "工具已关闭或会话已结束。"
        val issue = source.snapshot().unavailableCode(call.name, registry) ?: return null
        if (!issue.canRequestAuthorization()) return "当前执行条件不可用：$issue"
        validate(call)?.let { return it }
        return if (awaitCard(call.name, requirement, control, call.round, false)) {
            when {
                !allowed() || control.isCancelled -> "会话或工具设置发生变化，未执行。"
                source.snapshot().unavailableCode(call.name, registry) != null -> "授权条件仍未满足，未执行。"
                else -> null
            }
        } else "授权已取消或过期，未执行，请勿自动重试。"
    }

    /**
     * 请求开启工具或补齐权限。
     * @param name 工具名
     * @param requirement 工具条件
     * @param control 运行控制器
     * @param round 当前轮次
     * @param enable 是否需要修改工具偏好
     * @return 用户是否同意
     */
    suspend fun awaitCard(
        name: String,
        requirement: LocalToolRequirement,
        control: AgentRunControl,
        round: Int,
        enable: Boolean,
    ): Boolean {
        // 使用独立标识，迟到的授权结果不能批准原调用的敏感操作。
        val token = UUID.randomUUID().toString()
        val card = AgentPendingApproval(
            round = round,
            toolCallId = token,
            toolName = name,
            argsPreview = "",
            requirement = requirement,
            authorization = requirement.authorizationRequest(),
            enableTool = enable,
        )
        return withTimeoutOrNull(timeoutMillis) {
            // 回调登记完成后才展示卡片，避免快速点击落在登记之前。
            val waiting = async(start = CoroutineStart.UNDISPATCHED) {
                control.awaitApproval(AgentApprovalRequest(token, round, token, name, "", requirement))
            }
            if (!active.compareAndSet(null, card)) {
                waiting.cancel()
                return@withTimeoutOrNull false
            }
            try {
                waiting.await() is AgentApprovalDecision.Approve
            } finally {
                active.compareAndSet(card, null)
            }
        } ?: false
    }

    private companion object {
        /** 单次授权最长等待两分钟。 */
        const val AUTHORIZATION_TIMEOUT_MS = 120_000L
    }
}
