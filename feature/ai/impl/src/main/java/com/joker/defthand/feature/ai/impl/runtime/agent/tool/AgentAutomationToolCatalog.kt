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

    /**
     * @param options 工具目录选项
     * @param capabilities 当前运行环境能力
     * @return 自动化管理工具定义
     */
    override fun descriptors(
        options: AgentToolCatalogOptions,
        capabilities: AgentToolCapabilities,
    ): List<AgentToolDescriptor> = listOf(
            agentToolDescriptor(
                name = BuiltinTool.MANAGE_AUTOMATION,
                description = "根据快照新建、插入、修复录制与规则，重排、修改延迟和时长，列出、改名、启停、保留步骤/规则、删除。用户明确要求管理录制或规则时调用。",
                properties = linkedMapOf(
                    "op" to AgentToolSchema.enumString(
                        "按需列出快照，rule.create 按快照新建点击规则，retarget 更新指定步骤，macro.input 修改输入。",
                        "macro.create",
                        "macro.insert",
                        "macro.reorder",
                        "macro.timing",
                        "rule.insert",
                        "rule.reorder",
                        "rule.timing",
                        "snapshot.list",
                        "snapshot.search",
                        "macro.retarget",
                        "macro.input",
                        "rule.create",
                        "rule.retarget",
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
                    "snapshot_id" to AgentToolSchema.text("snapshot.list 返回的快照编号。"),
                    "package_name" to AgentToolSchema.text("快照和目标规则所属包名。"),
                    "order" to AgentToolSchema.integerArray("reorder 按新顺序列出全部原序号，不重复。", minimum = 1, maxItems = 500),
                    "delay_ms" to AgentToolSchema.integer("执行前等待毫秒。", minimum = 0, maximum = 10000),
                    "duration_ms" to AgentToolSchema.integer("按压或滑动毫秒，规则按压使用原生定点手势。", minimum = 1, maximum = 10000),
                    "gesture" to AgentToolSchema.enumString("按快照新建或插入的动作。", "click", "longClick"),
                    "step" to AgentToolSchema.integer("编辑或插入位置，从 1 开始，末尾追加用步数加一。", minimum = 1),
                    "target" to AgentToolSchema.text("snapshot.search 的关键词或编辑时的目标完整文本、描述、资源 ID。"),
                    "text" to AgentToolSchema.text("macro.input 的替换内容。"),
                    "name" to AgentToolSchema.text("仅用于 macro 操作的录制名称。", maxLength = 200),
                    "new_name" to AgentToolSchema.text("macro.rename 和 rule.rename 必填的新名称。", maxLength = 200),
                    "enabled" to AgentToolSchema.boolean("macro.setEnabled 和 rule.setEnabled 必填的目标状态。"),
                    "keep" to AgentToolSchema.integerArray(
                        "macro.keepSteps / rule.keepRules 要保留的序号，从 1 开始。",
                        minimum = 1,
                        maxItems = 500,
                    ),
                    "subscription" to AgentToolSchema.text("rule.steps 和规则编辑必填的订阅名称。", maxLength = 200),
                    "delete_subscription" to AgentToolSchema.boolean("仅明确要求删除整份订阅时传 true，禁止同时传组名。"),
                    "group" to AgentToolSchema.text("删除规则组时必填，整份订阅删除时省略。", maxLength = 200),
                ),
                required = listOf("op"),
            ),

    )
}
