package com.joker.defthand.feature.rule.impl.viewmodel

import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.feature.rule.impl.R as RuleImplRes
import com.joker.defthand.feature.rule.api.base.RuleToast
import com.joker.defthand.feature.rule.impl.runtime.engine.rulePermissionMode
import com.joker.defthand.core.permission.Capability
import com.joker.defthand.core.permission.CapabilityRequest
import com.joker.defthand.core.permission.PermissionMode
import com.joker.defthand.core.permission.PermissionGate
import androidx.lifecycle.viewModelScope
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.rule.api.navigation.RuleNavigator
import com.joker.defthand.core.accessibility.A11yServiceController
import com.joker.defthand.core.accessibility.A11yChannel
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import com.joker.defthand.feature.rule.api.model.RuleSettingsEditField
import com.joker.defthand.feature.rule.impl.state.RuleSettingsUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn



/**
 * 规则设置页面 ViewModel
 *
 * 承载规则运行相关的设置项。执行通道与局部无障碍白名单在独立页面维护，
 * 本页只提供入口与状态摘要。
 *
 * @author Joker.X
 */
@HiltViewModel
class RuleSettingsViewModel @Inject constructor() : BaseViewModel() {

    /** 当前编辑字段可变状态源，为空时没有弹窗。 */
    private val editingFieldFlow = MutableStateFlow<RuleSettingsEditField?>(null)

    /** 当前正在编辑的字段，为空时没有弹窗。 */
    val editingField: StateFlow<RuleSettingsEditField?> = editingFieldFlow.asStateFlow()

    /** 当前编辑字段草稿可变状态源。 */
    private val fieldDraftFlow = MutableStateFlow("")

    /** 当前编辑字段的草稿。 */
    val fieldDraft: StateFlow<String> = fieldDraftFlow.asStateFlow()

    /** 「局部关闭」相关列表的数量汇总，避免页面状态组合超过五个 Flow。 */
    private val partialCounts: Flow<List<Int>> = combine(
        RuleSettingsState.a11yScopeAppListFlow,
        RuleSettingsState.blockMatchAppListFlow,
        RuleSettingsState.blockA11yAppListFlow,
        RuleSettingsState.disabledPageListFlow,
    ) { scopeApps, disabledApps, blockA11yApps, disabledPages ->
        listOf(scopeApps.size, disabledApps.size, blockA11yApps.size, disabledPages.size)
    }

    /** 页面状态。 */
    val uiState: StateFlow<RuleSettingsUiState> = combine(
        RuleSettingsState.storeFlow,
        partialCounts,
    ) { settings, counts ->
        RuleSettingsUiState(
            automatorMode = settings.automatorMode,
            actionToastEnabled = settings.actionToastEnabled,
            actionToastText = settings.actionToastText,
            scopeAppCount = counts[0],
            enableBlockA11y = settings.enableBlockA11yAppList,
            blockA11yFollowMatch = settings.blockA11yAppListFollowMatch,
            blockMatchCount = counts[1],
            blockA11yCount = counts[2],
            disabledPageCount = counts[3],
            statusNotification = settings.enableStatusService,
            notifTitle = settings.statusNotifTitle,
            notifText = settings.statusNotifText,
            snapshotButton = settings.enableSnapshotButton,
            activityService = settings.enableActivityService,
            eventService = settings.enableEventService,
            trackService = settings.enableTrackService,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RuleSettingsUiState())

    /**
     * 切换触发提示开关。
     *
     * @author Joker.X
     */
    fun onToggleActionToast() {
        RuleSettingsState.toggleActionToastEnabled()
    }

    /**
     * 进入指定字段的编辑态。
     *
     * @param field 目标字段
     * @author Joker.X
     */
    fun onStartEditField(field: RuleSettingsEditField) {
        val settings = uiState.value
        fieldDraftFlow.value = when (field) {
            RuleSettingsEditField.ToastText -> settings.actionToastText
            RuleSettingsEditField.NotifTitle -> settings.notifTitle
            RuleSettingsEditField.NotifText -> settings.notifText
        }
        editingFieldFlow.value = field
    }

    /**
     * 更新当前字段草稿。
     *
     * @param value 最新输入内容
     * @author Joker.X
     */
    fun onFieldDraftChange(value: String) {
        fieldDraftFlow.value = value
    }

    /**
     * 取消编辑当前字段。
     *
     * @author Joker.X
     */
    fun onCancelEditField() {
        editingFieldFlow.value = null
    }

    /**
     * 确认并持久化当前字段。
     *
     * 触发提示文案为空会失去提示意义，因此保留原值；通知标题与内容为空表示回落默认文案。
     *
     * @author Joker.X
     */
    fun onConfirmEditField() {
        val field = editingFieldFlow.value
        val text = fieldDraftFlow.value.trim()
        when (field) {
            RuleSettingsEditField.ToastText -> if (text.isNotEmpty()) {
                RuleSettingsState.updateActionToastText(text)
            }
            RuleSettingsEditField.NotifTitle -> RuleSettingsState.updateStatusNotifTitle(text)
            RuleSettingsEditField.NotifText -> RuleSettingsState.updateStatusNotifText(text)
            null -> Unit
        }
        editingFieldFlow.value = null
    }

    /**
     * 切换规则执行通道。
     *
     * 只写入用户意图，执行通道的启停由规则服务按开关与权限同步。
     *
     * @param mode 目标执行通道
     * @author Joker.X
     */
    fun onSelectAutomatorMode(mode: A11yChannel) {
        val current = RuleSettingsState.storeFlow.value
        if (current.automatorMode == mode.value) return
        if (!current.enableAutomator) {
            RuleSettingsState.updateAutomatorMode(mode.value)
            return
        }
        val target = rulePermissionMode(mode == A11yChannel.AutomationMode)
        PermissionGate.ensure(target) { granted ->
            if (granted && RuleSettingsState.storeFlow.value.automatorMode == current.automatorMode) {
                RuleSettingsState.updateAutomatorMode(mode.value)
                RuleToast.show(AppRuntimeContext.application.getString(RuleImplRes.string.impl_rule_mode_changed))
            }
        }
    }

    /**
     * 切换常驻状态通知开关。
     *
     * @author Joker.X
     */
    fun onToggleStatusNotification() {
        if (RuleSettingsState.storeFlow.value.enableStatusService) {
            RuleSettingsState.toggleStatusNotification()
            return
        }
        val request = CapabilityRequest.all(listOf(Capability.RULE_STATUS_NOTIFICATION))
        PermissionGate.ensure(request) { granted ->
            if (granted) RuleSettingsState.updateSettings { it.copy(enableStatusService = true) }
        }
    }

    /**
     * 打开局部无障碍白名单页面。
     *
     * @author Joker.X
     */
    fun onOpenScopeApps() {
        RuleNavigator.toRuleScopeApps()
    }

    /**
     * 切换「局部关闭」开关。
     *
     * @author Joker.X
     */
    fun onToggleBlockA11y() {
        RuleSettingsState.toggleEnableBlockA11yAppList()
    }

    /**
     * 切换屏蔽列表是否跟随匹配屏蔽列表。
     *
     * @author Joker.X
     */
    fun onToggleBlockA11yFollowMatch() {
        RuleSettingsState.toggleBlockA11yAppListFollowMatch()
    }

    /**
     * 打开屏蔽无障碍列表页面。
     *
     * @author Joker.X
     */
    fun onOpenBlockA11yApps() {
        RuleNavigator.toRuleBlockA11yApps()
    }

    /**
     * 打开界面日志页面。
     *
     * @author Joker.X
     */
    fun onOpenActivityLogs() {
        RuleNavigator.toRuleActivityLogs()
    }

    /**
     * 切换快照按钮开关。
     *
     * @author Joker.X
     */
    fun onToggleSnapshotButton() {
        toggleOverlay({ uiState.value.snapshotButton }) {
            RuleSettingsState.toggleSnapshotButton()
        }
    }

    /**
     * 切换界面服务开关。
     *
     * @author Joker.X
     */
    fun onToggleActivityService() {
        toggleOverlay({ uiState.value.activityService }) {
            RuleSettingsState.toggleActivityService()
        }
    }

    /**
     * 切换事件服务开关。
     *
     * @author Joker.X
     */
    fun onToggleEventService() {
        toggleOverlay({ uiState.value.eventService }) {
            RuleSettingsState.toggleEventService()
        }
    }

    /**
     * 切换悬浮窗追踪开关。
     *
     * @author Joker.X
     */
    fun onToggleTrackService() {
        toggleOverlay({ uiState.value.trackService }) {
            RuleSettingsState.toggleTrackService()
        }
    }

    /**
     * 切换悬浮窗开关。
     *
     * 未授予悬浮窗权限时先引导用户去系统设置授权，避免开关打开却不显示。
     *
     * @param current 读取实际开关，授权返回时再次核对
     * @param toggle 切换动作
     */
    private fun toggleOverlay(current: () -> Boolean, toggle: () -> Unit) {
        if (current()) {
            toggle()
            return
        }
        PermissionGate.ensure(PermissionMode.OVERLAY_ONLY) { granted ->
            if (granted && !current()) toggle()
        }
    }

    /**
     * 打开无障碍事件日志页面。
     *
     * @author Joker.X
     */
    fun onOpenA11yEventLogs() {
        RuleNavigator.toRuleA11yEventLogs()
    }

    /**
     * 打开触发记录页面。
     *
     * @author Joker.X
     */
    fun onOpenTriggerLogs() {
        RuleNavigator.toRuleTriggers()
    }

    /**
     * 打开按应用禁用页面。
     *
     * @author Joker.X
     */
    fun onOpenDisableApps() {
        RuleNavigator.toRuleDisableApps()
    }

    /**
     * 打开按页面禁用页面。
     *
     * @author Joker.X
     */
    fun onOpenDisablePages() {
        RuleNavigator.toRuleDisablePages()
    }

    /**
     * 打开快照审查页面。
     *
     * @author Joker.X
     */
    fun onOpenSnapshot() {
        RuleNavigator.toRuleSnapshot()
    }

    /**
     * 打开快照设置页面。
     *
     * @author Joker.X
     */
    fun onOpenSnapshotSettings() {
        RuleNavigator.toRuleSnapshotSettings()
    }

    /**
     * 打开节点检查页面。
     *
     * @author Joker.X
     */
    fun onOpenNodeInspector() {
        RuleNavigator.toNodeInspector()
    }

    /**
     * 判断是否已持有「写入安全设置」权限。
     *
     * @return 已授权时返回 true
     * @author Joker.X
     */
    fun hasWriteSecureSettings(): Boolean =
        A11yServiceController.isWriteSecureSettingsGranted()
}