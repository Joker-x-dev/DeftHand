package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 工具目录的动态工具合并测试。
 *
 * 覆盖运行期登记后进入目录、注销后退出目录、未接入执行器的工具被排除、与内置工具同名冲突以及
 * 既有禁用开关与能力过滤对动态工具同样生效。动态工具让模型可见目录随外部连接变化，
 * 合并规则错误会把不可执行的工具发布给模型。
 *
 * @author Joker.X
 */
class DefaultAgentToolCatalogDynamicTest {

    /** 待测需求注册表。 */
    private val requirements = DefaultAgentToolRequirementRegistry()

    /** 待测动态工具注册表。 */
    private val dynamicTools = AgentDynamicToolRegistry(requirements)

    /** 使用默认分区与动态工具来源的目录组装器。 */
    private val catalog = DefaultAgentToolCatalog(
        registry = requirements,
        sections = DefaultAgentToolCatalog.defaultSections(),
        dynamicTools = dynamicTools,
    )

    /** 具备 Root 能力的能力快照。 */
    private val capabilities = AgentToolCapabilities(rootAvailable = true)

    /** 动态工具执行器替身。 */
    private val executor = AgentDynamicToolExecutor { "执行结果" }

    /** 空动态来源不改变既有目录数量。 */
    @Test
    fun `空动态来源目录数量不变`() {
        assertEquals(50, catalog.schemas(capabilities).size)
        assertEquals(82, catalog.schemas(capabilities, ALL_OPTIONS).size)
    }

    /** 登记后的动态工具进入模型目录并保留登记方提供的契约。 */
    @Test
    fun `登记后进入模型目录`() {
        assertTrue(dynamicTools.register(registration("mcp_weather")))

        val schemas = AgentToolSchemaTestSupport.byName(catalog.schemas(capabilities))
        val schema = assertNotNull(schemas["mcp_weather"])
        assertEquals("外部工具说明", AgentToolSchemaTestSupport.descriptionOf(schema))
        assertEquals(setOf("query"), AgentToolSchemaTestSupport.requiredOf(schema))

        val descriptor = assertNotNull(
            catalog.descriptors(capabilities).associateBy { it.name }["mcp_weather"],
        )
        assertTrue(descriptor.external, "外部工具必须标记为外部来源")
        assertTrue(descriptor.sensitive, "外部工具按前缀标记为敏感")
        assertEquals(RootRequirement.NONE, descriptor.requirement.rootRequirement)
        assertEquals("外部工具说明", descriptor.description)
    }

    /** 未提供执行器的动态工具按未接入处理，不进入目录。 */
    @Test
    fun `未接入执行器的动态工具不发布`() {
        assertTrue(dynamicTools.register(registration("mcp_pending", attached = false)))

        assertFalse(AgentToolSchemaTestSupport.byName(catalog.schemas(capabilities)).containsKey("mcp_pending"))
        assertFalse(catalog.descriptors(capabilities).any { it.name == "mcp_pending" })
    }

    /** 注销后的动态工具从目录中消失。 */
    @Test
    fun `注销后退出模型目录`() {
        dynamicTools.register(registration("mcp_weather"))
        assertTrue(AgentToolSchemaTestSupport.byName(catalog.schemas(capabilities)).containsKey("mcp_weather"))

        assertNotNull(dynamicTools.unregister("mcp_weather"))

        assertFalse(AgentToolSchemaTestSupport.byName(catalog.schemas(capabilities)).containsKey("mcp_weather"))
        assertFalse(catalog.descriptors(capabilities).any { it.name == "mcp_weather" })
        assertEquals(50, catalog.schemas(capabilities).size)
    }

    /** 与内置工具同名时拒绝登记，目录保留内置声明。 */
    @Test
    fun `与内置工具同名时保留内置声明`() {
        val baseline = assertNotNull(catalog.descriptors(capabilities, ALL_OPTIONS).associateBy { it.name }["tap"])

        assertFalse(dynamicTools.register(registration("tap", RootRequirement.REQUIRED)))

        val descriptor = assertNotNull(
            catalog.descriptors(capabilities, ALL_OPTIONS).associateBy { it.name }["tap"],
        )
        assertEquals(baseline.description, descriptor.description)
        assertFalse(descriptor.external, "内置工具不能被外部登记替换")
        assertEquals(RootRequirement.NONE, descriptor.requirement.rootRequirement)
        assertEquals(82, catalog.schemas(capabilities, ALL_OPTIONS).size)
    }

    /** 动态工具同样受禁用开关与设备能力过滤。 */
    @Test
    fun `动态工具受禁用开关与能力过滤`() {
        dynamicTools.register(registration("mcp_privileged", RootRequirement.REQUIRED))

        val disabled = AgentToolCatalogOptions(disabledTools = setOf("mcp_privileged"))
        assertFalse(
            AgentToolSchemaTestSupport.byName(catalog.schemas(capabilities, disabled)).containsKey("mcp_privileged"),
        )

        val unprivileged = AgentToolCapabilities(rootAvailable = false)
        assertFalse(
            AgentToolSchemaTestSupport.byName(catalog.schemas(unprivileged)).containsKey("mcp_privileged"),
        )
        val descriptor = assertNotNull(
            catalog.descriptors(unprivileged).associateBy { it.name }["mcp_privileged"],
        )
        assertFalse(descriptor.enabled, "缺少 Root 时动态工具应停用")
    }

    /** 未在需求注册表登记的外部工具不发布。 */
    @Test
    fun `未登记需求声明的动态工具不发布`() {
        val unregisteredSource = AgentDynamicToolSource { listOf(registration("mcp_orphan")) }
        val orphanCatalog = DefaultAgentToolCatalog(
            registry = requirements,
            sections = emptyList(),
            dynamicTools = unregisteredSource,
        )

        assertTrue(orphanCatalog.schemas(capabilities).isEmpty())
        assertTrue(orphanCatalog.descriptors(capabilities).isEmpty())
    }

    /** 外部来源与内置分区同名时保留内置条目。 */
    @Test
    fun `外部来源与内置分区同名时保留内置条目`() {
        val conflictingSource = AgentDynamicToolSource { listOf(registration("tap")) }
        val conflictCatalog = DefaultAgentToolCatalog(
            registry = requirements,
            sections = DefaultAgentToolCatalog.defaultSections(),
            dynamicTools = conflictingSource,
        )

        val descriptor = assertNotNull(
            conflictCatalog.descriptors(capabilities).associateBy { it.name }["tap"],
        )
        assertFalse(descriptor.external, "内置分区声明优先于外部来源")
        assertEquals(50, conflictCatalog.schemas(capabilities).size)
    }

    /** 构造外部工具登记项。 */
    private fun registration(
        name: String,
        rootRequirement: RootRequirement = RootRequirement.NONE,
        attached: Boolean = true,
    ): AgentDynamicToolRegistration = AgentDynamicToolRegistration(
        name = name,
        description = "外部工具说明",
        parameters = AgentToolSchema.parameters(
            properties = mapOf("query" to AgentToolSchema.text("检索词")),
            required = listOf("query"),
        ),
        requirement = LocalToolRequirement(rootRequirement),
        executor = if (attached) executor else null,
    )

    /** 测试常量。 */
    private companion object {

        /** 全部分组开启的目录开关。 */
        val ALL_OPTIONS = AgentToolCatalogOptions(
            terminalTools = true,
            browserTools = true,
            deviceDirectTools = true,
            deviceSensitiveReadTools = true,
            deviceSensitiveActionTools = true,
            skillGitHubDiscovery = true,
            skillGitHubInstall = true,
            memoryTools = true,
            memoryWritable = true,
            localWebSearch = true,
        )
    }
}
