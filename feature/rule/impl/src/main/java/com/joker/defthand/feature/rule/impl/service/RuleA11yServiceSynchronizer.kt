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
 * 按应用维护无障碍服务运行状态。
 *
 * 「局部关闭」仅暂停屏蔽应用的规则匹配与节点读取，无障碍服务保持连接；
 * 不主动关闭服务，避免系统延迟释放 Binder 引用导致旧服务实例滞留。
 *
 * 启用无障碍通道且具备「写入安全设置」权限时，离开屏蔽应用后确保服务运行。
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
        if (settings.enableBlockA11yAppList && appId in RuleSettingsState.actualBlockA11yAppList) {
            // 屏蔽应用仅由规则门控抑制，服务保持运行
            return
        }
        if (!running && settings.useA11y) {
            AppLogger.d("局部关闭：当前应用不在屏蔽列表，确保无障碍服务运行")
            A11yServiceController.startService()
        }
    }

    /** 切换时长去抖窗口。 */
    private const val SWITCH_DEBOUNCE_MILLIS = 300L
}
