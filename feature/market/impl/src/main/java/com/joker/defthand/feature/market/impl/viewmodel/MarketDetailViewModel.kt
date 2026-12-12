package com.joker.defthand.feature.market.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.feature.market.api.R
import com.joker.defthand.core.base.state.BaseNetWorkUiState
import com.joker.defthand.core.base.viewmodel.BaseNetWorkViewModel
import com.joker.defthand.feature.market.api.repository.MarketRepository
import com.joker.defthand.feature.rule.api.repository.SubscriptionImportResult
import com.joker.defthand.feature.rule.api.repository.SubscriptionRepository
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.market.api.model.MarketPlan
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.record.api.model.RecordMacroSource
import com.joker.defthand.feature.record.api.model.RecordPlanContent
import com.joker.defthand.feature.rule.api.model.SubscriptionJson5
import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.model.request.MarketReportRequest
import com.joker.defthand.feature.market.api.navigation.MarketRoutes
import com.joker.defthand.core.state.AppDialogAction
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.record.api.state.RecordMacroState
import com.joker.defthand.feature.market.api.util.MarketSubscriptionSource
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes
import com.joker.defthand.feature.market.api.R as MarketRes

/**
 * 方案详情 ViewModel。
 *
 * 路由携带方案类型与方案 ID，按类型读取对应表的详情；详情不包含正文，
 * 导入时再单独下载正文并写入本地订阅或宏。
 *
 * @param navKey 导航参数，携带方案类型与方案 ID
 * @param marketRepository 方案市场仓库
 * @param subscriptionRepository 规则订阅仓库
 * @param favoriteToggler 方案收藏切换器
 * @author Joker.X
 */
@HiltViewModel(assistedFactory = MarketDetailViewModel.Factory::class)
class MarketDetailViewModel @AssistedInject constructor(
    @Assisted private val navKey: MarketRoutes.MarketDetail,
    private val marketRepository: MarketRepository,
    private val subscriptionRepository: SubscriptionRepository,
    private val favoriteToggler: MarketFavoriteToggler,
) : BaseNetWorkViewModel<MarketPlan>() {

    /** 当前方案类型。 */
    val mode: MarketMode = MarketMode.fromValue(navKey.mode)

    private val _importing = MutableStateFlow(false)

    /** 是否正在导入方案正文。 */
    val importing: StateFlow<Boolean> = _importing.asStateFlow()

    init {
        executeRequest()
    }

    override fun requestApiFlow(): Flow<NetworkResponse<MarketPlan>> =
        if (mode == MarketMode.RECORD) {
            marketRepository.recordInfo(navKey.id)
        } else {
            marketRepository.ruleInfo(navKey.id)
        }

    /**
     * 导入方案到本地。
     *
     * 规则方案写入订阅列表，录制方案写入宏列表；两者都以下载正文触发服务端下载计数。
     *
     * @author Joker.X
     */
    fun onImport() {
        val plan = (uiState.value as? BaseNetWorkUiState.Success)?.data ?: return
        if (_importing.value) return
        _importing.value = true
        viewModelScope.launch {
            try {
                if (mode == MarketMode.RECORD) {
                    importRecord(plan)
                } else {
                    importRule(plan)
                }
            } catch (e: Exception) {
                AppSnackbar.show(e.message ?: AppSnackbar.resolveString(MarketRes.string.market_download_failed))
            } finally {
                _importing.value = false
            }
        }
    }

    /**
     * 下载并导入规则方案。
     *
     * @param plan 方案数据
     * @author Joker.X
     */
    private suspend fun importRule(plan: MarketPlan) {
        val content = marketRepository.ruleRaw(plan.id).first()
        val subscription = SubscriptionJson5.decode(content)
        // 订阅来源与版本检查都指向市场正文接口，导入后可直接复用单订阅更新链路。
        val updateUrl = MarketSubscriptionSource.updateUrl(plan.id)
        val normalized = subscription.copy(updateUrl = updateUrl, checkUpdateUrl = updateUrl)
        // 先按订阅名称检测本地是否已存在，避免静默覆盖用户已有的订阅
        val existingId = subscriptionRepository.getSubsEntries()
            .firstOrNull { it.subscription?.name == normalized.name }
            ?.subsItem
            ?.id
        if (existingId == null) {
            saveRuleSubscription(
                subscription = normalized,
                targetId = subscriptionRepository.nextLocalSubscriptionId(),
                overwrite = false,
            )
        } else {
            promptNameConflict(normalized, existingId)
        }
    }

    /**
     * 提示同名订阅的处理方式。
     *
     * 覆盖沿用已有订阅的 ID 与启用状态；另存使用新的本地 ID，两个动作互斥。
     *
     * @param subscription 待保存的订阅
     * @param existingId 同名订阅的本地 ID
     * @author Joker.X
     */
    private fun promptNameConflict(subscription: RawSubscription, existingId: Long) {
        AppDialogState.show(
            title = AppDialogState.resolveString(RuleRes.string.rule_subs_market_conflict_title),
            summary = AppDialogState.resolveString(
                RuleRes.string.rule_subs_market_conflict_summary,
                subscription.name,
            ),
            actions = listOf(
                AppDialogAction(
                    text = AppDialogState.resolveString(CoreRes.string.action_cancel),
                    onClick = { AppDialogState.hide() },
                ),
                AppDialogAction(
                    text = AppDialogState.resolveString(RuleRes.string.rule_subs_market_save_as),
                    onClick = {
                        AppDialogState.hide()
                        viewModelScope.launch {
                            saveRuleSubscription(
                                subscription = subscription,
                                targetId = subscriptionRepository.nextLocalSubscriptionId(),
                                overwrite = false,
                            )
                        }
                    },
                ),
                AppDialogAction(
                    text = AppDialogState.resolveString(RuleRes.string.rule_subs_market_overwrite),
                    isPrimary = true,
                    onClick = {
                        AppDialogState.hide()
                        viewModelScope.launch {
                            saveRuleSubscription(
                                subscription = subscription,
                                targetId = existingId,
                                overwrite = true,
                            )
                        }
                    },
                ),
            ),
        )
    }

    /**
     * 把下载的订阅写入本地存储。
     *
     * 新订阅使用新的本地 ID 并直接启用；覆盖已有订阅时沿用原 ID 与启用状态。
     *
     * @param subscription 待保存的订阅
     * @param targetId 目标本地订阅 ID
     * @param overwrite 是否为覆盖已有订阅
     * @author Joker.X
     */
    private suspend fun saveRuleSubscription(
        subscription: RawSubscription,
        targetId: Long,
        overwrite: Boolean,
    ) {
        when (val result = subscriptionRepository.updateSubscription(subscription.copy(id = targetId))) {
            is SubscriptionImportResult.Success -> {
                if (!overwrite) {
                    subscriptionRepository.updateEnable(targetId, true)
                }
                AppSnackbar.show(
                    AppSnackbar.resolveString(
                        if (overwrite) {
                            RuleRes.string.rule_subs_market_updated
                        } else {
                            RuleRes.string.rule_subs_market_added
                        },
                        result.subscription.name,
                    ),
                )
            }

            is SubscriptionImportResult.Failure ->
                AppSnackbar.show(MarketRes.string.market_download_failed)
        }
    }

    /**
     * 下载并导入录制方案。
     *
     * 市场正文只包含名称与步骤，导入后以方案 ID 与版本号写入来源，
     * 同一方案重复导入会覆盖已有宏，不产生重复条目。
     *
     * @param plan 方案数据
     * @author Joker.X
     */
    private suspend fun importRecord(plan: MarketPlan) {
        val content = marketRepository.recordRaw(plan.id).first()
        val parsed = RecordPlanContent.parse(content)
        if (parsed.steps.isEmpty()) {
            AppSnackbar.show(MarketRes.string.market_download_failed)
            return
        }
        RecordMacroState.importMacro(
            name = parsed.name.ifBlank { plan.name },
            steps = parsed.steps,
            source = RecordMacroSource(
                planId = plan.id,
                version = plan.version,
                updatedAt = System.currentTimeMillis(),
            ),
        )
        AppSnackbar.show(MarketRes.string.market_download_success_record)
    }

    /**
     * 切换当前方案收藏状态。
     *
     * 详情数据先按点击结果就地更新，服务端返回后以服务端结果为准，失败时回滚到切换前的状态。
     *
     * @author Joker.X
     */
    fun onToggleFavorite() {
        val plan = (uiState.value as? BaseNetWorkUiState.Success)?.data ?: return
        viewModelScope.launch {
            favoriteToggler.toggle(mode, plan) { favorited, favoriteCount ->
                val current = (uiState.value as? BaseNetWorkUiState.Success)?.data
                if (current != null) {
                    _uiState.value = BaseNetWorkUiState.Success(
                        current.copy(favorited = favorited, favoriteCount = favoriteCount),
                    )
                }
            }
        }
    }

    /**
     * 举报方案。
     *
     * @param reason 举报原因，取值与服务端约定一致
     * @param content 补充说明
     * @author Joker.X
     */
    fun onReport(reason: Int, content: String?) {
        viewModelScope.launch {
            val response = marketRepository.report(
                MarketReportRequest(
                    mode = mode.value,
                    planId = navKey.id,
                    reason = reason,
                    content = content,
                ),
            ).first()
            if (response.isSucceeded) {
                AppSnackbar.show(MarketRes.string.market_report_success)
            } else {
                AppSnackbar.show(response.message ?: AppSnackbar.resolveString(MarketRes.string.market_report_failed))
            }
        }
    }

    /**
     * 方案详情 ViewModel 工厂。
     *
     * @author Joker.X
     */
    @AssistedFactory
    interface Factory {

        /**
         * 创建方案详情 ViewModel。
         *
         * @param navKey 导航参数
         * @return 方案详情 ViewModel
         * @author Joker.X
         */
        fun create(navKey: MarketRoutes.MarketDetail): MarketDetailViewModel
    }
}
