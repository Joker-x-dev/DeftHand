package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.impl.model.BuiltinTool
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema

/**
 * 录制与规则管理工具目录。
 *
 * @author Joker.X
 */
internal class AgentAutomationToolCatalog : AgentToolCatalogSection {

    /** 分区类别。 */
    override val category: AgentToolCategory = AgentToolCategory.AUTOMATION

    override fun descriptors(
        options: AgentToolCatalogOptions,
        capabilities: AgentToolCapabilities,
    ): List<AgentToolDescriptor> = listOf(
            agentToolDescriptor(
                name = BuiltinTool.MANAGE_AUTOMATION,
                description = "管理已有录制与规则：列出、改名、启停、保留步骤/规则、删除。用户明确要求管理录制或规则时调用。",
                properties = linkedMapOf(
                    "op" to AgentToolSchema.enumString(
                        "操作：macro.list、macro.keepSteps、macro.rename、macro.setEnabled、macro.delete。",
                        "macro.list",
                        "macro.steps",
                        "macro.keepSteps",
                        "macro.rename",
                        "macro.setEnabled",
                        "macro.delete",
                        "rule.list",
                        "rule.steps",
                        "rule.keepRules",
                        "rule.rename",
                        "rule.setEnabled",
                        "rule.delete",
                    ),
                    "name" to AgentToolSchema.text("录制名称，除 macro.list 外必填。", maxLength = 200),
                    "new_name" to AgentToolSchema.text("新名称，macro.rename 时必填。", maxLength = 200),
                    "enabled" to AgentToolSchema.boolean("macro.setEnabled 时的目标状态。"),
                    "keep" to AgentToolSchema.integerArray(
                        "macro.keepSteps / rule.keepRules 要保留的序号，从 1 开始。",
                        minimum = 1,
                        maxItems = 500,
                    ),
                    "subscription" to AgentToolSchema.text("规则订阅名称。", maxLength = 200),
                    "group" to AgentToolSchema.text("规则组名称；rule.delete 为空时删除整个订阅。", maxLength = 200),
                ),
                required = listOf("op"),
            ),

    )
}
