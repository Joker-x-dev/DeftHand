package com.joker.defthand.feature.rule.impl.runtime.privilege

import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.feature.rule.impl.R as RuleImplRes
import com.joker.defthand.core.automation.privilege.PrivilegeSource
import com.joker.defthand.core.automation.privilege.toPrivilegeSource
import com.joker.defthand.core.permission.CapabilityState
import com.joker.defthand.core.permission.Capability
import com.joker.defthand.core.automation.privilege.PrivilegeConnection
import com.joker.defthand.core.automation.privilege.PrivilegeContext
import com.joker.defthand.core.automation.privilege.privilegeContextFlow
import com.joker.defthand.feature.rule.impl.runtime.engine.AutomationChannelState
import com.joker.defthand.feature.rule.impl.runtime.engine.updateTopTaskAppId
import com.joker.defthand.core.foundation.scope.appScope
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.feature.rule.api.base.RuleToast
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import priv.kit.core.Privilege
import priv.kit.core.PrivilegeServerInfo

/**
 * 规则域特权服务接入。
 *
 * 特权层只提供连接状态与上下文能力，本文件负责把状态变化接到规则引擎：
 * 更新顶层应用判定来源、按工作模式拉起自动化通道、挂载任务栈监听。
 *
 * @author Joker.X
 */

/**
 * 初始化规则域特权服务监听。
 *
 * 应用启动时调用一次，特权服务连接与断开都会驱动规则引擎的顶层应用判定与执行通道切换。
 *
 * @author Joker.X
 */
fun initRulePrivilege() {
    RulePrivilegeHooks.topCpnProvider = { privilegeContextFlow.value?.topCpn() }
    RulePrivilegeHooks.otherUiAutomationRunningProvider = { AutomationService.isOtherUiAutomationRunning() }
    appScope.launch(Dispatchers.IO) {
        combine(
            Privilege.serverState,
            RuleSettingsState.storeFlow.map { it.enableAutomator to it.useAutomation }.distinctUntilChanged(),
            CapabilityState.observe(listOf(Capability.APP_LIST)),
        ) { server, mode, grants -> Triple(server, mode, grants[Capability.APP_LIST]) }
            .collect { (server, mode, appList) ->
                val (ruleEnabled, useAutomation) = mode
                runCatching {
                    applyPrivilegeServer(server)
                    val context = privilegeContextFlow.value ?: return@runCatching
                    val source = context.toPrivilegeSource()
                    val supported = source == PrivilegeSource.SHELL || source == PrivilegeSource.ROOT
                    if (ruleEnabled && appList && supported) {
                        if (context.registerTaskStackListener(CompatTaskStackListener)) {
                            context.topCpn()?.let { updateTopTaskAppId(it.packageName) }
                        }
                        if (useAutomation) AutomationService.tryConnect()
                    } else {
                        AutomationChannelState.flow.value?.shutdown(true)
                        context.unregisterTaskStackListener()
                    }
                }.onFailure { error ->
                    AppLogger.d("更新特权服务状态失败", error)
                    RuleToast.show("特权服务状态更新失败：${error.message}")
                }
            }
    }
}

/**
 * 应用特权服务状态变化。
 *
 * @param serverInfo 新的服务信息，为空表示服务已断开
 * @author Joker.X
 */
private suspend fun applyPrivilegeServer(serverInfo: PrivilegeServerInfo?) =
    withContext(Dispatchers.IO) {
        val oldContext = privilegeContextFlow.value
        if (oldContext?.serverInfo == serverInfo) return@withContext
        if (serverInfo != null) {
            oldContext?.let { releasePrivilegeContext(it) }
            val context = PrivilegeContext.create(serverInfo)
            PrivilegeConnection.update(context)
        } else if (oldContext != null) {
            releasePrivilegeContext(oldContext)
            RuleToast.show(AppRuntimeContext.application.getString(RuleImplRes.string.impl_rule_disconnected))
        }
    }

/**
 * 断开并释放特权上下文。
 *
 * @param context 待释放的特权上下文
 * @author Joker.X
 */
private suspend fun releasePrivilegeContext(context: PrivilegeContext) {
    if (!PrivilegeConnection.flow.compareAndSet(context, null)) return
    AutomationChannelState.flow.value?.shutdown(true)
    runCatching { context.destroy() }
        .onFailure { AppLogger.d("释放特权上下文失败", it) }
}
