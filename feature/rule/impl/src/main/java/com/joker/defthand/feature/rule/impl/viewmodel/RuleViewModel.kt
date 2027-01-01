package com.joker.defthand.feature.rule.impl.viewmodel

import com.joker.defthand.feature.rule.impl.runtime.privilege.AutomationService
import kotlinx.coroutines.Dispatchers
import com.joker.defthand.core.permission.CapabilityState
import com.joker.defthand.feature.rule.impl.runtime.engine.rulePermissionMode
import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.base.viewmodel.BaseDbListViewModel
import com.joker.defthand.feature.market.api.repository.MarketRepository
import com.joker.defthand.feature.rule.api.repository.SubsUpdateResult
import com.joker.defthand.feature.rule.api.repository.SubscriptionRepository
import com.joker.defthand.feature.rule.api.repository.SubscriptionUpdateChecker
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.core.model.request.MarketUpdateRequest
import com.joker.defthand.feature.market.api.navigation.MarketNavigator
import com.joker.defthand.feature.rule.api.navigation.RuleNavigator
import com.joker.defthand.core.permission.PermissionGate
import com.joker.defthand.feature.rule.impl.runtime.engine.RuleRuntimeStatus
import com.joker.defthand.feature.rule.impl.runtime.engine.RuleRuntimeStatusSource
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import com.joker.defthand.feature.rule.api.model.RuleSubsViewEntry
import com.joker.defthand.feature.rule.impl.state.RuleSubsUpdateState
import com.joker.defthand.feature.user.api.state.UserState
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.feature.rule.api.state.RuleSubscriptionState
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.market.api.component.MarketShareSheet
import com.joker.defthand.feature.market.api.repository.MarketFileExporter
import com.joker.defthand.feature.market.api.util.MarketPublishSource
import com.joker.defthand.feature.market.api.util.MarketShareContent
import com.joker.defthand.feature.market.api.state.MarketShareState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/** 分享弹层收起后再展示确认对话框的延迟，避免两个窗口切换互相打断。 */
private const val SHARE_SHEET_DISMISS_DELAY_MS = 250L

/**
 * 规则模式页面 ViewModel。
 *
 * 同时承载订阅列表与规则服务运行态：订阅卡片是订阅的主要操作入口——进入编辑模式、
 * 查看详情、检查并应用更新、删除；右下角按钮负责服务启停。
 * 更新与删除都带二次确认，避免误触造成不可恢复的结果。
 *
 * @param repository 规则订阅仓库
 * @param updateChecker 订阅更新检查器
 * @param fileExporter 方案文件导出器
 * @param marketRepository 方案市场仓库
 * @param userState 全局用户状态
 * @author Joker.X
 */
@HiltViewModel
class RuleViewModel @Inject constructor(
    private val repository: SubscriptionRepository,
    private val updateChecker: SubscriptionUpdateChecker,
    private val fileExporter: MarketFileExporter,
    private val marketRepository: MarketRepository,
    private val userState: UserState,
) : BaseDbListViewModel<RuleSubsViewEntry>() {


    /**
     * 最近一次自动检查发现的更新：订阅 ID 对应远程版本号。
     *
     * 页面据此只在确有新版本时展示更新入口，避免每张卡片都出现一个点了才知道有没有更新的按钮。
     */
    private val _updatableVersions = MutableStateFlow<Map<Long, Int>>(emptyMap())

    /** 可更新订阅及目标版本。 */
    val updatableVersions: StateFlow<Map<Long, Int>> = _updatableVersions.asStateFlow()

    init {
        initLoad()
        checkUpdatesOnEnter()
    }

    /**
     * 进入列表时静默检查一次订阅更新。
     *
     * 检查结果只写入更新状态，不弹窗、不打断浏览；失败时保持「无更新」状态。
     *
     * @author Joker.X
     */
    private fun checkUpdatesOnEnter() {
        viewModelScope.launch {
            val results = runCatching { updateChecker.checkAll() }.getOrDefault(emptyList())
            publishUpdateResults(results)
        }
    }

    /**
     * 汇总检查结果并同步到全局更新状态。
     *
     * @param results 单次检查的全部结果
     * @author Joker.X
     */
    private fun publishUpdateResults(results: List<SubsUpdateResult>) {
        val versions = results.filterIsInstance<SubsUpdateResult.Available>()
            .associate { it.subscriptionId to it.toVersion }
        _updatableVersions.value = versions
        RuleSubsUpdateState.update(versions.keys)
    }

    /**
     * 移除已应用的更新标记。
     *
     * @param ids 已写入新版本的订阅 ID
     * @author Joker.X
     */
    private fun clearAppliedUpdates(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        val remain = _updatableVersions.value - ids.toSet()
        _updatableVersions.value = remain
        RuleSubsUpdateState.update(remain.keys)
    }

    /**
     * 提供订阅列表查询。
     *
     * @return 订阅列表 Flow，包含启用状态
     * @author Joker.X
     */
    override fun requestDbData(): Flow<List<RuleSubsViewEntry>> = repository.observeSubsEntries()

    /** 规则运行时状态，包含服务开关与当前执行通道。 */
    val runtime: StateFlow<RuleRuntimeStatus> = RuleRuntimeStatusSource.status

    /**
     * 规则服务启停按钮点击。
     *
     * 服务运行中直接关闭；未运行则先按当前执行模式校验所需能力，就绪时直接开启，
     * 缺失时弹出统一权限弹层引导补齐后再开启。
     *
     * @author Joker.X
     */
    fun onServiceFabClick() {
        if (RuleSettingsState.storeFlow.value.enableAutomator) {
            RuleSettingsState.updateEnableAutomator(false)
            return
        }
        val mode = rulePermissionMode(RuleSettingsState.storeFlow.value.useAutomation)
        PermissionGate.ensure(mode) { granted ->
            val current = RuleSettingsState.storeFlow.value
            if (granted && mode == rulePermissionMode(current.useAutomation) && CapabilityState.isReady(mode)) {
                RuleSettingsState.updateEnableAutomator(true)
            }
        }
    }

    /** 复检已选模式的权限。授权期间主动关闭或切换模式时不启动原通道。 */
    fun onReconnect() {
        val settings = RuleSettingsState.storeFlow.value
        if (!settings.enableAutomator) return
        val mode = rulePermissionMode(settings.useAutomation)
        PermissionGate.ensure(mode) { granted ->
            val current = RuleSettingsState.storeFlow.value
            if (granted && current.enableAutomator && current.useAutomation &&
                mode == rulePermissionMode(true) && CapabilityState.isReady(mode)
            ) {
                // 无障碍由系统绑定，高级模式可主动重试被其他服务占用的 UiAutomation。
                viewModelScope.launch(Dispatchers.IO) { AutomationService.tryConnect() }
            }
        }
    }

    /**
     * 切换订阅启用状态。
     *
     * 订阅只有启用后其规则才会参与匹配。
     *
     * @param subscriptionId 订阅 ID
     * @param enable 是否启用
     * @author Joker.X
     */
    fun onToggleEnable(subscriptionId: Long, enable: Boolean) {
        viewModelScope.launch {
            repository.updateEnable(subscriptionId, enable)
        }
    }

    /**
     * 打开订阅详情页面。
     *
     * @param subscriptionId 订阅 ID
     * @author Joker.X
     */
    fun onOpenSubsDetail(subscriptionId: Long) {
        RuleNavigator.toRuleSubsDetail(subscriptionId)
    }

    /**
     * 打开新建订阅页面。
     *
     * 新建与查看/编辑共用订阅详情页面，仅以订阅 ID 是否为空区分形态。
     *
     * @author Joker.X
     */
    fun onCreateSubs() {
        // 新建订阅需要写入正文，直接进入编辑模式，详情页不再承担新建入口。
        RuleNavigator.toRuleEditor()
    }

    /**
     * 进入订阅编辑模式。
     *
     * 订阅正文的改写统一由编辑模式承担，详情页只用于查看。
     *
     * @param subscriptionId 订阅 ID
     * @author Joker.X
     */
    fun onEditSubs(subscriptionId: Long) {
        RuleNavigator.toRuleEditor(subscriptionId)
    }

    /**
     * 分享订阅。
     *
     * 弹层提供分享到市场与导出文件两个动作：分享到市场把订阅正文交给市场发布页面，
     * 导出把正文写入系统下载目录。
     *
     * @param subscriptionId 订阅 ID
     * @author Joker.X
     */
    fun onShareSubs(subscriptionId: Long) {
        viewModelScope.launch {
            val subscription = repository.getSubscription(subscriptionId)
            if (subscription == null) {
                AppSnackbar.show(CoreRes.string.market_share_source_missing)
                return@launch
            }
            // 市场来源标识决定分享时是发布新方案还是更新已发布方案。
            val planId = MarketPublishSource.rulePlanId(subscription)
            val authorUserId = resolveAuthorUserId(planId)
            // 已发布且作者不是本人时禁用分享入口，避免重复发布他人的方案。
            val shareEnabled = planId == null ||
                authorUserId == null ||
                authorUserId == userState.userId.value
            MarketShareSheet.show(
                mode = MarketMode.RULE,
                shareEnabled = shareEnabled,
                shareDisabledSummary = if (shareEnabled) {
                    null
                } else {
                    AppSnackbar.resolveString(CoreRes.string.market_share_not_author)
                },
                onShareToMarket = {
                    val content = MarketShareContent.ruleContent(subscription)
                    if (planId != null) {
                        viewModelScope.launch {
                            // 弹层收起动画与确认对话框共用窗口切换，延迟到弹层收起后再展示，避免对话框被一并关闭。
                            delay(SHARE_SHEET_DISMISS_DELAY_MS)
                            AppDialogState.confirm(
                            title = AppDialogState.resolveString(
                                CoreRes.string.market_update_confirm_title,
                            ),
                            summary = AppDialogState.resolveString(
                                CoreRes.string.market_update_confirm_text,
                                subscription.name,
                            ),
                            confirmText = AppDialogState.resolveString(
                                CoreRes.string.market_update_confirm_action,
                            ),
                            cancelText = AppDialogState.resolveString(
                                CoreRes.string.rule_editor_cancel,
                            ),
                            onConfirm = {
                                viewModelScope.launch {
                                    submitRuleUpdate(planId, content, subscription.name)
                                }
                                },
                            )
                        }
                    } else {
                        MarketShareState.prepare(
                            MarketShareState.Draft(
                                mode = MarketMode.RULE,
                                name = subscription.name,
                                content = content,
                                summary = AppSnackbar.resolveString(
                                    RuleRes.string.market_summary_subs,
                                    subscription.globalGroups.size,
                                    subscription.apps.size,
                                    subscription.rulesSize,
                                ),
                            ),
                        )
                        MarketNavigator.toPublish(MarketMode.RULE)
                    }
                },
                onExport = { exportSubscription(subscription) },
            )
        }
    }

    /**
     * 导出订阅正文到系统下载目录。
     *
     * @param subscription 订阅正文
     * @author Joker.X
     */
    private fun exportSubscription(subscription: RawSubscription) {
        viewModelScope.launch {
            val exported = fileExporter.export(
                fileName = "${subscription.name}.json5",
                content = MarketShareContent.ruleContent(subscription),
            )
            AppSnackbar.show(
                if (exported) CoreRes.string.market_export_success else CoreRes.string.market_export_failed,
            )
        }
    }

    /**
     * 检查并应用单个订阅的更新。
     *
     * 发现新版本时先确认再覆盖本地正文；未启用或未开启更新的订阅无法检查。
     *
     * @param subscriptionId 订阅 ID
     * @author Joker.X
     */
    fun onUpdateSubs(subscriptionId: Long) {
        val name = subsName(subscriptionId)
        viewModelScope.launch {
            when (val result = updateChecker.checkOne(subscriptionId)) {
                null -> AppSnackbar.show(RuleRes.string.rule_subs_update_disabled)

                is SubsUpdateResult.Skipped -> AppSnackbar.show(
                    AppSnackbar.resolveString(RuleRes.string.rule_subs_update_skipped_one, name),
                )

                is SubsUpdateResult.Failed -> AppSnackbar.show(
                    AppSnackbar.resolveString(RuleRes.string.rule_subs_update_failed_one, name),
                )

                is SubsUpdateResult.UpToDate -> AppSnackbar.show(
                    AppSnackbar.resolveString(RuleRes.string.rule_subs_update_uptodate_one, result.name),
                )

                is SubsUpdateResult.Available -> AppDialogState.confirm(
                    title = AppDialogState.resolveString(RuleRes.string.rule_subs_update_title),
                    summary = AppDialogState.resolveString(
                        RuleRes.string.rule_subs_update_one_text,
                        result.name,
                        result.toVersion,
                        result.fromVersion,
                    ),
                    confirmText = AppDialogState.resolveString(RuleRes.string.rule_subs_update_apply),
                    cancelText = AppDialogState.resolveString(CoreRes.string.rule_editor_cancel),
                    onConfirm = { viewModelScope.launch { applyUpdate(result) } },
                )
            }
        }
    }

    /**
     * 删除订阅。
     *
     * @param subscriptionId 订阅 ID
     * @author Joker.X
     */
    fun onDeleteSubs(subscriptionId: Long) {
        val name = subsName(subscriptionId)
        AppDialogState.confirm(
            title = AppDialogState.resolveString(RuleRes.string.rule_subs_delete_title),
            summary = AppDialogState.resolveString(RuleRes.string.rule_subs_delete_text) + "\n\n" + name,
            confirmText = AppDialogState.resolveString(RuleRes.string.rule_subs_action_delete),
            cancelText = AppDialogState.resolveString(CoreRes.string.rule_editor_cancel),
            onConfirm = {
                viewModelScope.launch {
                    repository.delete(subscriptionId)
                    AppSnackbar.show(
                        AppSnackbar.resolveString(RuleRes.string.rule_subs_delete_done, name),
                    )
                }
            },
        )
    }

    /**
     * 写入远程订阅内容。
     *
     * @param result 检查结果，必须为新版本可用
     * @author Joker.X
     */
    private suspend fun applyUpdate(result: SubsUpdateResult.Available) {
        if (updateChecker.apply(result.subscriptionId, result.remote)) {
            clearAppliedUpdates(listOf(result.subscriptionId))
            AppSnackbar.show(AppSnackbar.resolveString(RuleRes.string.rule_subs_update_applied, result.name))
        } else {
            AppSnackbar.show(RuleRes.string.rule_subs_import_fail_save)
        }
    }

    /**
     * 查询市场方案的作者用户 ID。
     *
     * 查询失败时返回空，调用方按「无法判定作者」处理，不阻断分享入口。
     *
     * @param planId 市场方案 ID
     * @return 作者用户 ID，无法判定时为空
     * @author Joker.X
     */
    private suspend fun resolveAuthorUserId(planId: Long?): Long? {
        if (planId == null) return null
        val response = runCatching { marketRepository.ruleInfo(planId).first() }.getOrNull()
        val plan = response?.takeIf { it.isSucceeded }?.data ?: return null
        return plan.authorUserId.takeIf { it > 0 }
    }

    /**
     * 提交规则方案更新。
     *
     * 版本号与审核状态由服务端维护，本地只提交当前正文。
     *
     * @param planId 市场方案 ID
     * @param content 方案正文
     * @param name 方案名称，仅用于结果提示
     * @author Joker.X
     */
    private suspend fun submitRuleUpdate(planId: Long, content: String, name: String) {
        val response = runCatching {
            marketRepository.updateRule(MarketUpdateRequest(id = planId, content = content)).first()
        }.getOrNull()
        if (response?.isSucceeded == true) {
            AppSnackbar.show(AppSnackbar.resolveString(CoreRes.string.market_update_submitted, name))
        } else {
            val message = response?.message?.takeIf { it.isNotBlank() }
            if (message.isNullOrBlank()) {
                AppSnackbar.show(CoreRes.string.market_update_failed)
            } else {
                AppSnackbar.show(message)
            }
        }
    }

    /**
     * 读取订阅名称。
     *
     * 正文读取失败时退回订阅标识，保证提示仍然指向具体订阅。
     *
     * @param subscriptionId 订阅 ID
     * @return 订阅名称
     * @author Joker.X
     */
    private fun subsName(subscriptionId: Long): String = listData.value
        .firstOrNull { it.subsItem.id == subscriptionId }
        ?.subscription
        ?.name
        ?: subscriptionId.toString()

    /**
     * 触发订阅文件导入。
     *
     * 文件选择器由页面发起，选中的文件地址回到这里解析并持久化，结果通过全局提示反馈。
     *
     * @param uri 文件选择器返回的文件地址，为空表示用户取消选择
     * @author Joker.X
     */
    fun onImportSubs(uri: Uri?) {
        // 导入实现在进程级订阅状态中，顶栏与本页共用同一份。
        RuleSubscriptionState.importFromUri(uri)
    }


}