package com.joker.defthand.feature.rule.impl.service

import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.permission.Capability
import com.joker.defthand.core.permission.CapabilityGrants
import com.joker.defthand.core.service.window.WindowRuntime
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.rule.impl.R
import com.joker.defthand.core.permission.CapabilityState
import com.joker.defthand.core.service.window.WindowController
import com.joker.defthand.feature.rule.api.model.RuleRuntimeOptions
import com.joker.defthand.feature.rule.api.model.requiresOverlay
import com.joker.defthand.feature.rule.api.model.runtimeOptions
import com.joker.defthand.feature.rule.api.model.withOverlayGrant
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** 规则设置、授权变化与前台恢复共用的服务控制器。 */
object RuleOverlayController {

    /** 窗口与通知全部关闭时停止轮询，运行期间撤权则停止服务。 */
    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun observe() {
        RuleSettingsState.storeFlow.map { it.runtimeOptions }
            .distinctUntilChanged()
            .flatMapLatest { options ->
                val required = options.serviceCapabilities()
                if (required.isNotEmpty()) {
                    CapabilityState.observe(required).map { options.allowedServices(it) }
                } else {
                    flowOf(options)
                }
            }
            .distinctUntilChanged()
            .collect { sync(it) }
    }

    /** 回到前台后重新检查授权并恢复被后台启动限制拦截的服务。 */
    fun syncNow() {
        val options = RuleSettingsState.storeFlow.value.runtimeOptions
        sync(options.allowedServices(CapabilityState.snapshot(options.serviceCapabilities())))
    }

    /**
     * 按当前可运行选项同步服务。
     * @param options 经权限和总开关过滤的服务选项
     */
    private fun sync(options: RuleRuntimeOptions) {
        RuleStatusService.sync(options.enableStatusService)
        for (window in RuleWindow.entries) {
            val enabled = window.requested(options)
            if (!WindowController.sync(enabled, window.service) && enabled) {
                onWindowFailure(window)
            }
        }
    }

    /**
     * 处理系统拒绝启动及异步创建失败，保留其他窗口和规则服务状态。
     * @param window 启动失败的窗口
     * @param error 服务创建或挂载异常
     * @return 已处理的失败由服务基类停止当前实例
     */
    internal fun onWindowFailure(window: RuleWindow, error: RuntimeException? = null): Boolean {
        if (error != null) AppLogger.d("规则窗口启动失败：$window", error)
        val foreground = WindowRuntime.appForegroundFlow.value
        val granted = CapabilityState.isGranted(Capability.OVERLAY)
        val current = RuleSettingsState.storeFlow.value
        if (window.rollback(current, foreground, granted) == current) return true
        RuleSettingsState.updateSettings { window.rollback(it, foreground, granted) }
        AppSnackbar.show(
            AppSnackbar.resolveString(R.string.impl_rule_window_failed, AppSnackbar.resolveString(window.title)),
        )
        return true
    }
}

/**
 * 仅订阅当前请求运行的服务所需能力。
 * @return 通知及窗口的独立授权需求
 */
internal fun RuleRuntimeOptions.serviceCapabilities(): List<Capability> = buildList {
    if (requiresOverlay) add(Capability.OVERLAY)
    if (enableStatusService) add(Capability.RULE_STATUS_NOTIFICATION)
}

/**
 * 按授权分别过滤窗口和常驻通知，保留原始设置。
 * @param grants 当前系统授权
 * @return 实际允许运行的服务
 */
internal fun RuleRuntimeOptions.allowedServices(grants: CapabilityGrants): RuleRuntimeOptions =
    withOverlayGrant(grants[Capability.OVERLAY]).copy(
        enableStatusService = enableStatusService && grants[Capability.RULE_STATUS_NOTIFICATION],
    )
