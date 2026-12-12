package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.annotation.StringRes
import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.OpenAiEndpointMode
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import com.joker.defthand.feature.ai.api.navigation.AiRoutes
import com.joker.defthand.feature.ai.api.repository.AiProviderConfigRepository
import com.joker.defthand.feature.ai.api.repository.CloudModelRepository
import com.joker.defthand.feature.ai.impl.runtime.local.AiLocalModelState
import com.joker.defthand.feature.ai.impl.state.AiAgentDefaultsState
import com.joker.defthand.feature.ai.impl.state.AiSettingsState
import com.joker.defthand.feature.ai.impl.state.ProviderEditorUiState
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.model.ProviderConfigDraft
import com.joker.defthand.feature.ai.impl.model.providerProfiles
import com.joker.defthand.feature.ai.impl.model.ProviderConfigParseResult
import com.joker.defthand.feature.ai.impl.model.ProviderConfigIssue
import com.joker.defthand.feature.ai.impl.model.requiresEndpointMode
import com.joker.defthand.feature.ai.impl.model.ProviderFormNotice

/**
 * 供应商表单页 ViewModel。
 *
 * 表单页承载单条供应商配置的新增与编辑：新增时由导航参数中的服务商标识预填目录默认值，编辑时按
 * 配置标识回填已保存内容。页面阶段由 [uiState] 承载；草稿、保存与测试状态都是独立业务状态。
 *
 * 保存成功后写入 [AiProviderConfigRepository] 并返回列表页，列表通过仓库状态流自动刷新；测试连接
 * 复用云端模型探测仓库，只支持 OpenAI 兼容格式。
 *
 * @param navKey 导航参数，携带待编辑配置标识或新增时的服务商标识
 * @param providerConfigRepository 供应商配置仓库
 * @param cloudModelRepository 云端模型接口探测仓库，用于测试连接
 * @param settingsState AI 设置状态，保存成功后切回云端模型来源
 * @param agentDefaultsState 新建配置默认值状态
 * @author Joker.X
 */
@HiltViewModel(assistedFactory = ProviderEditorViewModel.Factory::class)
internal class ProviderEditorViewModel @AssistedInject constructor(
    @Assisted private val navKey: AiRoutes.ProviderEditor,
    private val providerConfigRepository: AiProviderConfigRepository,
    private val cloudModelRepository: CloudModelRepository,
    private val settingsState: AiSettingsState,
    private val agentDefaultsState: AiAgentDefaultsState,
) : BaseViewModel() {

    /** 页面阶段可变状态源。 */
    private val _uiState = MutableStateFlow<ProviderEditorUiState>(ProviderEditorUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<ProviderEditorUiState> = _uiState.asStateFlow()

    /** 是否为新增模式：配置标识为空表示新增。 */
    val isNew: Boolean = navKey.configId.isEmpty()

    /** 表单草稿可变状态源。 */
    private val _draft = MutableStateFlow(ProviderConfigDraft())

    /** 对外暴露的表单草稿。 */
    val draft: StateFlow<ProviderConfigDraft> = _draft.asStateFlow()

    /** 保存进行中可变状态源。 */
    private val _isSaving = MutableStateFlow(false)

    /** 对外暴露的保存进行中标记。 */
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    /** 连接测试进行中可变状态源。 */
    private val _isTesting = MutableStateFlow(false)

    /** 对外暴露的连接测试进行中标记。 */
    val isTesting: StateFlow<Boolean> = _isTesting.asStateFlow()

    /** 表单内提示可变状态源，承载校验失败与连接测试结果。 */
    private val _notice = MutableStateFlow<ProviderFormNotice?>(null)

    /** 对外暴露的表单内提示。 */
    val notice: StateFlow<ProviderFormNotice?> = _notice.asStateFlow()

    /** 已拉取的模型标识列表可变状态源。 */
    private val _models = MutableStateFlow<List<String>>(emptyList())

    /** 对外暴露的已拉取模型标识列表，供模型名选择使用。 */
    val models: StateFlow<List<String>> = _models.asStateFlow()

    /** 模型列表拉取中可变状态源。 */
    private val _isFetchingModels = MutableStateFlow(false)

    /** 对外暴露的模型列表拉取中标记。 */
    val isFetchingModels: StateFlow<Boolean> = _isFetchingModels.asStateFlow()

    /** 新建配置使用的自动压缩默认值，随草稿准备一起读取。 */
    private var autoCompactionDefault: Boolean = DEFAULT_AUTO_COMPACTION_ENABLED

    init {
        prepareDraft()
    }

    /** 重新准备表单草稿，用于读取失败后的重试。 */
    fun onRetry() {
        prepareDraft()
    }

    /**
     * 更新配置名称。
     *
     * @param value 名称
     * @author Joker.X
     */
    fun onNameChange(value: String) = updateDraft { it.copy(providerName = value) }

    /**
     * 更新接口格式。
     *
     * 接口格式决定请求编解码实现与协议相关的可选字段；切到非 OpenAI 格式时把端点形态收敛为
     * Chat Completions，避免隐藏取值继续影响请求路径。
     *
     * @param providerType 协议类型
     * @author Joker.X
     */
    fun onFormatChange(providerType: String) = updateDraft { draft ->
        draft.copy(
            providerType = providerType,
            openAiEndpointMode = if (providerType.requiresEndpointMode()) {
                draft.openAiEndpointMode
            } else {
                OpenAiEndpointMode.CHAT_COMPLETIONS
            },
            hostedWebSearchEnabled = if (providerType == ProviderTypes.GEMINI) {
                draft.hostedWebSearchEnabled
            } else {
                false
            },
        )
    }

    /**
     * 更新接口地址。
     *
     * @param value 接口地址
     * @author Joker.X
     */
    fun onBaseUrlChange(value: String) = updateDraft { it.copy(baseUrl = value) }

    /**
     * 更新 API Key。
     *
     * @param value API Key
     * @author Joker.X
     */
    fun onApiKeyChange(value: String) = updateDraft { it.copy(apiKey = value) }

    /**
     * 更新端点形态。
     *
     * @param mode 端点形态
     * @author Joker.X
     */
    fun onEndpointModeChange(mode: String) = updateDraft { draft ->
        draft.copy(
            openAiEndpointMode = mode,
            // 联网搜索只在 Responses 端点可用，切回 Chat Completions 时同步关闭。
            hostedWebSearchEnabled = draft.hostedWebSearchEnabled &&
                (draft.providerType == ProviderTypes.GEMINI || mode == OpenAiEndpointMode.RESPONSES),
        )
    }

    /**
     * 更新 Anthropic 协议版本。
     *
     * @param value 协议版本
     * @author Joker.X
     */
    fun onAnthropicVersionChange(value: String) = updateDraft { it.copy(anthropicVersion = value) }

    /**
     * 更新服务端联网搜索开关。
     *
     * @param enabled 是否启用
     * @author Joker.X
     */
    fun onWebSearchChange(enabled: Boolean) = updateDraft { it.copy(hostedWebSearchEnabled = enabled) }

    /** 追加一个空的自定义请求头。 */
    fun onAddHeader() = updateDraft { draft ->
        draft.copy(customHeaders = draft.customHeaders + ProviderCustomHeader(name = "", value = ""))
    }

    /**
     * 删除指定位置的自定义请求头。
     *
     * @param index 请求头下标
     * @author Joker.X
     */
    fun onRemoveHeader(index: Int) = updateDraft { draft ->
        draft.copy(customHeaders = draft.customHeaders.filterIndexed { itemIndex, _ -> itemIndex != index })
    }

    /**
     * 更新自定义请求头名称。
     *
     * @param index 请求头下标
     * @param value 名称
     * @author Joker.X
     */
    fun onHeaderNameChange(index: Int, value: String) = updateHeader(index) { header ->
        header.copy(name = value)
    }

    /**
     * 更新自定义请求头取值。
     *
     * @param index 请求头下标
     * @param value 取值
     * @author Joker.X
     */
    fun onHeaderValueChange(index: Int, value: String) = updateHeader(index) { header ->
        header.copy(value = value)
    }

    /**
     * 更新模型名。
     *
     * @param value 模型标识
     * @author Joker.X
     */
    fun onModelChange(value: String) = updateDraft { it.copy(model = value) }

    /**
     * 选择已拉取的模型标识。
     *
     * @param model 模型标识
     * @author Joker.X
     */
    fun onSelectModel(model: String) = updateDraft { it.copy(model = model.trim()) }

    /**
     * 拉取当前接口地址下的模型标识列表。
     *
     * 只对支持连接测试的格式生效：OpenAI 兼容格式以 `/models` 端点获取列表；
     * 其他格式没有等价端点，明确提示而不静默返回空列表。
     *
     * @author Joker.X
     */
    fun onFetchModels() {
        if (_isFetchingModels.value) return
        val draft = _draft.value
        val baseUrl = draft.baseUrl.trim()
        if (baseUrl.isEmpty()) {
            _notice.value = ProviderFormNotice(string(AiImplRes.string.ai_provider_err_base_url), false)
            return
        }
        if (!draft.supportsConnectionTest) {
            _notice.value = ProviderFormNotice(string(AiImplRes.string.ai_provider_test_unsupported), false)
            return
        }
        viewModelScope.launch {
            _isFetchingModels.value = true
            runCatching { cloudModelRepository.fetchModelIds(baseUrl, draft.apiKey.trim()) }
                .onSuccess { ids ->
                    _models.value = ids
                    // 拉取成功由下拉列表本身反馈，不额外占用页面文案。
                    _notice.value = if (ids.isEmpty()) {
                        ProviderFormNotice(
                            string(
                                AiImplRes.string.ai_provider_model_fetch_failed,
                                string(AiImplRes.string.ai_provider_test_unknown),
                            ),
                            false,
                        )
                    } else {
                        null
                    }
                }
                .onFailure { error ->
                    _notice.value = ProviderFormNotice(
                        string(
                            AiImplRes.string.ai_provider_model_fetch_failed,
                            error.message ?: string(AiImplRes.string.ai_provider_test_unknown),
                        ),
                        false,
                    )
                }
            _isFetchingModels.value = false
        }
    }

    /**
     * 更新上下文窗口，只保留数字字符。
     *
     * @param value 上下文窗口输入
     * @author Joker.X
     */
    fun onContextWindowChange(value: String) =
        updateDraft { it.copy(contextWindow = value.filter { char -> char.isDigit() }) }

    /**
     * 更新思考开关。
     *
     * 开启时回落到模型默认强度，关闭时回落为 OFF；模型强制思考时不响应关闭操作。
     *
     * @param enabled 是否启用思考
     * @author Joker.X
     */
    /**
     * 更新模型是否支持图片输入。
     *
     * @param enabled 是否支持图片
     * @author Joker.X
     */
    fun onSupportsVisionChange(enabled: Boolean) = updateDraft { it.copy(supportsVision = enabled) }

    fun onThinkingChange(enabled: Boolean) {
        if (!enabled && _draft.value.thinkingLocked) return
        updateDraft { draft ->
            if (!enabled) {
                draft.copy(thinkingEnabled = false, reasoningEffort = ReasoningEffort.OFF)
            } else {
                val preferred = draft.reasoningCapabilities?.defaultEffort
                val effort = preferred?.takeIf { it.enablesReasoning } ?: ReasoningEffort.DEFAULT
                draft.copy(thinkingEnabled = true, reasoningEffort = effort)
            }
        }
    }

    /**
     * 更新思考强度。
     *
     * 选择 OFF 时同步关闭思考开关，其余强度开启思考；模型强制思考时不接受关闭。
     *
     * @param effort 思考强度
     * @author Joker.X
     */
    fun onReasoningEffortChange(effort: ReasoningEffort) {
        if (!effort.enablesReasoning && _draft.value.thinkingLocked) return
        updateDraft { draft ->
            draft.copy(thinkingEnabled = effort.enablesReasoning, reasoningEffort = effort)
        }
    }

    /**
     * 更新系统提示。
     *
     * @param value 系统提示文本
     * @author Joker.X
     */
    fun onSystemPromptChange(value: String) = updateDraft { it.copy(systemPrompt = value) }

    /**
     * 更新配置的启用状态。
     *
     * 停用后该配置不再出现在对话页的模型菜单中，运行期配置回落到其他启用项。
     *
     * @param enabled 是否启用
     * @author Joker.X
     */
    fun onEnabledChange(enabled: Boolean) = updateDraft { it.copy(enabled = enabled) }

    /**
     * 测试当前草稿的连接可用性。
     *
     * OpenAI 兼容格式以 `/models` 端点探测接口与密钥；Anthropic 与 Gemini 格式没有等价的探测端点，
     * 明确提示暂不支持，不静默返回。
     *
     * @author Joker.X
     */
    fun onTestConnection() {
        if (_isTesting.value) return
        val draft = _draft.value
        val baseUrl = draft.baseUrl.trim()
        if (baseUrl.isEmpty()) {
            _notice.value = ProviderFormNotice(string(AiImplRes.string.ai_provider_err_base_url), false)
            return
        }
        if (!draft.supportsConnectionTest) {
            _notice.value = ProviderFormNotice(string(AiImplRes.string.ai_provider_test_unsupported), false)
            return
        }
        viewModelScope.launch {
            _isTesting.value = true
            runCatching { cloudModelRepository.fetchModelIds(baseUrl, draft.apiKey.trim()) }
                .onSuccess { ids ->
                    // 探测成功即视为可用模型列表，直接填充下拉，省去再点一次拉取。
                    _models.value = ids
                    _notice.value = null
                    AppSnackbar.show(
                        message = AppSnackbar.resolveString(
                            AiImplRes.string.ai_provider_test_ok,
                            ids.size,
                        ),
                    )
                }
                .onFailure { error ->
                    _notice.value = null
                    AppSnackbar.show(
                        message = AppSnackbar.resolveString(
                            AiImplRes.string.ai_provider_test_failed,
                            error.message ?: string(AiImplRes.string.ai_provider_test_unknown),
                        ),
                    )
                }
            _isTesting.value = false
        }
    }

    /**
     * 校验并保存当前草稿。
     *
     * 新增时由仓库分配配置标识并自动选中，随后返回列表页；编辑时按配置标识原位替换。
     *
     * @author Joker.X
     */
    fun onSave() {
        if (_isSaving.value) return
        val draft = _draft.value
        // 编辑态沿用原配置作为未编辑字段的来源；新增态从全局默认值开始。
        val base = if (draft.configId.isEmpty()) {
            AiProviderConfig(autoCompactionEnabled = autoCompactionDefault)
        } else {
            providerConfigRepository.configs.value.firstOrNull { it.configId == draft.configId }
                ?: AiProviderConfig(configId = draft.configId)
        }
        when (val parsed = draft.toConfig(base)) {
            is ProviderConfigParseResult.Failure -> {
                _notice.value = ProviderFormNotice(
                    message = string(parsed.issue.messageRes()),
                    success = false,
                )
            }

            is ProviderConfigParseResult.Success -> saveConfig(parsed.config)
        }
    }

    /**
     * 等待默认值水合后准备表单草稿。
     *
     * 新建配置需要读取全局默认值，水合完成前不渲染表单，避免首次进入时使用字段默认值。
     *
     * @author Joker.X
     */
    private fun prepareDraft() {
        viewModelScope.launch {
            agentDefaultsState.awaitHydrated()
            loadDraft()
        }
    }

    /** 准备表单草稿并进入对应页面阶段。 */
    private fun loadDraft() {
        _uiState.value = ProviderEditorUiState.Loading
        val resolved = if (navKey.configId.isEmpty()) {
            // 新增模式按目录项预填，空标识对应自定义配置。
            val customName = string(AiImplRes.string.ai_provider_custom)
            val profiles = providerProfiles(customName)
            val profile = profiles.firstOrNull { it.id == navKey.providerId } ?: profiles.first()
            // 新建配置的思考与自动压缩开关以全局默认值作为初始值；编辑已有配置保留已保存取值。
            autoCompactionDefault = agentDefaultsState.autoCompactionEnabled.value
            // 内置服务商按目录预填，自定义配置使用占位名称，编辑已有配置展示已保存取值。
            ProviderConfigDraft.fromProfile(profile)
                .withThinkingDefault(agentDefaultsState.thinkingEnabled.value)
        } else {
            providerConfigRepository.configs.value
                .firstOrNull { it.configId == navKey.configId }
                ?.let(ProviderConfigDraft::fromConfig)
        }
        if (resolved == null) {
            _uiState.value = ProviderEditorUiState.Error
            return
        }
        _draft.value = resolved
        _uiState.value = ProviderEditorUiState.Success
    }

    /**
     * 删除当前正在编辑的配置。
     *
     * 删除前由全局确认弹窗二次确认；删除成功后返回列表页。删除的若是当前选中项，仓库会回落到
     * 剩余首项或清空选中项，运行期配置不会悬空。
     *
     * @author Joker.X
     */
    fun onDelete() {
        val draft = _draft.value
        if (draft.configId.isEmpty()) return
        val name = draft.providerName.ifBlank { draft.model }.ifBlank {
            string(AiImplRes.string.ai_provider_custom)
        }
        AppDialogState.confirm(
            title = string(AiImplRes.string.ai_provider_delete_title),
            summary = string(AiImplRes.string.ai_provider_delete_summary, name),
            confirmText = string(AiImplRes.string.ai_provider_delete),
            cancelText = string(AiRes.string.ai_action_cancel),
            onConfirm = {
                viewModelScope.launch {
                    providerConfigRepository.deleteConfig(draft.configId)
                        .onSuccess {
                            AppSnackbar.show(AiImplRes.string.ai_provider_deleted)
                            navigateBack()
                        }
                        .onFailure { AppSnackbar.show(AiImplRes.string.ai_provider_delete_failed) }
                }
            },
        )
    }

    /**
     * 写入配置并返回列表页。
     *
     * @param config 已通过校验的配置
     * @author Joker.X
     */
    private fun saveConfig(config: AiProviderConfig) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = if (config.configId.isEmpty()) {
                providerConfigRepository.addConfig(config).map { }
            } else {
                providerConfigRepository.updateConfig(config)
            }
            result
                .onSuccess {
                    // 新建或保存后当前配置即为选中项，同步切回云端模型来源，使输入栏标签与实际请求一致。
                    settingsState.updateUseLocalModel(false)
                    AiLocalModelState.reset()
                    AppSnackbar.show(AiImplRes.string.ai_provider_saved)
                    // 保存与返回绑定：写入成功后关闭表单页，列表由仓库状态流刷新。
                    navigateBack()
                }
                .onFailure {
                    _notice.value = ProviderFormNotice(
                        message = string(AiImplRes.string.ai_provider_save_failed),
                        success = false,
                    )
                }
            _isSaving.value = false
        }
    }

    /**
     * 更新指定位置的请求头。
     *
     * @param index 请求头下标
     * @param transform 请求头变换
     * @author Joker.X
     */
    private inline fun updateHeader(index: Int, transform: (ProviderCustomHeader) -> ProviderCustomHeader) {
        updateDraft { draft ->
            if (index !in draft.customHeaders.indices) return@updateDraft draft
            draft.copy(
                customHeaders = draft.customHeaders.mapIndexed { itemIndex, header ->
                    if (itemIndex == index) transform(header) else header
                },
            )
        }
    }

    /**
     * 以变换方式更新草稿，并清除上一次提示。
     *
     * @param transform 草稿变换
     * @author Joker.X
     */
    private inline fun updateDraft(transform: (ProviderConfigDraft) -> ProviderConfigDraft) {
        _draft.value = transform(_draft.value)
        _notice.value = null
    }

    /**
     * 解析字符串资源。
     *
     * @param resId 字符串资源 ID
     * @param formatArgs 格式化参数
     * @return 解析后的文本
     * @author Joker.X
     */
    private fun string(@StringRes resId: Int, vararg formatArgs: Any): String =
        AppRuntimeContext.application.getString(resId, *formatArgs)

    private companion object {

        /** 自动压缩默认值，与供应商配置字段默认值一致。 */
        const val DEFAULT_AUTO_COMPACTION_ENABLED = true
    }

    /**
     * 供应商表单页 ViewModel 工厂。
     *
     * @author Joker.X
     */
    @AssistedFactory
    interface Factory {

        /**
         * 创建表单页 ViewModel。
         *
         * @param navKey 导航参数
         * @return ViewModel 实例
         * @author Joker.X
         */
        fun create(navKey: AiRoutes.ProviderEditor): ProviderEditorViewModel
    }
}


/**
 * 校验失败原因对应的提示文案资源。
 *
 * @return 字符串资源 ID
 * @author Joker.X
 */
@StringRes
private fun ProviderConfigIssue.messageRes(): Int = when (this) {
    ProviderConfigIssue.NAME_MISSING -> AiImplRes.string.ai_provider_err_name
    ProviderConfigIssue.BASE_URL_MISSING -> AiImplRes.string.ai_provider_err_base_url
    ProviderConfigIssue.BASE_URL_INVALID -> AiImplRes.string.ai_provider_err_base_url_invalid
    ProviderConfigIssue.MODEL_MISSING -> AiImplRes.string.ai_provider_err_model
    ProviderConfigIssue.API_KEY_MISSING -> AiImplRes.string.ai_provider_err_api_key
    ProviderConfigIssue.CONTEXT_WINDOW_INVALID -> AiImplRes.string.ai_provider_err_context_window
    ProviderConfigIssue.CUSTOM_HEADERS_INVALID -> AiImplRes.string.ai_provider_err_headers
}
