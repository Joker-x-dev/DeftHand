package com.joker.defthand.feature.rule.impl.service

import com.joker.defthand.core.accessibility.A11yServiceController
import com.joker.defthand.feature.rule.impl.runtime.engine.topAppIdFlow
import com.joker.defthand.feature.rule.api.model.RuleSettings
import com.joker.defthand.core.foundation.scope.appScope
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import com.joker.defthand.core.foundation.util.log.AppLogger
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * 按应用自动启停无障碍服务。
 *
 * 对应 gkd「局部关闭」的真实机制：顶层应用进入屏蔽列表时关闭无障碍服务，离开后重新启用。
 * 彻底关闭服务比只在引擎内丢弃事件更彻底，也能规避部分应用的防无障碍检测。
 *
 * 重新启用需要「写入安全设置」权限；缺少该权限时不做任何切换，
 * 此时「局部关闭」仅通过规则匹配抑制生效。
 *
 * @author Joker.X
 */
object RuleA11yServiceSynchronizer {

    private var started = false

    /**
     * 启动监听。
     *
     * 进程内只注册一次；顶层应用或配置变化时按去抖窗口同步无障碍服务状态。
     *
     * @author Joker.X
     */
    @OptIn(FlowPreview::class)
    fun start() {
        if (started) return
        started = true
        appScope.launch {
            combine(
                topAppIdFlow,
                RuleSettingsState.storeFlow,
            ) { appId, settings -> appId to settings }
                .distinctUntilChanged()
                // 去抖：快速切换应用时避免反复启停无障碍服务
                .debounce(SWITCH_DEBOUNCE_MILLIS)
                .collect { (appId, settings) -> sync(appId, settings) }
        }
    }

    /**
     * 按当前顶层应用与配置同步无障碍服务状态。
     *
     * @param appId 顶层应用包名
     * @param settings 规则设置
     * @author Joker.X
     */
    private suspend fun sync(appId: String, settings: RuleSettings) {
        // 未启用规则时不接管录制、AI 共用的系统无障碍服务。
        if (!settings.enableAutomator || !A11yServiceController.isWriteSecureSettingsGranted()) return
        val running = RuleAccessibilityService.isRunning.value
        if (settings.enableBlockA11yAppList) {
            val blocked = appId in RuleSettingsState.actualBlockA11yAppList
            if (blocked && running) {
                AppLogger.d("局部关闭：$appId 在屏蔽列表中，关闭无障碍服务")
                A11yServiceController.stopService()
            } else if (!blocked && !running && settings.enableAutomator && settings.useA11y) {
                AppLogger.d("局部关闭：离开屏蔽应用，重新启用无障碍服务")
                A11yServiceController.startService()
            }
            return
        }
        // 关闭局部关闭后恢复服务，避免停留在「已关闭」状态
        if (!running && settings.enableAutomator && settings.useA11y) {
            A11yServiceController.startService()
        }
    }

    /** 切换时长去抖窗口。 */
    private const val SWITCH_DEBOUNCE_MILLIS = 300L
}
