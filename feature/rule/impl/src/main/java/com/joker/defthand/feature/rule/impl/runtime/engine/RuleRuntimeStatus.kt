package com.joker.defthand.feature.rule.impl.runtime.engine

import com.joker.defthand.core.permission.PermissionMode
import com.joker.defthand.core.permission.CapabilityState
import com.joker.defthand.core.permission.Capability
import com.joker.defthand.core.accessibility.A11yServiceController
import com.joker.defthand.core.automation.privilege.PrivilegeConnection
import com.joker.defthand.core.automation.privilege.PrivilegeSource
import com.joker.defthand.core.automation.privilege.toPrivilegeSource
import com.joker.defthand.core.accessibility.A11yChannel
import com.joker.defthand.feature.rule.impl.service.RuleAccessibilityService
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import com.joker.defthand.feature.rule.api.state.RuleSubscriptionState
import com.joker.defthand.core.foundation.scope.appScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * 实际执行通道。
 *
 * 取值描述用户选择的执行模式所对应的有效通道：
 * 无障碍通道需要无障碍服务实例绑定，自动化通道需要特权服务连接后拉起 UiAutomation。
 *
 * @author Joker.X
 */
enum class RuleChannel {
    /** 没有任何通道在执行。 */
    NONE,

    /** 无障碍服务实例已绑定。 */
    A11Y,

    /** 自动化通道实例已绑定。 */
    AUTOMATION,
}

/**
 * 规则运行时状态。
 *
 * 汇总「用户意图、执行通道、自动化来源、无障碍登记、规则数量」五类事实，作为首页与权限页的统一事实源，
 * 避免各处自行拼接导致「已开启但不会执行」一类的误导表达。
 *
 * @param channel 当前实际执行通道
 * @param privilegeSource 自动化通道的来源身份
 * @param automatorMode 用户选择的执行通道模式
 * @param enabled 用户是否开启规则服务
 * @param a11yEnabled 无障碍服务是否已在系统中登记
 * @param matchEnabled 规则匹配是否未被暂停
 * @param activeRuleCount 当前生效的规则数量
 * @param missingCapability 所选通道首个未满足的必需能力
 * @author Joker.X
 */
data class RuleRuntimeStatus(
    val channel: RuleChannel = RuleChannel.NONE,
    val privilegeSource: PrivilegeSource = PrivilegeSource.NONE,
    val automatorMode: A11yChannel = A11yChannel.A11yMode,
    val enabled: Boolean = false,
    val a11yEnabled: Boolean = false,
    val matchEnabled: Boolean = true,
    val activeRuleCount: Int = 0,
    val missingCapability: Capability? = null,
) {

    /** 特权服务是否已连接。 */
    val privilegeConnected: Boolean
        get() = privilegeSource != PrivilegeSource.NONE

    /** 是否存在已生效的规则。 */
    val hasActiveRules: Boolean
        get() = activeRuleCount > 0

    /**
     * 规则现在是否真的会执行。
     *
     * 必须同时满足：用户已开启、存在执行通道、规则未被暂停、至少有一条生效规则。
     *
     * @author Joker.X
     */
    val effectiveRunning: Boolean
        get() = enabled && channel != RuleChannel.NONE && matchEnabled && hasActiveRules

    /**
     * 用户开启但执行通道未就绪的异常态。
     *
     * 该状态下规则不会执行，页面必须显式提示原因，而不是笼统显示「已开启」。
     *
     * @author Joker.X
     */
    val blockedWhileEnabled: Boolean
        get() = enabled && channel == RuleChannel.NONE
}

/**
 * 规则运行时状态流。
 *
 * 由设置、特权服务、无障碍实例与规则摘要派生，供首页、权限中心与工作模式页共用。
 * 状态源需要常驻订阅以反映后台变化，因此与规则数据层一致使用进程级单例。
 *
 * @author Joker.X
 */
object RuleRuntimeStatusSource {

    /** 统一运行时状态。 */
    val status: StateFlow<RuleRuntimeStatus> = combine(
        RuleSettingsState.storeFlow,
        PrivilegeConnection.flow,
        combine(
            RuleAccessibilityService.isRunning,
            uiAutomationFlow,
        ) { a11yRunning, automation -> a11yRunning to (automation != null) },
        RuleSubscriptionState.ruleSummaryFlow,
        CapabilityState.observe((PermissionMode.RULE_A11Y.required + PermissionMode.RULE_PRIVILEGE.required).distinct()),
    ) { settings, privilegeContext, (a11yRunning, automationRunning), summary, grants ->
        val missing = rulePermissionMode(settings.useAutomation).required.firstOrNull { !grants[it] }
        // 服务正在断开时 Binder 可能仍存活，执行资格以统一授权快照为准。
        val channel = if (missing != null) RuleChannel.NONE else selectedRuleChannel(
            automation = settings.useAutomation,
            appList = grants[Capability.APP_LIST],
            accessibility = a11yRunning,
            automationRunning = automationRunning,
            source = privilegeContext.toPrivilegeSource(),
        )
        RuleRuntimeStatus(
            channel = channel,
            missingCapability = missing,
            privilegeSource = privilegeContext.toPrivilegeSource(),
            automatorMode = A11yChannel.findByValue(settings.automatorMode),
            enabled = settings.enableAutomator,
            a11yEnabled = A11yServiceController.isServiceEnabled(),
            matchEnabled = settings.enableMatch,
            activeRuleCount = summary.globalGroups.size + summary.appSize + summary.appGroupSize,
        )
    }.stateIn(
        scope = appScope,
        started = SharingStarted.Eagerly,
        initialValue = RuleRuntimeStatus(),
    )
}

/**
 * 规则通道与用户选择必须一致。失去应用列表或选定通道后停止派发。
 * @param automation 是否选择高级自动化
 * @param appList 应用列表是否可用
 * @param accessibility 无障碍服务是否就绪
 * @param automationRunning 自动化连接是否就绪
 * @param source 当前服务身份
 * @return 当前允许使用的通道
 */
internal fun selectedRuleChannel(
    automation: Boolean,
    appList: Boolean,
    accessibility: Boolean,
    automationRunning: Boolean,
    source: PrivilegeSource,
): RuleChannel = when {
    !appList -> RuleChannel.NONE
    !automation && accessibility -> RuleChannel.A11Y
    automation && automationRunning && (source == PrivilegeSource.SHELL || source == PrivilegeSource.ROOT) ->
        RuleChannel.AUTOMATION
    else -> RuleChannel.NONE
}

/**
 * 获取规则入口选定通道的授权需求。
 * @param automation 是否选用自动化
 * @return 对应启动模式
 */
internal fun rulePermissionMode(automation: Boolean): PermissionMode =
    if (automation) PermissionMode.RULE_PRIVILEGE else PermissionMode.RULE_A11Y
