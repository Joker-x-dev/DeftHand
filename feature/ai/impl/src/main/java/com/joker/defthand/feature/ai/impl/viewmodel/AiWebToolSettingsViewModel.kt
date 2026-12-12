package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.feature.ai.api.datastore.AiWebToolSettings
import com.joker.defthand.feature.ai.api.repository.AiWebToolSettingsRepository
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.state.AiWebToolSettingsNotice
import com.joker.defthand.feature.ai.impl.state.AiWebToolSettingsUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 网页工具设置页 ViewModel。
 *
 * 页面阶段由 [uiState] 承载；设置本体是独立状态流，编辑先落在内存，只有 [onSave] 才写入存储。
 * 搜索与正文读取都使用内置实现，页面只暴露抓取超时、正文上限与浏览器页面开关三项参数，
 * 不再提供搜索服务地址或凭据。读取失败时保留默认设置并进入错误阶段。
 *
 * @param repository 网页工具设置仓库
 * @author Joker.X
 */
@HiltViewModel
internal class AiWebToolSettingsViewModel @Inject constructor(
    private val repository: AiWebToolSettingsRepository,
) : BaseViewModel() {

    /** 页面阶段可变状态源。 */
    private val _uiState = MutableStateFlow<AiWebToolSettingsUiState>(AiWebToolSettingsUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<AiWebToolSettingsUiState> = _uiState.asStateFlow()

    /** 编辑中的网页工具设置。 */
    private val _settings = MutableStateFlow(AiWebToolSettings.DEFAULT)

    /** 对外暴露的编辑中设置。 */
    val settings: StateFlow<AiWebToolSettings> = _settings.asStateFlow()

    /** 是否存在未保存的修改。 */
    private val _dirty = MutableStateFlow(false)

    /** 对外暴露的未保存标记。 */
    val dirty: StateFlow<Boolean> = _dirty.asStateFlow()

    /** 是否正在保存。 */
    private val _saving = MutableStateFlow(false)

    /** 对外暴露的保存状态。 */
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    /** 最近一次保存结果提示。 */
    private val _notice = MutableStateFlow<AiWebToolSettingsNotice?>(null)

    /** 对外暴露的保存结果提示。 */
    val notice: StateFlow<AiWebToolSettingsNotice?> = _notice.asStateFlow()

    /** 已持久化的设置，用于判断是否存在未保存修改。 */
    private var savedSettings: AiWebToolSettings = AiWebToolSettings.DEFAULT

    init {
        loadSettings()
    }

    /** 重新读取持久化设置，用于读取失败后的重试。 */
    fun onRetry() = loadSettings()

    /**
     * 更新抓取超时。
     *
     * @param seconds 超时秒数
     * @author Joker.X
     */
    fun onFetchTimeoutChange(seconds: Int) {
        update { settings -> settings.copy(fetchTimeoutSeconds = seconds) }
    }

    /**
     * 更新单次正文上限。
     *
     * @param chars 字符上限
     * @author Joker.X
     */
    fun onFetchMaxCharsChange(chars: Int) {
        update { settings -> settings.copy(fetchMaxChars = chars) }
    }

    /**
     * 更新工具导航时是否打开浏览器页面。
     *
     * @param enabled 是否打开
     * @author Joker.X
     */
    fun onOpenBrowserPageChange(enabled: Boolean) {
        update { settings -> settings.copy(openBrowserPageOnUse = enabled) }
    }

    /** 提交当前设置。 */
    fun onSave() {
        if (_uiState.value != AiWebToolSettingsUiState.Success || _saving.value) return
        val target = _settings.value.normalized()
        _saving.value = true
        viewModelScope.launch {
            try {
                repository.saveSettings(target)
                    .onSuccess {
                        savedSettings = target
                        _settings.value = target
                        _dirty.value = false
                        _notice.value = AiWebToolSettingsNotice(
                            text = string(AiImplRes.string.ai_web_tools_saved),
                            isError = false,
                        )
                    }
                    .onFailure { failure ->
                        _notice.value = AiWebToolSettingsNotice(
                            text = string(
                                AiImplRes.string.ai_web_tools_save_failed,
                                failure.message ?: failure.javaClass.simpleName,
                            ),
                            isError = true,
                        )
                    }
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                _notice.value = AiWebToolSettingsNotice(
                    text = string(
                        AiImplRes.string.ai_web_tools_save_failed,
                        failure.message ?: failure.javaClass.simpleName,
                    ),
                    isError = true,
                )
            } finally {
                _saving.value = false
            }
        }
    }

    /** 读取持久化设置并进入对应页面阶段。 */
    private fun loadSettings() {
        viewModelScope.launch {
            _uiState.value = AiWebToolSettingsUiState.Loading
            runCatching { repository.getSettings() }
                .onSuccess { settings ->
                    val normalized = settings.normalized()
                    savedSettings = normalized
                    _settings.value = normalized
                    _dirty.value = false
                    _notice.value = null
                    _uiState.value = AiWebToolSettingsUiState.Success
                }
                .onFailure { _uiState.value = AiWebToolSettingsUiState.Error }
        }
    }

    /**
     * 更新内存设置并刷新未保存标记。
     *
     * @param transform 设置变换
     * @author Joker.X
     */
    private fun update(transform: (AiWebToolSettings) -> AiWebToolSettings) {
        val next = transform(_settings.value).normalized()
        _settings.value = next
        _dirty.value = next != savedSettings
        _notice.value = null
    }

    /**
     * 解析字符串资源。
     *
     * @param resId 字符串资源
     * @param args 格式化参数
     * @return 解析后的文本
     * @author Joker.X
     */
    private fun string(resId: Int, vararg args: Any): String =
        AppRuntimeContext.application.getString(resId, *args)
}
