package com.joker.defthand.feature.ai.impl.preview

import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentToolCategory
import com.joker.defthand.feature.ai.impl.model.AiToolAuthTarget
import com.joker.defthand.feature.ai.impl.model.AiToolFilterChip
import com.joker.defthand.feature.ai.impl.model.AiToolItem
import com.joker.defthand.feature.ai.impl.model.AiToolGroup
import com.joker.defthand.feature.ai.impl.model.AiToolRequirementHint
import com.joker.defthand.feature.ai.impl.state.authTarget

/**
 * 工具列表页的静态预览数据。
 *
 * 覆盖已接入、未接入、Root 与无障碍提示，供页面与组件预览共用。
 *
 * @author Joker.X
 */
internal object AgentToolsPreviewData {

    /** 构造当前设备预览分组：只保留当前设备可见的工具。 */
    fun currentDeviceGroups(): List<AiToolGroup> = allGroups()
        .map { group -> group.copy(tools = group.tools.filter { tool -> tool.visibleOnCurrentDevice }) }
        .filter { group -> group.tools.isNotEmpty() }

    /** 构造全部能力预览分组。 */
    fun allGroups(): List<AiToolGroup> = listOf(
        AiToolGroup(
            category = AgentToolCategory.SCREEN,
            tools = listOf(
                tool(
                    name = "observe_screen",
                    description = "读取当前屏幕节点与可见文字，并附加可用于后续节点操作的原图。",
                    enabled = true,
                    implemented = true,
                ),
            ),
        ),
        AiToolGroup(
            category = AgentToolCategory.GESTURE,
            tools = listOf(
                tool(
                    name = "tap",
                    description = "在屏幕上点击指定坐标，坐标含义由 coordinate_space 决定。",
                    enabled = true,
                    implemented = true,
                ),
                tool(
                    name = "press_key",
                    description = "按下返回、主页、最近任务或粘贴等系统按键。",
                    enabled = false,
                    implemented = false,
                    hint = AiToolRequirementHint.ACCESSIBILITY,
                    authTarget = AiToolAuthTarget.PERMISSION_CENTER,
                ),
            ),
        ),
        AiToolGroup(
            category = AgentToolCategory.DEVICE_SENSITIVE_READ,
            tools = listOf(
                tool(
                    name = "get_logcat",
                    description = "有界读取并过滤最近的系统日志，用于定位应用异常。",
                    enabled = false,
                    implemented = true,
                    hint = AiToolRequirementHint.ROOT_REQUIRED,
                    authTarget = AiToolAuthTarget.PRIVILEGE_SERVICE,
                    rootRequirement = RootRequirement.REQUIRED,
                    visibleOnCurrentDevice = false,
                ),
            ),
        ),
        AiToolGroup(
            category = AgentToolCategory.FILE,
            tools = listOf(
                tool(
                    name = "read_file",
                    description = "读取应用工作区内的文本文件内容。",
                    enabled = false,
                    implemented = true,
                ),
            ),
        ),
        AiToolGroup(
            category = AgentToolCategory.SKILL,
            tools = listOf(
                // 较长中文名用于检查名称换行，徽标与提示不得挤压名称。
                tool(
                    name = "skills_install_from_github",
                    description = "从公开 GitHub 仓库安装技能，按给定路径与提交精确重放。",
                    enabled = false,
                    implemented = false,
                ),
            ),
        ),
    )

    /**
     * 构造单个预览工具。
     *
     * @param name 工具名
     * @param description 工具说明
     * @param enabled 是否启用
     * @param implemented 执行层是否接入
     * @param hint 能力提示
     * @param authTarget 授权入口
     * @param rootRequirement Root 权限要求
     * @param visibleOnCurrentDevice 当前设备是否可见
     * @return 预览工具
     */
    fun tool(
        name: String,
        description: String,
        enabled: Boolean,
        implemented: Boolean,
        hint: AiToolRequirementHint? = null,
        authTarget: AiToolAuthTarget? = null,
        rootRequirement: RootRequirement = RootRequirement.NONE,
        visibleOnCurrentDevice: Boolean = true,
    ): AiToolItem = AiToolItem(
        name = name,
        description = description,
        enabled = enabled,
        implemented = implemented,
        requiredOptions = emptySet(),
        requirement = LocalToolRequirement(rootRequirement = rootRequirement),
        requirementHint = hint,
        authTarget = authTarget,
        visibleOnCurrentDevice = visibleOnCurrentDevice,
    )

    /**
     * 构造与预览分组一致的筛选标签。
     *
     * @param groups 预览分组
     * @return 分类筛选标签
     */
    fun filterChips(groups: List<AiToolGroup>): List<AiToolFilterChip> = buildList {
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
