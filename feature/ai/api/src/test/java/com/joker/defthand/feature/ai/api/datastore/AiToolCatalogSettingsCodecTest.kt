package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 工具目录设置编解码测试。
 *
 * 覆盖字段默认值、JSON 往返、跨版本字段容错、禁用集合收敛与运行期开关互转；
 * 存储格式损坏时必须回落默认设置，避免非法内容进入运行期工具目录。
 *
 * @author Joker.X
 */
class AiToolCatalogSettingsCodecTest {

    /** 未保存时使用与运行期目录一致的默认值。 */
    @Test
    fun `默认设置与运行期默认值一致`() {
        val options = AiToolCatalogSettings().toCatalogOptions()
        // 主对话默认可管理定时任务，其余工具分组沿用运行期默认值
        assertEquals(AgentToolCatalogOptions(scheduledTaskManage = true), options)
        assertNull(AiToolCatalogSettingsCodec.decodeOrNull(null))
        assertNull(AiToolCatalogSettingsCodec.decodeOrNull("  "))
    }

    /** 编码后可完整解码全部字段。 */
    @Test
    fun `设置编码往返保持取值`() {
        val settings = AiToolCatalogSettings(
            terminalTools = true,
            browserTools = false,
            deviceDirectTools = false,
            deviceSensitiveReadTools = true,
            deviceSensitiveActionTools = true,
            skillGitHubDiscovery = true,
            skillGitHubInstall = true,
            memoryTools = true,
            memoryWritable = false,
            localWebSearch = false,
            disabledTools = listOf("tap", "read_file"),
        )
        val decoded = AiToolCatalogSettingsCodec.decodeOrNull(
            AiToolCatalogSettingsCodec.encode(settings),
        )
        assertEquals(settings.normalized(), decoded)
    }

    /** 缺失字段与未知字段不破坏旧版本读取。 */
    @Test
    fun `解码容忍缺失与未知字段`() {
        val decoded = assertNotNull(
            AiToolCatalogSettingsCodec.decodeOrNull("{\"terminalTools\":true,\"futureSwitch\":true}"),
        )
        assertTrue(decoded.terminalTools)
        // 缺失字段回落字段默认值，浏览器分组默认开启。
        assertTrue(decoded.browserTools)
        assertEquals(emptyList(), decoded.disabledTools)
    }

    /** 非法 JSON 返回 null，由仓库回落默认设置。 */
    @Test
    fun `非法内容返回空值`() {
        assertNull(AiToolCatalogSettingsCodec.decodeOrNull("{not-json"))
    }

    /** 禁用集合收敛空白、重复项并保持稳定顺序。 */
    @Test
    fun `禁用集合收敛`() {
        val normalized = AiToolCatalogSettings(
            disabledTools = listOf(" tap ", "", "read_file", "tap", "  "),
        ).normalized()
        assertEquals(listOf("read_file", "tap"), normalized.disabledTools)
    }

    /** 持久化设置与运行期开关可以双向转换。 */
    @Test
    fun `运行期开关往返转换`() {
        val settings = AiToolCatalogSettings(
            terminalTools = true,
            memoryTools = true,
            memoryWritable = false,
            disabledTools = listOf("tap"),
        )
        val options = settings.toCatalogOptions()
        assertTrue(options.terminalTools)
        assertTrue(options.memoryTools)
        assertFalse(options.memoryWritable)
        assertFalse(options.isToolEnabled("tap"))
        assertEquals(settings, options.toCatalogSettings())
    }
}
