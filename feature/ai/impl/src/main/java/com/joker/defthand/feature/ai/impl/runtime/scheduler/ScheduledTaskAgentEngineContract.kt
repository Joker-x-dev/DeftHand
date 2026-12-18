package com.joker.defthand.feature.ai.impl.runtime.scheduler

import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTask

/** 单次模型运行的结果类别。 */
internal enum class ScheduledTaskEngineStatus {
    /** 模型正常完成并给出最终正文。 */
    COMPLETED,
    /** 运行失败或未配置可用模型。 */
    FAILED,
    /** 运行被取消。 */
    CANCELLED,
}

/**
 * 单次模型运行的结果。
 *
 * @property status 结果类别
 * @property content 正常完成时的最终正文
 * @property message 失败时的可展示原因
 * @property modelLabel 本次使用的模型展示名
 */
internal data class ScheduledTaskEngineOutcome(
    val status: ScheduledTaskEngineStatus,
    val content: String = "",
    val message: String = "",
    val modelLabel: String = "",
)

/** 定时任务模型执行入口，便于用假实现替换模型调用验证运行编排。 */
internal fun interface ScheduledTaskEngine {
    /** 以任务配置运行一次模型链路，返回最终结果。 */
    suspend fun run(
        task: ScheduledTask,
        context: ScheduledTaskRunContext,
        history: List<ConversationMessage>,
        control: ScheduledTaskRunControl,
    ): ScheduledTaskEngineOutcome
}
