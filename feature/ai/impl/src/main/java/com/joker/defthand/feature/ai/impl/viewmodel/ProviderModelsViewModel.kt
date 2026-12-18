package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.annotation.StringRes
import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.ProviderModel
import com.joker.defthand.feature.ai.api.navigation.AiRoutes
import com.joker.defthand.feature.ai.api.repository.AiProviderConfigRepository
import com.joker.defthand.feature.ai.api.repository.ProviderModelCatalog
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.RemoteModelCatalogRepository
import com.joker.defthand.feature.ai.impl.state.ProviderModelsUiState
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * 供应商模型管理页 ViewModel。
 *
 * 模型目录读写统一经过 [AiProviderConfigRepository]；远端拉取由目录仓库完成，候选模型先展示多选
 * 导入面板，用户确认后才写入当前连接。导入前面板会再次核对连接与认证方式，避免把旧连接或旧账号
 * 的模特目录写入新连接。
 *
 * @param navKey 路由参数
 * @param providerConfigRepository 供应商配置仓库
 * @param remoteCatalogRepository 远端模型目录仓库
 * @param modelCatalog 官方模型目录
 */
@HiltViewModel(assistedFactory = ProviderModelsViewModel.Factory::class)
internal class ProviderModelsViewModel @AssistedInject constructor(
    @Assisted private val navKey: AiRoutes.ProviderModels,
    private val providerConfigRepository: AiProviderConfigRepository,
    private val remoteCatalogRepository: RemoteModelCatalogRepository,
    private val modelCatalog: ProviderModelCatalog,
) : BaseViewModel() {

    /** 页面阶段。 */
    val uiState: StateFlow<ProviderModelsUiState> = providerConfigRepository.configs
        .map { configs -> if (configs.any { it.configId == navKey.configId }) ProviderModelsUiState.Success else ProviderModelsUiState.Error }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ProviderModelsUiState.Loading)

    /** 当前供应商连接。 */
    val provider: StateFlow<AiProviderConfig?> = providerConfigRepository.configs
        .map { configs -> configs.firstOrNull { it.configId == navKey.configId } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** 搜索关键词可变状态源。 */
    private val _query = MutableStateFlow("")

    /** 对外暴露的搜索关键词。 */
    val query: StateFlow<String> = _query.asStateFlow()

    /** 搜索过滤后的模型列表。 */
    val visibleModels: StateFlow<List<ProviderModel>> = kotlinx.coroutines.flow.combine(provider, _query) { config, query ->
        val models = config?.models.orEmpty().sortedBy { it.sortOrder }
        val keyword = query.trim().lowercase()
        if (keyword.isEmpty()) models else models.filter {
            it.modelId.lowercase().contains(keyword) || it.displayName.lowercase().contains(keyword) || it.ownedBy.orEmpty().lowercase().contains(keyword)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 模型拉取进行中可变状态源。 */
    private val _isPulling = MutableStateFlow(false)

    /** 对外暴露的模型拉取进行中标记。 */
    val isPulling: StateFlow<Boolean> = _isPulling.asStateFlow()

    /** 页面提示可变状态源。 */
    private val _notice = MutableStateFlow<String?>(null)

    /** 对外暴露的页面提示。 */
    val notice: StateFlow<String?> = _notice.asStateFlow()

    /** 待导入的远端模型候选可变状态源，null 表示面板关闭。 */
    private val _importCandidates = MutableStateFlow<List<ProviderModel>?>(null)

    /** 对外暴露的待导入模型候选。 */
    val importCandidates: StateFlow<List<ProviderModel>?> = _importCandidates.asStateFlow()

    /** 导入候选中已选模型标识。 */
    private val _selectedModelIds = MutableStateFlow<Set<String>>(emptySet())

    /** 对外暴露的导入勾选集合。 */
    val selectedModelIds: StateFlow<Set<String>> = _selectedModelIds.asStateFlow()

    /** 导入来源连接快照与认证方式，用于确认导入时再次核对。 */
    private var importSnapshot: AiProviderConfig? = null

    /** 导入面板搜索关键词。 */
    private val _importQuery = MutableStateFlow("")

    /** 对外暴露的导入面板搜索关键词。 */
    val importQuery: StateFlow<String> = _importQuery.asStateFlow()

    /**
     * 更新搜索关键词。
     *
     * @param value 输入文本
     */
    fun onQueryChange(value: String) = run { _query.value = value }

    /**
     * 更新导入面板搜索关键词。
     *
     * @param value 输入文本
     */
    fun onImportQueryChange(value: String) = run { _importQuery.value = value }

    /**
     * 切换模型启用状态。
     *
     * @param modelKey 模型条目标识
     * @param enabled 是否启用
     */
    fun onToggleEnabled(modelKey: String, enabled: Boolean) {
        viewModelScope.launch {
            providerConfigRepository.setModelEnabled(navKey.configId, modelKey, enabled)
                .onFailure { AppSnackbar.show(it.message ?: string(AiImplRes.string.ai_provider_models_save_failed)) }
        }
    }

    /**
     * 选择当前模型。
     *
     * @param modelKey 模型条目标识
     */
    fun onSelectModel(modelKey: String) {
        viewModelScope.launch {
            providerConfigRepository.selectModel(navKey.configId, modelKey)
                .onFailure { AppSnackbar.show(it.message ?: string(AiImplRes.string.ai_provider_models_save_failed)) }
        }
    }

    /** 拉取远端模型目录并打开多选导入面板。 */
    fun onPullModels() {
        if (_isPulling.value) return
        val config = provider.value ?: return
        viewModelScope.launch {
            _isPulling.value = true
            _notice.value = null
            runCatching { withContext(Dispatchers.IO) { remoteCatalogRepository.fetchModels(config) } }
                .onSuccess { result ->
                    result.onSuccess { fetched ->
                        val existingIds = config.models.map { it.modelId.lowercase() }.toSet()
                        val candidates = fetched.filter { it.modelId.lowercase() !in existingIds }
                        if (candidates.isEmpty()) {
                            _notice.value = string(AiImplRes.string.ai_provider_models_remote_empty)
                        } else {
                            importSnapshot = config.copy(models = emptyList())
                            _importCandidates.value = candidates
                            _selectedModelIds.value = emptySet()
                            _importQuery.value = ""
                        }
                    }.onFailure { error ->
                        _notice.value = string(AiImplRes.string.ai_provider_model_fetch_failed, error.message ?: string(AiImplRes.string.ai_provider_test_unknown))
                    }
                }
                .onFailure { error ->
                    _notice.value = string(AiImplRes.string.ai_provider_model_fetch_failed, error.message ?: string(AiImplRes.string.ai_provider_test_unknown))
                }
            _isPulling.value = false
        }
    }

    /** 关闭导入面板。 */
    fun onDismissImport() {
        _importCandidates.value = null
        importSnapshot = null
        _selectedModelIds.value = emptySet()
    }

    /**
     * 勾选或取消勾选一个导入候选。
     *
     * @param modelId 模型标识
     */
    fun onToggleImportCandidate(modelId: String) {
        val current = _selectedModelIds.value
        _selectedModelIds.value = if (modelId in current) current - modelId else current + modelId
    }

    /**
     * 全选或取消全选当前可见候选。
     *
     * @param ids 可见候选的模型标识
     */
    fun onToggleImportAll(ids: Set<String>) {
        val current = _selectedModelIds.value
        val allSelected = ids.isNotEmpty() && ids.all { it in current }
        _selectedModelIds.value = if (allSelected) current - ids else current + ids
    }

    /** 确认导入已选候选，重新核对连接一致性后写入。 */
    fun onConfirmImport() {
        val candidates = _importCandidates.value ?: return
        val snapshot = importSnapshot ?: return
        val selected = candidates.filter { it.modelId in _selectedModelIds.value }
        if (selected.isEmpty()) return
        viewModelScope.launch {
            val current = provider.value
            val consistent = current != null &&
                current.configId == snapshot.configId && current.authMode == snapshot.authMode &&
                current.baseUrl.trim().trimEnd('/') == snapshot.baseUrl.trim().trimEnd('/') &&
                current.effectiveProtocol == snapshot.effectiveProtocol
            if (!consistent) {
                _notice.value = string(AiImplRes.string.ai_provider_login_reauth)
                onDismissImport()
                return@launch
            }
            val result = providerConfigRepository.importModels(
                configId = navKey.configId,
                models = selected.map { if (it.modelKey.isBlank()) it.copy(modelKey = "remote-" + java.util.UUID.randomUUID()) else it },
            )
            result.onSuccess { count ->
                AppSnackbar.show(AppSnackbar.resolveString(AiImplRes.string.ai_provider_models_imported, count))
                onDismissImport()
            }.onFailure { AppSnackbar.show(it.message ?: string(AiImplRes.string.ai_provider_models_save_failed)) }
        }
    }

    /** 导入官方预设目录中尚未存在的模型。 */
    fun onImportCatalog() {
        val config = provider.value ?: return
        val candidates = modelCatalog.modelsForProvider(config)
            .filter { preset -> config.models.none { it.modelId.equals(preset.modelId, ignoreCase = true) } }
        if (candidates.isEmpty()) {
            _notice.value = string(AiImplRes.string.ai_provider_models_catalog_empty)
            return
        }
        viewModelScope.launch {
            providerConfigRepository.importModels(config.configId, candidates)
                .onSuccess { count -> AppSnackbar.show(AppSnackbar.resolveString(AiImplRes.string.ai_provider_models_imported, count)) }
                .onFailure { AppSnackbar.show(it.message ?: string(AiImplRes.string.ai_provider_models_save_failed)) }
        }
    }

    /**
     * 删除模型条目前二次确认。
     *
     * @param model 模型条目
     */
    fun onDeleteModel(model: ProviderModel) {
        AppDialogState.confirm(
            title = string(AiImplRes.string.ai_provider_models_delete_title),
            summary = string(AiImplRes.string.ai_provider_models_delete_summary, model.displayName.ifBlank { model.modelId }),
            confirmText = string(AiImplRes.string.ai_provider_models_delete),
            cancelText = string(com.joker.defthand.feature.ai.api.R.string.ai_action_cancel),
            onConfirm = {
                viewModelScope.launch {
                    providerConfigRepository.deleteModel(navKey.configId, model.modelKey)
                        .onFailure { AppSnackbar.show(it.message ?: string(AiImplRes.string.ai_provider_models_save_failed)) }
                }
            },
        )
    }

    /**
     * 解析字符串资源。
     *
     * @param resId 资源 ID
     * @param formatArgs 格式化参数
     * @return 文本
     */
    private fun string(@StringRes resId: Int, vararg formatArgs: Any): String =
        AppRuntimeContext.application.getString(resId, *formatArgs)

    /** 模型管理页 ViewModel 工厂。 */
    @AssistedFactory
    interface Factory {
        /**
         * 创建 ViewModel。
         *
         * @param navKey 路由参数
         * @return ViewModel 实例
         */
        fun create(navKey: AiRoutes.ProviderModels): ProviderModelsViewModel
    }
}
