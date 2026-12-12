package com.joker.defthand.feature.system.impl.viewmodel

import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.common.api.navigation.CommonNavigator
import com.joker.defthand.core.data.state.AppSettingsState
import com.joker.defthand.core.state.AppSettingsUiState
import com.joker.defthand.core.automation.privilege.PrivilegeState
import com.joker.defthand.core.data.update.AppUpdateManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

/**
 * 设置页面状态处理。
 *
 * 读写全局应用设置，并向设置页面提供稳定的只读状态流。
 *
 * @author Joker.X
 */
@HiltViewModel
class SettingViewModel @Inject constructor(
    private val appSettingsState: AppSettingsState,
    private val appUpdateManager: AppUpdateManager,
) : BaseViewModel() {

    /**
     * 手动检查应用更新。
     *
     * 已是最新或检查失败时给出提示，发现新版本时由更新管理器弹出提示。
     */
    fun checkUpdate() {
        appUpdateManager.checkForUpdate(manual = true)
    }
    /**
     * 设置页面只读状态
    */
    val uiState: StateFlow<AppSettingsUiState> = appSettingsState.uiState

    /**
     * 后台常驻开关状态
     */
    val backgroundResident: StateFlow<Boolean> = PrivilegeState.backgroundResident

    /**
     * 更新后台常驻开关
     *
     * @param enabled 是否启用后台常驻
     */
    fun setBackgroundResident(enabled: Boolean) {
        PrivilegeState.setBackgroundResident(enabled)
    }

    /**
     * 更新主题模式
     *
     * @param value COUI 主题模式索引
    */
    fun updateThemeMode(value: Int) {
        appSettingsState.updateThemeMode(value)
    }


    /**
     * 更新动态主题主色。
     *
     * @param value 主题主色的整数表示
     */
    fun updateKeyColor(value: Int) = appSettingsState.updateKeyColor(value)

    /**
     * 更新动态主题调色板样式。
     *
     * @param value COUI 调色板样式索引
     */
    fun updatePaletteStyle(value: Int) = appSettingsState.updatePaletteStyle(value)

    /**
     * 更新动态主题颜色规范。
     *
     * @param value COUI 颜色规范索引
     */
    fun updateColorSpec(value: Int) = appSettingsState.updateColorSpec(value)

    /**
     * 更新超椭圆形状开关。
     *
     * @param enabled 是否启用超椭圆形状
     */
    fun setEnableSquircle(enabled: Boolean) {
        appSettingsState.updateDisplaySettings(enableSquircle = enabled)
    }

    /**
     * 更新模糊效果开关。
     *
     * @param enabled 是否启用模糊效果
     */
    fun setEnableBlur(enabled: Boolean) {
        appSettingsState.updateDisplaySettings(enableBlur = enabled)
    }

    /**
     * 更新实时帧率监控显示状态。
     *
     * @param enabled 是否显示实时帧率监控
     */
    fun setShowFpsMonitor(enabled: Boolean) {
        appSettingsState.updateDisplaySettings(showFpsMonitor = enabled)
    }

    /**
     * 更新滚动边缘触觉反馈开关。
     *
     * @param enabled 是否启用滚动边缘触觉反馈
     */
    fun setEnableScrollEndHaptic(enabled: Boolean) {
        appSettingsState.updateDisplaySettings(enableScrollEndHaptic = enabled)
    }

    /**
     * 打开 About 页面。
     */
    fun openAbout() {
        CommonNavigator.toAbout()
    }
}
