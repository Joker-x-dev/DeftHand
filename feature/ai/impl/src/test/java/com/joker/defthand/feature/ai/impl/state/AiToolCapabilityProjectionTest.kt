package com.joker.defthand.feature.ai.impl.state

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

    /** 当前设备过滤隐藏必须 Root 的工具。 */
    @Test
    fun `当前设备过滤隐藏必须 Root 的工具`() {
        val tools = projected(rootAvailable = false).associateBy { tool -> tool.name }
        val brightness = assertNotNull(tools["set_brightness"])
        assertFalse(brightness.visibleOnCurrentDevice)
        assertEquals(AiToolRequirementHint.ROOT_REQUIRED, brightness.requirementHint)
        assertEquals(AiToolAuthTarget.PRIVILEGE_SERVICE, brightness.authTarget)
        assertTrue(assertNotNull(tools["tap"]).visibleOnCurrentDevice)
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

    /** Root 缺失时降级工具保留并提示 Root 授权。 */
    @Test
    fun `Root 缺失时降级工具保留`() {
        val tools = projected(rootAvailable = false).associateBy { tool -> tool.name }
        val readImage = assertNotNull(tools["read_image"])
        assertTrue(readImage.visibleOnCurrentDevice)
        assertEquals(AiToolRequirementHint.ROOT_PARTIAL, readImage.requirementHint)
        assertEquals(AiToolAuthTarget.PRIVILEGE_SERVICE, readImage.authTarget)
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
        // 必须 Root 的工具只出现在全部能力页。
        assertTrue(all.flatMap { group -> group.tools }.any { tool -> !tool.visibleOnCurrentDevice })
        assertFalse(visible.flatMap { group -> group.tools }.any { tool -> tool.name == "set_brightness" })
        // 分类筛选标签的总数跟随当前标签页的集合，标签页数量与筛选计数同源。
        assertEquals(allCount, all.toFilterChips().first().totalCount)
        assertEquals(visibleCount, visible.toFilterChips().first().totalCount)
        assertTrue(visible.toFilterChips().first().totalCount < all.toFilterChips().first().totalCount)
    }

    /** 分类筛选标签首项为全部工具。 */
    @Test
    fun `筛选标签首项为全部`() {
        val groups = projectedGroups()
        val chips = groups.toFilterChips()
        val all = chips.first()
        assertNull(all.category)
        assertEquals(groups.sumOf { group -> group.enabledCount }, all.enabledCount)
        assertEquals(groups.sumOf { group -> group.tools.size }, all.totalCount)
        assertNotNull(chips.firstOrNull { chip -> chip.category == AgentToolCategory.GESTURE })
    }

    /** 分类筛选只保留选中分组。 */
    @Test
    fun `分类筛选只保留选中分组`() {
        val groups = projectedGroups()
        val filtered = groups.filterByCategory(AgentToolCategory.GESTURE)
        assertEquals(1, filtered.size)
        assertEquals(AgentToolCategory.GESTURE, filtered.first().category)
        assertEquals(groups, groups.filterByCategory(null))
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
