package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseFormViewModel
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.ai.api.datastore.AiWebToolSettings
import com.joker.defthand.feature.ai.api.repository.AiWebToolSettingsRepository
import com.joker.defthand.feature.ai.impl.state.AiWebToolSettingsUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * 网页工具设置页 ViewModel。
 *
 * 页面阶段由 [uiState] 承载；设置草稿、未保存状态、保存锁和返回确认由
 * [BaseFormViewModel] 统一管理。搜索与正文读取都使用内置实现，页面只暴露抓取超时、
 * 正文上限与浏览器页面开关三项参数，不再提供搜索服务地址或凭据。
 *
 * @param repository 网页工具设置仓库
 * @author Joker.X
 */
@HiltViewModel
internal class AiWebToolSettingsViewModel @Inject constructor(
    private val repository: AiWebToolSettingsRepository,
) : BaseFormViewModel<AiWebToolSettings, Unit, String>(
    initial = AiWebToolSettings.DEFAULT,
    validator = { emptyMap() },
) {

    /** 页面阶段可变状态源。 */
    private val _uiState = MutableStateFlow<AiWebToolSettingsUiState>(AiWebToolSettingsUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<AiWebToolSettingsUiState> = _uiState.asStateFlow()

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

    /**
     * 保存前收敛取值范围并写入存储。
     * @param snapshot 校验通过的设置快照
     * @return 实际写入的设置
     */
    override suspend fun persist(snapshot: AiWebToolSettings): AiWebToolSettings {
        val target = snapshot.normalized()
        repository.saveSettings(target).getOrThrow()
        return target
    }

    /**
     * 通过一次性提示反馈保存结果。
     * @param result 保存结果
     */
    override fun onResult(result: Result<AiWebToolSettings>) {
        result.onSuccess {
            AppSnackbar.show(AiImplRes.string.ai_web_tools_saved)
        }.onFailure { error ->
            AppSnackbar.show(
                message = string(
                    AiImplRes.string.ai_web_tools_save_failed,
                    error.message ?: error.javaClass.simpleName,
                ),
            )
        }
    }

    /** 读取持久化设置并进入对应页面阶段。 */
    private fun loadSettings() {
        viewModelScope.launch {
            _uiState.value = AiWebToolSettingsUiState.Loading
            runCatching { repository.getSettings() }
                .onSuccess { settings ->
                    form.load(settings.normalized())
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
        form.update(transform(draft.value).normalized())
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
