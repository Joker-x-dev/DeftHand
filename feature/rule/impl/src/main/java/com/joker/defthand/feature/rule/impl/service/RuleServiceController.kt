package com.joker.defthand.feature.rule.impl.service

import android.content.ComponentName
import com.joker.defthand.core.accessibility.A11yPresence
import com.joker.defthand.core.accessibility.A11yServiceController
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.feature.rule.impl.runtime.engine.uiAutomationFlow
import com.joker.defthand.feature.rule.impl.runtime.privilege.AutomationService
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import com.joker.defthand.core.foundation.scope.appScope
import com.joker.defthand.core.foundation.util.log.AppLogger
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * 规则服务开关控制器。
 *
 * 「规则服务开关」只表达用户是否希望规则生效：开启时按当前通道拉起执行能力，
 * 关闭时暂停规则匹配并回收自动化通道。无障碍服务是规则、AI 等多个功能共用的基础能力，
 * 其常驻与否由用户意图 [A11yServiceController.isUserEnabled] 决定，不随规则服务开关被注销。
 *
 * @author Joker.X
 */
object RuleServiceController {

    private var initialized = false

    /**
     * 监听规则服务开关并同步执行通道状态。
     *
     * @author Joker.X
     */
    fun initialize() {
        if (initialized) return
        initialized = true
        // 注册无障碍服务组件与停用实现，供通用无障碍控制读取
        A11yPresence.register(
            component = ComponentName(AppRuntimeContext.application, RuleAccessibilityService::class.java),
            stop = { RuleAccessibilityService.instance?.shutdown() },
        )
        appScope.launch {
            var first = true
            RuleSettingsState.storeFlow
                .map { it.enableAutomator }
                .distinctUntilChanged()
                .collect { enabled ->
                    if (first) {
                        first = false
                        // 启动初始化：开启规则服务时才拉起执行通道；未开启也不注销无障碍，
                        // 同时按用户意图恢复无障碍，避免每次启动都要手动重新开启。
                        if (enabled) ensureChannelStarted() else restoreA11yIfNeeded()
                    } else {
                        apply(enabled)
                    }
                }
        }
    }

    /**
     * 应用规则服务开关状态。
     *
     * @param enabled 是否启用规则服务
     * @author Joker.X
     */
    suspend fun apply(enabled: Boolean) {
        if (enabled) {
            ensureChannelStarted()
        } else {
            stopChannel()
        }
    }

    /**
     * 应用回到前台时恢复无障碍服务。
     *
     * @author Joker.X
     */
    fun restoreA11y() {
        appScope.launch { restoreA11yIfNeeded() }
    }

    /**
     * 若用户希望无障碍保持开启且已授予写入安全设置，则自动拉起无障碍服务。
     *
     * @author Joker.X
     */
    private suspend fun restoreA11yIfNeeded() {
        if (RuleAccessibilityService.isRunning.value) return
        if (!A11yServiceController.isUserEnabled()) return
        if (!A11yServiceController.isWriteSecureSettingsGranted()) return
        A11yServiceController.startService()
    }

    /**
     * 确保当前执行通道已启动。
     *
     * 无障碍通道需要「写入安全设置」权限才能程序化拉起；自动化通道由特权层负责。
     *
     * @author Joker.X
     */
    private suspend fun ensureChannelStarted() {
        if (RuleSettingsState.storeFlow.value.useAutomation) {
            // 自动化通道由特权服务提供，未连接时静默等待连接后自动拉起
            AutomationService.tryConnect()
            return
        }
        if (RuleAccessibilityService.isRunning.value) {
            // 服务已常驻但可能尚未绑定为当前通道（如从自动化模式切回无障碍模式）
            RuleAccessibilityService.instance?.activateSystemChannel()
            return
        }
        if (!A11yServiceController.isWriteSecureSettingsGranted()) {
            AppLogger.d("规则服务已开启，但缺少写入安全设置权限，无法自动拉起无障碍")
            return
        }
        A11yServiceController.startService()
    }

    /**
     * 停止规则匹配并回收自动化通道。
     *
     * 无障碍服务是规则、AI 等多个功能共用的基础能力，关闭规则服务时只暂停匹配，
     * 不注销无障碍，避免下次启动还要手动重新授权。
     *
     * @author Joker.X
     */
    private fun stopChannel() {
        uiAutomationFlow.value?.shutdown()
    }

    /**
     * 判断当前是否有执行通道在运行。
     *
     * @return 有通道运行时返回 true
     * @author Joker.X
     */
    fun isChannelRunning(): Boolean =
        RuleAccessibilityService.isRunning.value || uiAutomationFlow.value != null

}
