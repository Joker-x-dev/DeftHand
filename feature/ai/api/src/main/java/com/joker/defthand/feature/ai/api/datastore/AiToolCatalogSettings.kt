package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import com.joker.defthand.feature.ai.api.repository.AiToolCatalogSettingsRepository

/**
 * 工具目录持久化设置。
 *
 * 保存工具列表页可编辑的全部开关：分组开关、单工具禁用集合与写入记忆开关。
 * 字段默认值与 [AgentToolCatalogOptions] 的默认值逐项一致，未保存时构造出的目录与运行期默认目录相同；
 * 分组开关决定分区是否参与发布，单工具禁用集合在分区内部再排除单个工具。
 *
 * 分组开关与 [AgentToolCatalogOptions] 同义，禁止另起一套同义字段；新增分组时同步补充本类、
 * [toCatalogOptions] 与 [com.joker.defthand.feature.ai.api.repository.AiToolCatalogSettingsRepository]。
 *
 * @param terminalTools 是否发布文件与终端类工具
 * @param browserTools 是否发布网页与浏览器类工具
 * @param deviceDirectTools 是否发布设备直接控制类工具
 * @param deviceSensitiveReadTools 是否发布设备敏感读取类工具
 * @param deviceSensitiveActionTools 是否发布设备敏感操作类工具
 * @param skillGitHubDiscovery 是否发布技能 GitHub 发现工具
 * @param skillGitHubInstall 是否发布技能 GitHub 安装工具
 * @param memoryTools 是否发布记忆工具
 * @param memoryWritable 是否允许写入记忆
 * @param localWebSearch 是否发布本地网页搜索工具
 * @param subagentTools 是否发布子代理工具
 * @param compactMode 是否启用精简工具模式：只下发元工具和工具目录，其余工具按需加载
 * @param disabledTools 单工具禁用集合，工具名与工具目录声明一致
 * @author Joker.X
 */
@Serializable
data class AiToolCatalogSettings(
    val terminalTools: Boolean = false,
    val browserTools: Boolean = true,
    val deviceDirectTools: Boolean = true,
    val deviceSensitiveReadTools: Boolean = false,
    val deviceSensitiveActionTools: Boolean = false,
    val skillGitHubDiscovery: Boolean = false,
    val skillGitHubInstall: Boolean = false,
    val memoryTools: Boolean = false,
    val memoryWritable: Boolean = true,
    val localWebSearch: Boolean = true,
    val subagentTools: Boolean = true,
    val compactMode: Boolean = false,
    val disabledTools: List<String> = emptyList(),
    /** 是否允许主对话调用定时任务管理工具。 */
    val scheduledTasks: Boolean = true,
) {

    /**
     * 收敛单工具禁用集合。
     *
     * 空白工具名没有语义，重复项只保留一条；排序保证同一集合写出稳定的 JSON 文本。
     *
     * @return 收敛后的设置
     * @author Joker.X
     */
    fun normalized(): AiToolCatalogSettings = copy(
        disabledTools = disabledTools
            .map { name -> name.trim() }
            .filter { name -> name.isNotEmpty() }
            .distinct()
            .sorted(),
    )
}

/**
 * 把持久化设置转换为运行期工具目录开关。
 *
 * Agent 循环只读取 [AgentToolCatalogOptions]，持久化格式与冻结契约的转换集中在此，
 * 调用方不自行拼装字段。
 *
 * @return 运行期工具目录开关
 * @author Joker.X
 */
fun AiToolCatalogSettings.toCatalogOptions(): AgentToolCatalogOptions = AgentToolCatalogOptions(
    terminalTools = terminalTools,
    browserTools = browserTools,
    deviceDirectTools = deviceDirectTools,
    deviceSensitiveReadTools = deviceSensitiveReadTools,
    deviceSensitiveActionTools = deviceSensitiveActionTools,
    skillGitHubDiscovery = skillGitHubDiscovery,
    skillGitHubInstall = skillGitHubInstall,
    memoryTools = memoryTools,
    memoryWritable = memoryWritable,
    localWebSearch = localWebSearch,
    subagentTools = subagentTools,
    compactMode = compactMode,
    disabledTools = disabledTools.toSet(),
    scheduledTaskManage = scheduledTasks,
)

/**
 * 把运行期工具目录开关转换为持久化设置。
 *
 * 用于默认值与迁移场景，保证持久化格式与冻结契约可以双向转换。
 *
 * @return 持久化设置
 * @author Joker.X
 */
fun AgentToolCatalogOptions.toCatalogSettings(): AiToolCatalogSettings = AiToolCatalogSettings(
    terminalTools = terminalTools,
    browserTools = browserTools,
    deviceDirectTools = deviceDirectTools,
    deviceSensitiveReadTools = deviceSensitiveReadTools,
    deviceSensitiveActionTools = deviceSensitiveActionTools,
    skillGitHubDiscovery = skillGitHubDiscovery,
    skillGitHubInstall = skillGitHubInstall,
    memoryTools = memoryTools,
    memoryWritable = memoryWritable,
    localWebSearch = localWebSearch,
    subagentTools = subagentTools,
    compactMode = compactMode,
    disabledTools = disabledTools.sorted(),
    scheduledTasks = scheduledTaskManage,
)

/**
 * 工具目录设置的 JSON 编解码。
 *
 * 设置以单个 JSON 文本持久化。解码容忍未知字段（跨版本新增分组不破坏旧读取）、缺失字段
 * （回落字段默认值）与非法取值（回落默认值）；无法解析的内容返回 null，由仓库回落默认设置。
 *
 * @author Joker.X
 */
internal object AiToolCatalogSettingsCodec {

    /** 设置编解码器。 */
    private val json = Json {
        // 新增字段不破坏旧版本读取。
        ignoreUnknownKeys = true
        // 非法枚举取值回落到字段默认值。
        coerceInputValues = true
        encodeDefaults = true
    }

    /**
     * 编码为 JSON 文本。
     *
     * @param settings 工具目录设置
     * @return JSON 文本
     * @author Joker.X
     */
    fun encode(settings: AiToolCatalogSettings): String =
        json.encodeToString(AiToolCatalogSettings.serializer(), settings.normalized())

    /**
     * 解码 JSON 文本。
     *
     * @param raw 已保存的 JSON 文本，null 或空白表示未保存
     * @return 工具目录设置，内容缺失或无法解析时为 null
     * @author Joker.X
     */
    fun decodeOrNull(raw: String?): AiToolCatalogSettings? {
        val text = raw?.takeIf { it.isNotBlank() } ?: return null
        return runCatching {
            json.decodeFromString(AiToolCatalogSettings.serializer(), text)
        }.getOrNull()?.normalized()
    }
}
