package com.joker.defthand.feature.ai.impl.state

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolRequirementRegistry
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentToolCategory
import com.joker.defthand.feature.ai.impl.model.AiToolAuthTarget
import com.joker.defthand.feature.ai.impl.model.AiToolFilterChip
import com.joker.defthand.feature.ai.impl.model.AiToolGroup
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
    AgentToolCapabilities.CODE_ROOT_REQUIRED,
    AgentToolCapabilities.CODE_LSPOSED_REQUIRED,
)

/**
 * 按设备能力填充工具条目。
 *
 * 能力提示按「必须 Root → 无障碍 → 系统授权 → ColorOS → Root 降级」的顺序判定，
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
        requirement.rootRequirement == RootRequirement.REQUIRED && !capabilities.rootAvailable ->
            AiToolRequirementHint.ROOT_REQUIRED

        requirement.accessibility && !capabilities.accessibilityAvailable ->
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

        requirement.rootRequirement == RootRequirement.PARTIAL && !capabilities.rootAvailable ->
            AiToolRequirementHint.ROOT_PARTIAL

        else -> null
    }
    return copy(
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
 * 由能力提示与授权入口引导补齐；只有设备不支持或必须特权才能执行的工具被隐藏。
 *
 * @return 当前设备可见的分组，空分组被移除
 * @author Joker.X
 */
internal fun List<AiToolGroup>.filterForCurrentDevice(): List<AiToolGroup> = mapNotNull { group ->
    val visible = group.tools.filter { tool -> tool.visibleOnCurrentDevice }
    if (visible.isEmpty()) null else group.copy(tools = visible)
}

/**
 * 按分类筛选分组。
 *
 * @param category 分区类别，null 表示展示全部分组
 * @return 筛选后的分组
 * @author Joker.X
 */
internal fun List<AiToolGroup>.filterByCategory(category: AgentToolCategory?): List<AiToolGroup> =
    if (category == null) this else filter { group -> group.category == category }

/**
 * 构造分类筛选标签。
 *
 * 首项固定为全部工具，其余按分组声明顺序排列；计数只统计传入分组，因此随标签页过滤而变化。
 *
 * @return 分类筛选标签
 * @author Joker.X
 */
internal fun List<AiToolGroup>.toFilterChips(): List<AiToolFilterChip> {
    val groups = this
    return buildList {
        add(
            AiToolFilterChip(
                category = null,
                enabledCount = groups.sumOf { group -> group.enabledCount },
                totalCount = groups.sumOf { group -> group.tools.size },
            ),
        )
        groups.forEach { group ->
            add(
                AiToolFilterChip(
                    category = group.category,
                    enabledCount = group.enabledCount,
                    totalCount = group.tools.size,
                ),
            )
        }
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
    AiToolRequirementHint.ROOT_REQUIRED,
    AiToolRequirementHint.ROOT_PARTIAL,
    -> AiToolAuthTarget.PRIVILEGE_SERVICE

    AiToolRequirementHint.ACCESSIBILITY,
    AiToolRequirementHint.NOTIFICATION_ACCESS,
    AiToolRequirementHint.USAGE_ACCESS,
    AiToolRequirementHint.LOCATION_ACCESS,
    AiToolRequirementHint.CALENDAR_ACCESS,
    -> AiToolAuthTarget.PERMISSION_CENTER

    AiToolRequirementHint.COLOROS_ONLY,
    null,
    -> null
}
