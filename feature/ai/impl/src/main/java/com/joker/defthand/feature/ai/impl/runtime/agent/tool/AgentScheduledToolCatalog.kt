package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskToolCatalog

/** 定时任务管理工具分区：只在主对话目录允许时发布。 */
internal class AgentScheduledToolCatalog : AgentToolCatalogSection {

    /** 分区类别。 */
    override val category: AgentToolCategory = AgentToolCategory.SCHEDULED

    override fun descriptors(
        options: AgentToolCatalogOptions,
        capabilities: AgentToolCapabilities,
    ): List<AgentToolDescriptor> =
        if (options.scheduledTaskManage) listOf(ScheduledTaskToolCatalog.manageDescriptor()) else emptyList()
}
