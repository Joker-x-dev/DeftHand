package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 文件工具目录测试。
 *
 * 核对工具名、类别、权限等级、必填参数集合与默认值；文件参数是模型调用的契约，
 * 字段名、默认值或分组行为变化会让既有提示词失效。
 *
 * @author Joker.X
 */
class AgentFileToolCatalogTest {

    /** 待测分区。 */
    private val catalog = AgentFileToolCatalog()

    /** 待测注册表。 */
    private val registry = DefaultAgentToolRequirementRegistry()

    /** 开启终端分组的条目。 */
    private val descriptors = catalog.descriptors(
        AgentToolCatalogOptions(terminalTools = true),
        AgentToolCapabilities(rootAvailable = true),
    )

    /** 文件分区类别。 */
    @Test
    fun `分区类别为文件`() {
        assertEquals(AgentToolCategory.FILE, catalog.category)
    }

    /** 工具名集合与设计清单一致。 */
    @Test
    fun `工具名集合固定`() {
        assertEquals(EXPECTED_REQUIRED.keys, descriptors.mapTo(linkedSetOf()) { it.name })
    }

    /** 每个工具的必填参数集合固定。 */
    @Test
    fun `必填参数集合固定`() {
        val schemas = descriptors.associate { it.name to assertNotNull(it.schema) }
        EXPECTED_REQUIRED.forEach { (name, required) ->
            assertEquals(required, AgentToolSchemaTestSupport.requiredOf(assertNotNull(schemas[name])), name)
        }
    }

    /** 每个工具的参数集合固定。 */
    @Test
    fun `参数集合固定`() {
        val schemas = descriptors.associate { it.name to assertNotNull(it.schema) }
        EXPECTED_PROPERTIES.forEach { (name, properties) ->
            assertEquals(
                properties,
                AgentToolSchemaTestSupport.propertiesOf(assertNotNull(schemas[name])).keys,
                name,
            )
        }
    }

    /** 文件工具全部不依赖 Root。 */
    @Test
    fun `权限等级均为无需特权`() {
        descriptors.forEach { descriptor ->
            assertEquals(RootRequirement.NONE, assertNotNull(registry.find(descriptor.name)).rootRequirement, descriptor.name)
        }
    }

    /** 文件工具声明环境、身份与工作目录参数。 */
    @Test
    fun `环境参数集合固定`() {
        descriptors.forEach { descriptor ->
            val schema = assertNotNull(descriptor.schema)
            assertEquals(
                listOf("android", "linux"),
                AgentToolSchemaTestSupport.enumOf(schema, "environment"),
                descriptor.name,
            )
            assertEquals(
                listOf("user", "root"),
                AgentToolSchemaTestSupport.enumOf(schema, "identity"),
                descriptor.name,
            )
            assertTrue(
                AgentToolSchemaTestSupport.propertiesOf(schema).containsKey("cwd"),
                descriptor.name + " 缺少 cwd",
            )
        }
    }

    /** 默认值与 Eta 一致。 */
    @Test
    fun `默认值固定`() {
        val schemas = descriptors.associate { it.name to assertNotNull(it.schema) }
        assertEquals(
            "false",
            AgentToolSchemaTestSupport.defaultValueOf(assertNotNull(schemas["write_file"]), "append"),
        )
        assertEquals(
            "false",
            AgentToolSchemaTestSupport.defaultValueOf(assertNotNull(schemas["edit_file"]), "replace_all"),
        )
        assertEquals(
            "false",
            AgentToolSchemaTestSupport.defaultValueOf(assertNotNull(schemas["list_directory"]), "show_hidden"),
        )
        assertEquals(
            "false",
            AgentToolSchemaTestSupport.defaultValueOf(assertNotNull(schemas["glob_files"]), "include_hidden"),
        )
        assertEquals(
            "true",
            AgentToolSchemaTestSupport.defaultValueOf(assertNotNull(schemas["grep_files"]), "case_sensitive"),
        )
        assertEquals(
            "false",
            AgentToolSchemaTestSupport.defaultValueOf(assertNotNull(schemas["grep_files"]), "include_hidden"),
        )
    }

    /** 关闭终端分组时不返回条目。 */
    @Test
    fun `终端分组关闭时不返回条目`() {
        assertTrue(
            catalog.descriptors(
                AgentToolCatalogOptions(terminalTools = false),
                AgentToolCapabilities(rootAvailable = true),
            ).isEmpty(),
        )
    }

    /** 期望的必填参数集合。 */
    private companion object {

        /** 工具名到必填参数集合。 */
        val EXPECTED_REQUIRED = mapOf(
            "read_file" to setOf("path"),
            "write_file" to setOf("path", "content"),
            "edit_file" to setOf("path", "old_text", "new_text"),
            "stat_file" to setOf("path"),
            "list_directory" to emptySet(),
            "glob_files" to setOf("pattern"),
            "grep_files" to setOf("query"),
        )

        /** 工具名到参数名集合。 */
        val EXPECTED_PROPERTIES = mapOf(
            "read_file" to setOf(
                "environment",
                "identity",
                "cwd",
                "path",
                "offset_bytes",
                "max_bytes",
                "start_line",
                "max_lines",
                "expected_revision",
            ),
            "write_file" to setOf(
                "environment",
                "identity",
                "cwd",
                "path",
                "content",
                "append",
                "expected_revision",
            ),
            "edit_file" to setOf(
                "environment",
                "identity",
                "cwd",
                "path",
                "old_text",
                "new_text",
                "replace_all",
                "expected_revision",
            ),
            "stat_file" to setOf("environment", "identity", "cwd", "path"),
            "list_directory" to setOf(
                "environment",
                "identity",
                "cwd",
                "path",
                "show_hidden",
                "limit",
                "offset",
                "expected_revision",
            ),
            "glob_files" to setOf(
                "environment",
                "identity",
                "cwd",
                "path",
                "pattern",
                "limit",
                "cursor",
                "include_hidden",
            ),
            "grep_files" to setOf(
                "environment",
                "identity",
                "cwd",
                "path",
                "query",
                "glob",
                "limit",
                "cursor",
                "case_sensitive",
                "include_hidden",
            ),
        )
    }
}
