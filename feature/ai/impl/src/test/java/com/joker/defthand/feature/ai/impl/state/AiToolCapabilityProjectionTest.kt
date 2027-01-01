package com.joker.defthand.feature.ai.impl.state

import com.joker.defthand.feature.ai.impl.model.availability
import com.joker.defthand.feature.ai.impl.model.ToolAvailabilityFilter
import com.joker.defthand.feature.ai.api.datastore.AiToolCatalogSettings
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentToolCategory
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolRequirementRegistry
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.model.AiToolAuthTarget
import com.joker.defthand.feature.ai.impl.model.AiToolGroup
import com.joker.defthand.feature.ai.impl.model.AiToolItem
import com.joker.defthand.feature.ai.impl.model.AiToolRequirementHint

/**
 * 工具能力投影测试。
 *
 * 覆盖当前设备过滤、能力提示优先级、授权入口映射与分类筛选标签；投影决定「当前设备」与
 * 「全部能力」两个标签页的真实差异，也决定工具行的提示与授权入口。
 *
 * @author Joker.X
 */
class AiToolCapabilityProjectionTest {

    /** 工具需求注册表。 */
    private val registry = DefaultAgentToolRequirementRegistry()

    /** 打开文件、敏感读取与设备控制分组的布局。 */
    private val layout = AiToolCatalogLayout(
        registry = registry,
        implementedTools = emptySet(),
    )

    /** 打开所需分组的设置。 */
    private val settings = AiToolCatalogSettings(
        terminalTools = true,
        deviceSensitiveReadTools = true,
    )

    /** 可连接高级权限的工具保留入口。 */
    @Test
    fun `可连接高级权限的工具保留入口`() {
        val tools = projected(rootAvailable = false).associateBy { tool -> tool.name }
        val brightness = assertNotNull(tools["set_brightness"])
        assertTrue(brightness.visibleOnCurrentDevice)
        assertEquals(AiToolRequirementHint.PRIVILEGE, brightness.requirementHint)
        assertEquals(AiToolAuthTarget.PRIVILEGE_SERVICE, brightness.authTarget)
        assertTrue(assertNotNull(tools["tap"]).visibleOnCurrentDevice)
    }

    /** 状态筛选保留开关意愿，重新连接后恢复可用状态。 */
    @Test
    fun availabilityTracksConnectionAndIntent() {
        val tool = projected(rootAvailable = false).first { it.name == "set_brightness" }
            .copy(implemented = true, enabled = true)
        assertEquals(ToolAvailabilityFilter.PENDING, tool.availability)
        assertEquals(ToolAvailabilityFilter.DISABLED, tool.copy(enabled = false).availability)
        assertEquals(ToolAvailabilityFilter.LIMITED, tool.copy(implemented = false).availability)
        val connected = AgentToolCapabilities(rootAvailable = false, shellAvailable = true)
        assertEquals(ToolAvailabilityFilter.READY, tool.project(connected, registry).availability)
    }

    /** 无障碍缺失时工具仍展示，并提示开启无障碍。 */
    @Test
    fun `无障碍缺失时展示提示`() {
        val tools = projected(accessibilityAvailable = false).associateBy { tool -> tool.name }
        val tap = assertNotNull(tools["tap"])
        assertTrue(tap.visibleOnCurrentDevice)
        assertEquals(AiToolRequirementHint.ACCESSIBILITY, tap.requirementHint)
        assertEquals(AiToolAuthTarget.PERMISSION_CENTER, tap.authTarget)
    }

    /** 工作区读取不依赖 Root。 */
    @Test
    fun `Root 缺失时降级工具保留`() {
        val tools = projected(rootAvailable = false).associateBy { tool -> tool.name }
        val readImage = assertNotNull(tools["read_image"])
        assertTrue(readImage.visibleOnCurrentDevice)
        assertNull(readImage.requirementHint)
        assertNull(readImage.authTarget)
        assertNull(assertNotNull(tools["set_volume"]).requirementHint)
    }

    /** 通知使用权缺失时提示通知授权。 */
    @Test
    fun `通知使用权缺失时给出入口`() {
        val tools = projected(
            rootAvailable = false,
            notificationsAllowed = false,
        ).associateBy { tool -> tool.name }
        val notifications = assertNotNull(tools["recent_notifications"])
        assertTrue(notifications.visibleOnCurrentDevice)
        assertEquals(AiToolRequirementHint.NOTIFICATION_ACCESS, notifications.requirementHint)
        assertEquals(AiToolAuthTarget.PERMISSION_CENTER, notifications.authTarget)
    }

    /** 当前设备过滤移除空分组。 */
    @Test
    fun `当前设备过滤移除空分组`() {
        val groups = listOf(
            AiToolGroup(
                category = AgentToolCategory.DEVICE_SENSITIVE_ACTION,
                tools = listOf(previewItem("set_device_state", visibleOnCurrentDevice = false)),
            ),
            AiToolGroup(
                category = AgentToolCategory.GESTURE,
                tools = listOf(previewItem("tap", visibleOnCurrentDevice = true)),
            ),
        )
        val filtered = groups.filterForCurrentDevice()
        assertEquals(1, filtered.size)
        assertEquals(AgentToolCategory.GESTURE, filtered.first().category)
    }

    /** 当前设备与全部能力可见数量不同，标签页与筛选计数分别取自对应集合。 */
    @Test
    fun `当前设备与全部能力可见数量不同`() {
        val all = layout.groups(settings)
            .project(capabilities(rootAvailable = false, accessibilityAvailable = false), registry)
        val visible = all.filterForCurrentDevice()
        val allCount = all.sumOf { group -> group.tools.size }
        val visibleCount = visible.sumOf { group -> group.tools.size }
        assertTrue(visibleCount < allCount)
        // 未接入后端的工具只出现在全部能力页。
        assertTrue(all.flatMap { group -> group.tools }.any { tool -> !tool.visibleOnCurrentDevice })
        assertTrue(visible.flatMap { group -> group.tools }.any { tool -> tool.name == "set_brightness" })
        // 分类筛选标签的总数跟随当前标签页的集合，标签页数量与筛选计数同源。
        val entries = all.asToolSections().flatMap { group -> group.tools.map { it.name } }
        assertEquals(57, all.toFilterChips().first().totalCount)
        assertEquals(entries.size, entries.distinct().size)
        assertEquals(allCount, all.asToolSections().sumOf { group -> group.tools.sumOf { it.actionNames.size } })
        assertEquals(visibleCount, visible.asToolSections().sumOf { group -> group.tools.sumOf { it.actionNames.size } })
        assertTrue(visible.toFilterChips().first().totalCount <= all.toFilterChips().first().totalCount)
    }

    /** 合并入口保留未启用动作，避免批量补齐时跳过整个入口。 */
    @Test
    fun partiallyEnabledDomain() {
        val tools = listOf("recent_notifications", "search_notification_history").mapIndexed { index, name ->
            previewItem(name, true).copy(implemented = true, enabled = index == 0)
        }
        val group = listOf(AiToolGroup(AgentToolCategory.NOTIFICATION, tools)).asToolSections().single()
        assertTrue(group.tools.single().enabled)
        assertEquals(setOf("search_notification_history"), group.tools.single().missingActions)
        assertTrue(!group.allEnabled)
    }

    /** 分类筛选标签首项为全部工具。 */
    @Test
    fun `筛选标签首项为全部`() {
        val groups = projectedGroups()
        val chips = groups.toFilterChips()
        val all = chips.first()
        assertNull(all.category)
        assertEquals(groups.asToolSections().sumOf { it.enabledCount }, all.enabledCount)
        assertEquals(chips.drop(1).sumOf { it.totalCount }, all.totalCount)
        assertNotNull(chips.firstOrNull { chip -> chip.category == AgentToolCategory.SCREEN })
    }

    /** 屏幕、应用、设备和个人数据保持独立，领域行不重复显示底层动作。 */
    @Test
    fun domainRowsAreFlat() {
        val groups = projectedGroups()
        val sections = groups.asToolSections()
        val filtered = sections.filterByCategory(AgentToolCategory.SCREEN)
        val names = filtered.flatMap { it.tools }.map { it.name }
        assertTrue(names.containsAll(listOf("observe_screen", "tap", "present_to_user")))
        assertTrue(sections.single { it.category == AgentToolCategory.PHONE }.tools.any { it.name == "launch_app" })
        val device = sections.single { it.category == AgentToolCategory.DEVICE_DIRECT }
        assertEquals(listOf("device_info", "device_control", "alarm"), device.tools.map { it.name })
        assertEquals(listOf("personal_search", "personal_activity", "read_credentials"),
            sections.single { it.category == AgentToolCategory.NOTIFICATION }.tools.map { it.name })
        assertEquals(sections.toSet(), sections.asToolSections().toSet())
        assertEquals(groups.toSet(), groups.filterByCategory(null).toSet())
        assertEquals(groups.asToolSections().single { it.category == AgentToolCategory.SCREEN }.tools.size, groups.toFilterChips().single { it.category == AgentToolCategory.SCREEN }.totalCount)
    }

    /**
     * 构造能力投影后的全部分组。
     *
     * @param rootAvailable 是否具备 Root
     * @param accessibilityAvailable 是否具备无障碍
     * @param notificationsAllowed 是否具备通知使用权
     * @return 投影后的分组
     * @author Joker.X
     */
    private fun projected(
        rootAvailable: Boolean = true,
        accessibilityAvailable: Boolean = true,
        notificationsAllowed: Boolean = true,
    ): List<AiToolItem> = layout.groups(settings)
        .project(
            capabilities(
                rootAvailable = rootAvailable,
                accessibilityAvailable = accessibilityAvailable,
                notificationsAllowed = notificationsAllowed,
            ),
            registry,
        )
        .flatMap { group -> group.tools }

    /**
     * 构造能力投影后的全部分组。
     *
     * @return 投影后的分组
     * @author Joker.X
     */
    private fun projectedGroups(): List<AiToolGroup> = layout.groups(settings)
        .project(capabilities(), registry)
        .filterForCurrentDevice()

    /**
     * 构造设备能力快照。
     *
     * @param rootAvailable 是否具备 Root
     * @param accessibilityAvailable 是否具备无障碍
     * @param notificationsAllowed 是否具备通知使用权
     * @return 设备能力快照
     * @author Joker.X
     */
    private fun capabilities(
        rootAvailable: Boolean = true,
        accessibilityAvailable: Boolean = true,
        notificationsAllowed: Boolean = true,
    ): AgentToolCapabilities = AgentToolCapabilities(
        rootAvailable = rootAvailable,
        accessibilityAvailable = accessibilityAvailable,
        notificationsAllowed = notificationsAllowed,
        usageAllowed = true,
        locationAllowed = true,
        calendarReadable = true,
        calendarWritable = true,
    )

    /**
     * 构造预览用工具条目。
     *
     * @param name 工具名
     * @param visibleOnCurrentDevice 当前设备是否可见
     * @return 工具条目
     * @author Joker.X
     */
    private fun previewItem(name: String, visibleOnCurrentDevice: Boolean): AiToolItem = AiToolItem(
        name = name,
        description = "",
        enabled = true,
        implemented = true,
        requiredOptions = emptySet(),
        requirement = LocalToolRequirement(rootRequirement = RootRequirement.NONE),
        visibleOnCurrentDevice = visibleOnCurrentDevice,
    )
}
