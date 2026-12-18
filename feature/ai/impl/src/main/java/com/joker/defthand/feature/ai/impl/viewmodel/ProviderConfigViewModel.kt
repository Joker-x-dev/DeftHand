package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.annotation.StringRes
import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.repository.AiProviderConfigRepository
import com.joker.defthand.feature.ai.impl.runtime.agent.auth.ProviderCredentialRepository
import com.joker.defthand.feature.ai.impl.model.configDisplayName
import com.joker.defthand.feature.ai.impl.state.ProviderConfigUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.model.ProviderProfile
import com.joker.defthand.feature.ai.impl.model.providerProfiles
import com.joker.defthand.feature.ai.api.R as AiRes

/**
 * 云端模型标签页 ViewModel。
 *
 * 数据来源统一为 [AiProviderConfigRepository]：页面只订阅本 ViewModel 暴露的状态流并回传事件，
 * 不直接读写键值存储。标签页承担列表层与选择弹层：展示已配置的多条供应商、删除前确认、
 * 新增与编辑交由供应商表单页完成。
 *
 * 页面阶段由 [uiState] 承载；配置列表、当前选中项与选择弹层可见性都是独立业务状态。
 *
 * @param providerConfigRepository 供应商配置仓库
 * @param credentialRepository 订阅账号凭据仓库，连接删除后清理绑定凭据
 * @author Joker.X
 */
@HiltViewModel
internal class ProviderConfigViewModel @Inject constructor(
    private val providerConfigRepository: AiProviderConfigRepository,
    private val credentialRepository: ProviderCredentialRepository,
) : BaseViewModel() {

    /** 配置读取阶段可变状态源，只表达读取动作的结果。 */
    private val _loadState = MutableStateFlow<ProviderConfigUiState>(ProviderConfigUiState.Loading)

    /** 对外暴露的页面阶段：读取中 / 已就绪 / 读取失败 / 尚无配置。 */
    val uiState: StateFlow<ProviderConfigUiState> =
        combine(_loadState, providerConfigRepository.configs) { loadState, configs ->
            when (loadState) {
                ProviderConfigUiState.Loading, ProviderConfigUiState.Error -> loadState
                else -> if (configs.isEmpty()) {
                    ProviderConfigUiState.Empty
                } else {
                    ProviderConfigUiState.Success
                }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = ProviderConfigUiState.Loading,
        )

    /** 已保存的供应商配置列表，按新增顺序排列。 */
    val configs: StateFlow<List<AiProviderConfig>> = providerConfigRepository.configs

    /** 可选供应商条目，首项固定为自定义配置。 */
    val providers: List<ProviderProfile> = providerProfiles(string(AiImplRes.string.ai_provider_custom))

    init {
        loadConfig()
    }

    /** 重新读取已保存配置，用于首次进入与读取失败后的重试。 */
    fun onRetry() {
        loadConfig()
    }

    /**
     * 删除配置，删除前由全局确认弹窗二次确认。
     *
     * @param configId 待删除配置标识
     */
    fun onDeleteConfig(configId: String) {
        val config = configs.value.firstOrNull { it.configId == configId } ?: return
        val customName = string(AiImplRes.string.ai_provider_custom)
        AppDialogState.confirm(
            title = string(AiImplRes.string.ai_provider_delete_title),
            summary = string(AiImplRes.string.ai_provider_delete_summary, config.configDisplayName(customName)),
            confirmText = string(AiImplRes.string.ai_provider_delete),
            cancelText = string(AiRes.string.ai_action_cancel),
            onConfirm = {
                viewModelScope.launch {
                    providerConfigRepository.deleteConfig(configId)
                        .onSuccess {
                            // 凭据存储的清理不占用主线程。
                            withContext(Dispatchers.IO) { credentialRepository.forget(configId) }
                            AppSnackbar.show(AiImplRes.string.ai_provider_deleted)
                        }
                        .onFailure { AppSnackbar.show(AiImplRes.string.ai_provider_delete_failed) }
                }
            },
        )
    }

    /** 读取已保存配置并进入对应页面阶段。 */
    private fun loadConfig() {
        viewModelScope.launch {
            _loadState.value = ProviderConfigUiState.Loading
            providerConfigRepository.reload()
                .onSuccess { _loadState.value = ProviderConfigUiState.Success }
                .onFailure { _loadState.value = ProviderConfigUiState.Error }
        }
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
}
