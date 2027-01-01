package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.impl.model.BuiltinTool
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 通知工具目录。
 *
 * 声明当前通知栏读取与通知历史检索工具的 Schema。参数名、必填项与取值范围取自 Eta 同名工具，
 * 模型侧调用契约保持一致。
 *
 * 两个工具都由 [AgentSensitiveToolPolicy] 标记为敏感，原始参数与结果不写入持久会话。
 * 分组开关 [AgentToolCatalogOptions.deviceSensitiveReadTools] 关闭时整个分区不参与发布。
 * 执行侧依赖通知使用权与通知历史仓库，该仓库尚未随本分区交付，目录只声明调用契约。
 *
 * @author Joker.X
 */
internal class AgentNotificationToolCatalog : AgentToolCatalogSection {

    /** 分区类别。 */
    override val category: AgentToolCategory = AgentToolCategory.NOTIFICATION

    /**
     * 列出通知工具条目。
     *
     * @param options 目录开关，关闭设备敏感读取分组时返回空列表
     * @param capabilities 当前设备能力快照，通知工具不按其收窄，可用性由目录组装器统一裁决
     * @return 通知工具条目列表
     * @author Joker.X
     */
    override fun descriptors(
        options: AgentToolCatalogOptions,
        capabilities: AgentToolCapabilities,
    ): List<AgentToolDescriptor> {
        if (!options.deviceSensitiveReadTools) return emptyList()
        return listOf(
            agentToolDescriptor(
                name = BuiltinTool.RECENT_NOTIFICATIONS,
                description = "读取当前通知栏中的通知标题与正文。结果不写入持久会话。",
                properties = linkedMapOf(
                    "package_name" to AgentToolSchema.text("可选的精确应用包名过滤。", maxLength = 255),
                    "limit" to AgentToolSchemaExtensions.integer(
                        "最多返回数量，默认 10。",
                        minimum = 1,
                        maximum = 20,
                    ),
                ),
            ),
            agentToolDescriptor(
                name = BuiltinTool.SEARCH_NOTIFICATION_HISTORY,
                description = "检索用户在授予通知使用权后记录的最近 7 天通知。原始结果不写入持久会话。",
                properties = linkedMapOf(
                    "query" to AgentToolSchema.text("可选标题或正文关键词。", maxLength = 200),
                    "package_name" to AgentToolSchema.text("可选精确包名。", maxLength = 255),
                    "max_age_hours" to AgentToolSchemaExtensions.integer(
                        "回溯小时数，默认 24。",
                        minimum = 1,
                        maximum = 168,
                    ),
                    "limit" to AgentToolSchemaExtensions.integer(
                        "最多返回数量，默认 20。",
                        minimum = 1,
                        maximum = 50,
                    ),
                ),
            ),
        )
    }
}
