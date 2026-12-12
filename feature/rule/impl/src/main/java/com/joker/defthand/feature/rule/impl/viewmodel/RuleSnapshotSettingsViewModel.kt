package com.joker.defthand.feature.rule.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import com.joker.defthand.feature.rule.impl.state.RuleSnapshotSettingsUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import com.joker.defthand.feature.rule.api.R as RuleRes


/**
 * 快照设置页面 ViewModel。
 *
 * 维护快照触发方式、截图处理与导出开关，并提供截屏快照触发配置的编辑态。
 *
 * @author Joker.X
 */
@HiltViewModel
class RuleSnapshotSettingsViewModel @Inject constructor() : BaseViewModel() {

    /** 截屏快照配置弹层是否展示。 */
    private val configVisibleFlow = MutableStateFlow(false)

    /** 截屏快照配置弹层是否展示。 */
    val configVisible: StateFlow<Boolean> = configVisibleFlow.asStateFlow()

    /** 配置草稿中的目标应用包名。 */
    private val configAppFlow = MutableStateFlow("")

    /** 配置草稿中的目标应用包名。 */
    val configApp: StateFlow<String> = configAppFlow.asStateFlow()

    /** 配置草稿中的特征事件选择器。 */
    private val configSelectorFlow = MutableStateFlow("")

    /** 配置草稿中的特征事件选择器。 */
    val configSelector: StateFlow<String> = configSelectorFlow.asStateFlow()

    /** 页面状态。 */
    val uiState: StateFlow<RuleSnapshotSettingsUiState> = RuleSettingsState.storeFlow
        .map { settings ->
            RuleSnapshotSettingsUiState(
                volumeTrigger = settings.captureVolumeChange,
                screenshotTrigger = settings.captureScreenshot,
                hideStatusBar = settings.hideSnapshotStatusBar,
                saveToast = settings.snapshotToast,
                autoExport = settings.autoExportSnapshot,
                targetAppId = settings.screenshotTargetAppId,
                eventSelector = settings.screenshotEventSelector,
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RuleSnapshotSettingsUiState())

    /**
     * 切换音量快照开关。
     *
     * @author Joker.X
     */
    fun onToggleVolumeTrigger() {
        RuleSettingsState.toggleCaptureVolumeChange()
    }

    /**
     * 切换截屏快照开关。
     *
     * @author Joker.X
     */
    fun onToggleScreenshotTrigger() {
        RuleSettingsState.toggleCaptureScreenshot()
    }

    /**
     * 切换隐藏状态栏开关。
     *
     * @author Joker.X
     */
    fun onToggleHideStatusBar() {
        RuleSettingsState.toggleHideSnapshotStatusBar()
    }

    /**
     * 切换保存提示开关。
     *
     * @author Joker.X
     */
    fun onToggleSaveToast() {
        RuleSettingsState.toggleSnapshotToast()
    }

    /**
     * 切换自动保存至下载开关。
     *
     * @author Joker.X
     */
    fun onToggleAutoExport() {
        RuleSettingsState.toggleAutoExportSnapshot()
    }

    /**
     * 打开截屏快照配置弹层。
     *
     * @author Joker.X
     */
    fun onOpenConfig() {
        val state = uiState.value
        configAppFlow.value = state.targetAppId
        configSelectorFlow.value = state.eventSelector
        configVisibleFlow.value = true
    }

    /**
     * 更新配置草稿中的目标应用包名。
     *
     * @param value 最新输入
     * @author Joker.X
     */
    fun onConfigAppChange(value: String) {
        configAppFlow.value = value
    }

    /**
     * 更新配置草稿中的特征事件选择器。
     *
     * @param value 最新输入
     * @author Joker.X
     */
    fun onConfigSelectorChange(value: String) {
        configSelectorFlow.value = value
    }

    /**
     * 关闭截屏快照配置弹层。
     *
     * @author Joker.X
     */
    fun onDismissConfig() {
        configVisibleFlow.value = false
    }

    /**
     * 保存截屏快照触发配置。
     *
     * 目标应用与特征事件选择器缺一不可，缺失时提示且不关闭弹层。
     *
     * @author Joker.X
     */
    fun onConfirmConfig() {
        val appId = configAppFlow.value.trim()
        val selector = configSelectorFlow.value.trim()
        if (appId.isEmpty() || selector.isEmpty()) {
            AppSnackbar.show(RuleRes.string.rule_snapshot_config_required)
            return
        }
        RuleSettingsState.updateScreenshotTrigger(appId = appId, selector = selector)
        configVisibleFlow.value = false
    }
}
