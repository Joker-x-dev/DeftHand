package com.joker.defthand.feature.ai.impl.state

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolRequirementRegistry
import com.joker.defthand.feature.ai.api.model.agent.ToolExecutionAccess
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentToolCategory
import com.joker.defthand.feature.ai.impl.model.AiToolAuthTarget
import com.joker.defthand.feature.ai.impl.model.AiToolFilterChip
import com.joker.defthand.feature.ai.impl.model.AiToolGroup
import com.joker.defthand.feature.ai.impl.model.ModelToolGroup
import com.joker.defthand.feature.ai.impl.model.AiToolDisplay
import com.joker.defthand.feature.ai.impl.model.AiToolItem
import com.joker.defthand.feature.ai.impl.model.AiToolRequirementHint

/**
 * 工具能力投影。
 *
 * 把工具目录条目与当前设备能力快照结合，推导能力提示、授权入口与当前设备可见性；
 * 「当前设备」与「全部能力」两个标签页共用同一份投影结果，只在过滤阶段不同。
 * 投影是纯函数，不读取系统状态，能力快照由状态层统一提供。
 *
 * @author Joker.X
 */

/** 当前设备不可用的稳定原因码：这些工具在「当前设备」标签页中隐藏。 */
private val HIDDEN_ON_CURRENT_DEVICE = setOf(
    AgentToolCapabilities.CODE_DEVICE_UNSUPPORTED,
    AgentToolCapabilities.CODE_UNKNOWN_TOOL,
    AgentToolCapabilities.CODE_BACKEND_UNAVAILABLE,
    AgentToolCapabilities.CODE_LSPOSED_REQUIRED,
)

/**
 * 按设备能力填充工具条目。
 *
 * 能力提示由执行条件与可选增强共同决定，
 * 与需求声明的收敛顺序一致；同一工具只会展示最需要优先处理的一项提示。
 *
 * @param capabilities 当前设备能力快照
 * @param registry 工具需求注册表
 * @return 带能力提示、授权入口与可见性的工具条目
 * @author Joker.X
 */
internal fun AiToolItem.project(
    capabilities: AgentToolCapabilities,
    registry: AgentToolRequirementRegistry,
): AiToolItem {
    val unavailableCode = capabilities.unavailableCode(name, registry)
    val hint = when {
        unavailableCode == AgentToolCapabilities.CODE_BACKEND_UNAVAILABLE -> AiToolRequirementHint.UNIMPLEMENTED
        unavailableCode == AgentToolCapabilities.CODE_DEVICE_UNSUPPORTED -> AiToolRequirementHint.UNSUPPORTED
        unavailableCode == AgentToolCapabilities.CODE_PRIVILEGE_REQUIRED -> AiToolRequirementHint.PRIVILEGE
        unavailableCode == AgentToolCapabilities.CODE_ROOT_REQUIRED ->
            AiToolRequirementHint.ROOT_REQUIRED

        unavailableCode == AgentToolCapabilities.CODE_ACCESSIBILITY_UNAVAILABLE ->
            AiToolRequirementHint.ACCESSIBILITY

        unavailableCode == AgentToolCapabilities.CODE_NOTIFICATION_ACCESS_REQUIRED ->
            AiToolRequirementHint.NOTIFICATION_ACCESS

        unavailableCode == AgentToolCapabilities.CODE_APP_USAGE_ACCESS_REQUIRED ->
            AiToolRequirementHint.USAGE_ACCESS

        unavailableCode == AgentToolCapabilities.CODE_LOCATION_PERMISSION_REQUIRED ->
            AiToolRequirementHint.LOCATION_ACCESS

        unavailableCode == AgentToolCapabilities.CODE_CALENDAR_PERMISSION_REQUIRED ->
            AiToolRequirementHint.CALENDAR_ACCESS

        requirement.colorOs && !capabilities.colorOs ->
            AiToolRequirementHint.COLOROS_ONLY

        requirement.execution == ToolExecutionAccess.OPTIONAL_PRIVILEGE && !capabilities.privilegeAvailable ->
            AiToolRequirementHint.PRIVILEGE_OPTIONAL

        else -> null
    }
    return copy(
        enabled = enabled && unavailableCode != AgentToolCapabilities.CODE_BACKEND_UNAVAILABLE,
        requirementHint = hint,
        authTarget = hint.authTarget(),
        visibleOnCurrentDevice = unavailableCode !in HIDDEN_ON_CURRENT_DEVICE,
    )
}

/**
 * 投影整个分组列表。
 *
 * @param capabilities 当前设备能力快照
 * @param registry 工具需求注册表
 * @return 完成能力投影的分组列表
 * @author Joker.X
 */
internal fun List<AiToolGroup>.project(
    capabilities: AgentToolCapabilities,
    registry: AgentToolRequirementRegistry,
): List<AiToolGroup> = map { group ->
    group.copy(tools = group.tools.map { tool -> tool.project(capabilities, registry) })
}

/**
 * 过滤出当前设备可用的工具。
 *
 * 缺少可补齐的系统授权（无障碍、通知、使用情况、定位、日历）不会隐藏工具，
 * 由能力提示与授权入口引导补齐；设备不支持、缺少实现或未知的工具被隐藏。
 *
 * @return 当前设备可见的分组，空分组被移除
 * @author Joker.X
 */
internal fun List<AiToolGroup>.filterForCurrentDevice(): List<AiToolGroup> = mapNotNull { group ->
    val visible = group.tools.filter { tool -> tool.visibleOnCurrentDevice }
    if (visible.isEmpty()) null else group.copy(tools = visible)
}

/** 按使用目的归并筛选入口，权限与批量开关仍使用独立的原始分组。 */
internal val AgentToolCategory.filterCategory: AgentToolCategory
    get() = when (this) {
        AgentToolCategory.GESTURE -> AgentToolCategory.SCREEN
        AgentToolCategory.DEVICE_SENSITIVE_READ, AgentToolCategory.DEVICE_SENSITIVE_ACTION -> AgentToolCategory.DEVICE_DIRECT
        AgentToolCategory.BROWSER -> AgentToolCategory.WEB
        AgentToolCategory.IMAGE_GEN -> AgentToolCategory.FILE
        AgentToolCategory.SCHEDULED -> AgentToolCategory.AUTOMATION
        AgentToolCategory.SUBAGENT -> AgentToolCategory.SKILL
        else -> this
    }

/**
 * 相同用途下按操作顺序展示独立分组。
 * @param category 当前用途，空值表示全部
 * @return 当前筛选范围内的分组
 */
internal fun List<AiToolGroup>.filterByCategory(category: AgentToolCategory?): List<AiToolGroup> =
    filter { category == null || it.category.filterCategory == category.filterCategory }
        .sortedBy { it.category.filterCategory.ordinal }

/**
 * 按用途汇聚同一入口下的动作，筛选完成后再合并，避免批量操作涉及隐藏项。
 * @return 与分类标签和批量开关共享的展示分区
 */
internal fun List<AiToolGroup>.asToolSections(): List<AiToolGroup> {
    val sections = linkedMapOf<AgentToolCategory, MutableList<AiToolItem>>()
    for (group in filterByCategory(null)) {
        for (tool in group.tools) {
            val domain = ModelToolGroup.byAction[tool.name]
            val category = when (domain) {
                null -> when (tool.name) {
                    "present_to_user", "release_gui", "observe_screen", "ask_explorer" -> AgentToolCategory.SCREEN
                    "press_key", "open_system_panel", "wait_for_package" -> AgentToolCategory.PHONE
                    else -> group.category.filterCategory
                }
                ModelToolGroup.PERSONAL_SEARCH, ModelToolGroup.PERSONAL_ACTIVITY, ModelToolGroup.READ_CREDENTIALS -> AgentToolCategory.NOTIFICATION
                else -> AgentToolCategory.DEVICE_DIRECT
            }
            sections.getOrPut(category) { mutableListOf() }.add(tool)
        }
    }
    return sections.map { (category, tools) ->
        val rows = tools.groupBy { ModelToolGroup.byAction[it.name]?.id ?: it.name }.map { (id, members) ->
            val domain = ModelToolGroup.byId[id]
            if (domain == null || members.first().name == id) members.first() else domain.row(members)
        }
        // 领域入口顺序固定，不受设备权限或历史单项开关影响。
        AiToolGroup(category, rows.sortedBy { ModelToolGroup.byId[it.name]?.ordinal ?: Int.MAX_VALUE })
    }
}

/**
 * 一个领域只有一个开关。已有部分子动作被禁用时保留其意图，执行前仍按动作校验。
 * @param members 当前范围内的动作
 * @return 用于列表和详情的领域工具
 */
private fun ModelToolGroup.row(members: List<AiToolItem>): AiToolItem {
    val usable = members.filter { it.visibleOnCurrentDevice && it.implemented }
    val active = members.filter { it.enabled && it.implemented }
    val relevant = active.ifEmpty { usable }.ifEmpty { members }
    val commonHint = relevant.map { it.requirementHint }.distinct().singleOrNull()
    val names = members.joinToString("、") { AiToolDisplay.name(it.name) }
    return AiToolItem(
        name = id,
        description = "$summary。\n\n包含：$names。\n\n执行时按具体操作检查权限，开启工具不会授予系统权限。",
        enabled = active.isNotEmpty(),
        missingActions = usable.filterNot { it.enabled }.map { it.name }.toSet(),
        implemented = members.any { it.implemented },
        requiredOptions = members.flatMap { it.requiredOptions }.toSet(),
        requirement = relevant.first().requirement,
        requirementHint = commonHint,
        authTarget = commonHint.authTarget(),
        visibleOnCurrentDevice = members.any { it.visibleOnCurrentDevice },
        actionNames = members.flatMap { it.actionNames }.toSet(),
    )
}

/**
 * 按合并后的实际入口计算标签数，展开子动作不改变数量。
 * @return 全部及各用途的入口统计
 */
internal fun List<AiToolGroup>.toFilterChips(): List<AiToolFilterChip> {
    val groups = asToolSections()
    return buildList {
        add(AiToolFilterChip(null, groups.sumOf { it.enabledCount }, groups.sumOf { it.tools.size }))
        groups.forEach { add(AiToolFilterChip(it.category, it.enabledCount, it.tools.size)) }
    }
}

/**
 * 能力提示对应的授权入口。
 *
 * Root 相关提示打开高级权限页；系统授权缺失打开权限中心；设备能力不支持时没有可用入口。
 *
 * @return 授权入口，没有可补齐项时为 null
 * @author Joker.X
 */
internal fun AiToolRequirementHint?.authTarget(): AiToolAuthTarget? = when (this) {
    AiToolRequirementHint.PRIVILEGE,
    AiToolRequirementHint.ROOT_REQUIRED,
    AiToolRequirementHint.PRIVILEGE_OPTIONAL,
    -> AiToolAuthTarget.PRIVILEGE_SERVICE

    AiToolRequirementHint.ACCESSIBILITY,
    AiToolRequirementHint.NOTIFICATION_ACCESS,
    AiToolRequirementHint.USAGE_ACCESS,
    AiToolRequirementHint.LOCATION_ACCESS,
    AiToolRequirementHint.CALENDAR_ACCESS,
    -> AiToolAuthTarget.PERMISSION_CENTER

    AiToolRequirementHint.UNIMPLEMENTED,
    AiToolRequirementHint.UNSUPPORTED,
    AiToolRequirementHint.COLOROS_ONLY,
    null,
    -> null
}
