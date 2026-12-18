package com.joker.defthand.feature.ai.impl.runtime.scheduler

import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor

/** 定时任务自作用域工具定义集合：更新记事本与上报交付结论。 */
internal object ScheduledTaskSelfToolCatalog {
    /** 返回当前任务的记事本与交付上报工具描述。 */
    fun descriptors(): List<AgentToolDescriptor> = ScheduledTaskToolCatalog.selfRunDescriptors()
}
