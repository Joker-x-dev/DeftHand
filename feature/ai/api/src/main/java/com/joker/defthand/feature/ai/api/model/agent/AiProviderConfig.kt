package com.joker.defthand.feature.ai.api.model.agent

import kotlinx.serialization.Serializable
import com.joker.defthand.feature.ai.api.datastore.AiProviderConfigStoreDataSource
import com.joker.defthand.feature.ai.api.repository.AiProviderConfigRepository

/**
 * 模型供应商配置与端侧模型偏好。
 *
 * 持久化模型与运行期冻结契约 [ModelConfig] 分离：持久化模型需要稳定默认值、端侧模型数据位
 * 与跨版本字段演进，运行期契约保持 Provider 请求与 Agent 循环的输入形状；两者的转换集中在
 * `AiProviderConfigMappers`，调用方不自行拼装字段。
 *
 * 字段默认值对应「尚未配置」的初始状态；首次使用的可用默认配置由
 * `AiProviderConfigRepository` 结合内置服务商目录给出。
 *
 * 一条配置代表用户在供应商页维护的一个接口实例：[configId] 在已保存列表中唯一，允许同一服务商
 * 存在多份使用不同密钥或模型的配置；多条配置与当前选中项由 `AiProviderConfigEntries` 组织。
 *
 * API Key 以明文保存在本地键值存储，安全边界见 `AiProviderConfigStoreDataSource`。
 *
 * @param configId 配置实例的唯一标识，空字符串表示尚未分配
 * @param providerId 服务商标识，内置服务商使用目录中的稳定 ID
 * @param providerName 服务商显示名称
 * @param providerType 服务商协议类型，取值见 [ProviderTypes]
 * @param providerSourceType 服务商来源类型，取值见 [ProviderSourceTypes]，空字符串表示待解析
 * @param baseUrl 服务商接口基础地址
 * @param authMode 认证方式，取值见 [ProviderAuthModes]
 * @param apiKey API Key，账号订阅认证模式下为空
 * @param model 模型标识
 * @param modelDisplayName 模型显示名称
 * @param contextWindow 模型上下文窗口，未知时为 null
 * @param supportsVision 是否支持图片输入，默认开启；关闭后只发送文本
 * @param maxOutputTokens 单次回复的最大输出 Token，null 表示使用服务商默认值
 * @param enabled 是否启用该配置；停用后不参与对话页模型菜单与运行期配置选择
 * @param openAiEndpointMode OpenAI 兼容协议的端点形态，取值见 [OpenAiEndpointMode]
 * @param anthropicVersion Anthropic 协议版本
 * @param thinkingEnabled 是否启用思考输出
 * @param reasoningEffort 思考强度；为空时按 [thinkingEnabled] 回落
 * @param reasoningCapabilities 模型思考能力约束；为空表示服务商未声明
 * @param systemPrompt 服务商级系统提示，空字符串表示使用 Agent 层默认提示
 * @param customHeaders 合并进请求头的自定义 Header
 * @param customBody 合并进请求体的自定义字段
 * @param extraBodyJson 合并进请求体的额外 JSON 文本
 * @param hostedWebSearchEnabled 是否启用服务商托管的联网搜索
 * @param supportsSearchSuggestions 是否支持服务端返回搜索建议
 * @param toolGroups 工具分组开关
 * @param autoCompactionEnabled 是否启用上下文自动压缩
 * @param localModel 端侧模型偏好
 * @author Joker.X
 */
@Serializable
data class AiProviderConfig(
    val configId: String = "",
    val providerId: String = "",
    val providerName: String = "",
    val providerType: String = ProviderTypes.OPENAI_COMPATIBLE,
    val providerSourceType: String = "",
    val baseUrl: String = "",
    val authMode: String = ProviderAuthModes.API_KEY,
    val apiKey: String = "",
    val model: String = "",
    val modelDisplayName: String = "",
    val contextWindow: Int? = null,
    val supportsVision: Boolean = true,
    val maxOutputTokens: Int? = null,
    val openAiEndpointMode: String = OpenAiEndpointMode.CHAT_COMPLETIONS,
    val anthropicVersion: String = ModelConfig.DEFAULT_ANTHROPIC_VERSION,
    val thinkingEnabled: Boolean = false,
    val reasoningEffort: ReasoningEffort? = null,
    val reasoningCapabilities: ModelReasoningCapabilities? = null,
    val systemPrompt: String = "",
    val customHeaders: List<ProviderCustomHeader> = emptyList(),
    val customBody: List<ProviderCustomBody> = emptyList(),
    val extraBodyJson: String = "",
    val hostedWebSearchEnabled: Boolean = false,
    val supportsSearchSuggestions: Boolean = false,
    val toolGroups: AgentToolGroupSwitches = AgentToolGroupSwitches(),
    val autoCompactionEnabled: Boolean = true,
    val enabled: Boolean = true,
    val localModel: LocalModelPreference = LocalModelPreference(),
) {

    /**
     * 实际生效的思考强度。
     *
     * 未显式配置 [reasoningEffort] 时按 [thinkingEnabled] 回落，与运行期 [ModelConfig] 的推导一致。
     */
    val effectiveReasoningEffort: ReasoningEffort
        get() = reasoningEffort ?: ReasoningEffort.fromLegacy(thinkingEnabled)

    /**
     * 配置是否具备发起云端请求的必要字段。
     *
     * 账号订阅认证以登录凭据代替 API Key，不参与本判定；模型标识与接口地址始终必需。
     */
    val ready: Boolean
        get() = baseUrl.isNotBlank() &&
            model.isNotBlank() &&
            (ProviderAuthModes.isOAuth(authMode) || apiKey.isNotBlank())

    /**
     * 收敛取值到当前版本支持的集合。
     *
     * 持久化内容可能来自旧版本或被外部改写：协议类型、认证方式与端点形态只接受本版本已注册的
     * 取值，未知取值回落默认值；上下文窗口非正数视为未知；配置标识去除首尾空白。读取与保存都经过
     * 本方法，避免非法取值进入 Provider 请求。
     *
     * @return 收敛后的配置
     * @author Joker.X
     */
    fun normalized(): AiProviderConfig = copy(
        configId = configId.trim(),
        providerType = providerType.takeIf { it in PROVIDER_TYPES } ?: ProviderTypes.OPENAI_COMPATIBLE,
        authMode = authMode.takeIf { it in AUTH_MODES } ?: ProviderAuthModes.API_KEY,
        openAiEndpointMode = openAiEndpointMode.takeIf { it in ENDPOINT_MODES }
            ?: OpenAiEndpointMode.CHAT_COMPLETIONS,
        contextWindow = contextWindow?.takeIf { it > 0 },
        maxOutputTokens = maxOutputTokens?.takeIf { it > 0 },
    )

    companion object {

        /** 已注册的服务商协议类型。 */
        private val PROVIDER_TYPES = setOf(
            ProviderTypes.OPENAI_COMPATIBLE,
            ProviderTypes.ANTHROPIC,
            ProviderTypes.GEMINI,
            ProviderTypes.CUSTOM,
            ProviderTypes.LOCAL,
        )

        /** 已注册的服务商认证方式。 */
        private val AUTH_MODES = setOf(
            ProviderAuthModes.API_KEY,
            ProviderAuthModes.OPENAI_CHATGPT,
            ProviderAuthModes.XAI_GROK,
        )

        /** 已注册的 OpenAI 兼容端点形态。 */
        private val ENDPOINT_MODES = setOf(
            OpenAiEndpointMode.CHAT_COMPLETIONS,
            OpenAiEndpointMode.RESPONSES,
        )
    }
}

/**
 * 工具分组开关。
 *
 * 与运行期 `AgentToolCatalogOptions` 的分组字段同义，只保留影响 Provider 请求与工具目录的六组；
 * 单工具禁用集合等运行期状态不进入持久化配置。
 *
 * @param terminalTools 是否发布文件与终端类工具
 * @param browserTools 是否发布网页与浏览器类工具
 * @param deviceDirectTools 是否发布设备直接控制类工具
 * @param deviceSensitiveReadTools 是否发布设备敏感读取类工具
 * @param deviceSensitiveActionTools 是否发布设备敏感操作类工具
 * @param subagentTools 是否发布子代理工具
 * @author Joker.X
 */
@Serializable
data class AgentToolGroupSwitches(
    val terminalTools: Boolean = false,
    val browserTools: Boolean = true,
    val deviceDirectTools: Boolean = true,
    val deviceSensitiveReadTools: Boolean = false,
    val deviceSensitiveActionTools: Boolean = false,
    val subagentTools: Boolean = true,
)

/**
 * 端侧模型偏好。
 *
 * 只保存用户选择与最近一次已知状态；端侧模型清单、下载进度与推理参数分别由端侧模型仓库与
 * 端侧模型个性化设置仓库维护，配置层不重复存储。是否启用端侧推理由 AI 运行参数维护，
 * 不属于供应商配置。
 *
 * @param selectedModelId 选中的端侧模型标识，空字符串表示未选择
 * @param performanceTier 性能档位
 * @param downloadState 选中模型最近一次已知的下载状态
 * @author Joker.X
 */
@Serializable
data class LocalModelPreference(
    val selectedModelId: String = "",
    val performanceTier: LocalModelPerformanceTier = LocalModelPerformanceTier.BALANCED,
    val downloadState: LocalModelDownloadState = LocalModelDownloadState.NOT_DOWNLOADED,
)

/**
 * 端侧模型性能档位。
 *
 * 档位到推理参数（后端、上下文长度、采样参数）的对应关系由设备能力与模型元数据决定，配置层
 * 只保存用户选择。枚举名是持久化取值，重命名会破坏已保存配置。
 *
 * @author Joker.X
 */
@Serializable
enum class LocalModelPerformanceTier {

    /** 省电优先：限制上下文长度与后端负载。 */
    BATTERY_SAVER,

    /** 均衡：默认档位。 */
    BALANCED,

    /** 性能优先：允许更长上下文与 GPU 后端。 */
    PERFORMANCE,
}

/**
 * 端侧模型下载状态。
 *
 * 只记录选中模型最近一次已知状态，用于供应商页展示入口文案；实时下载进度由端侧模型仓库读取。
 * 枚举名是持久化取值，重命名会破坏已保存配置。
 *
 * @author Joker.X
 */
@Serializable
enum class LocalModelDownloadState {

    /** 尚未下载。 */
    NOT_DOWNLOADED,

    /** 正在下载。 */
    DOWNLOADING,

    /** 已下载并可用。 */
    INSTALLED,

    /** 最近一次下载失败。 */
    FAILED,
}
