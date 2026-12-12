package com.joker.defthand.feature.rule.api.state

import android.net.Uri
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.feature.rule.api.repository.SubscriptionImportResult
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.rule.api.repository.SubscriptionRepository
import com.joker.defthand.feature.rule.api.database.RuleSubsConfigSnapshot
import com.joker.defthand.feature.rule.api.model.RuleSummary
import com.joker.defthand.feature.rule.api.model.RuleSummaryBuilder
import com.joker.defthand.feature.rule.api.model.launcherAppIdFlow
import com.joker.defthand.feature.rule.api.model.RuleUsedSubsEntry
import com.joker.defthand.core.foundation.scope.appScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import com.joker.defthand.feature.rule.api.model.RuleSubsEntry
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 规则订阅状态。
 *
 * 规则引擎在无障碍事件回调中需要同步读取「当前生效的全部规则」，因此把订阅正文、
 * 用户配置与应用列表聚合成单个进程级 [ruleSummaryFlow]，由 Hilt 提供的数据层驱动。
 *
 * @author Joker.X
 */
object RuleSubscriptionState {

    private val _ruleSummaryFlow = MutableStateFlow(RuleSummary())

    /** 当前生效的规则汇总。 */
    val ruleSummaryFlow: StateFlow<RuleSummary> = _ruleSummaryFlow

    /** 订阅仓库，[initialize] 时注入，供导入订阅等写操作使用。 */
    private lateinit var subscriptionRepository: SubscriptionRepository

    private var initialized = false

    /**
     * 初始化订阅汇总数据流。
     *
     * @param subscriptionRepository 订阅仓库
     * @param configFlow 订阅配置快照数据流
     * @author Joker.X
     */
    fun initialize(
        subscriptionRepository: SubscriptionRepository,
        configFlow: Flow<RuleSubsConfigSnapshot>,
    ) {
        this.subscriptionRepository = subscriptionRepository
        if (initialized) return
        initialized = true
        appScope.launch {
            combine(
                subscriptionRepository.observeSubsEntries(),
                AppInfoRepository.appInfoMapFlow,
                configFlow,
                launcherAppIdFlow,
            ) { entries, appInfoCache, configs, launcherAppId ->
                RuleSummaryBuilder.build(
                    subscriptions = buildUsedSubsEntries(configs.subsItems, entries),
                    appInfoById = appInfoCache,
                    appConfigs = configs.appConfigs,
                    groupConfigs = configs.appGroupConfigs + configs.globalGroupConfigs,
                    categoryConfigs = configs.categoryConfigs,
                    launcherAppId = launcherAppId,
                )
            }.flowOn(Dispatchers.Default).collect { _ruleSummaryFlow.value = it }
        }
    }

    /**
     * 从文件地址导入订阅。
     *
     * 导入属于跨页面共用的写操作：规则模式顶栏的导入入口与订阅列表页共用同一实现，
     * 结果通过全局提示反馈。
     *
     * @param uri 文件选择器返回的文件地址，为空表示用户取消选择
     * @author Joker.X
     */
    fun importFromUri(uri: Uri?) {
        if (uri == null) return
        appScope.launch {
            when (val result = subscriptionRepository.importFromUri(uri)) {
                is SubscriptionImportResult.Success -> {
                    val resId = when (result.kind) {
                        SubscriptionImportResult.Kind.Added -> RuleRes.string.rule_subs_import_success
                        SubscriptionImportResult.Kind.Updated -> RuleRes.string.rule_subs_import_updated
                    }
                    AppSnackbar.show(AppSnackbar.resolveString(resId, result.subscription.name))
                }

                is SubscriptionImportResult.Failure -> {
                    val resId = when (result.reason) {
                        SubscriptionImportResult.FailureReason.ReadFile ->
                            RuleRes.string.rule_subs_import_fail_read

                        SubscriptionImportResult.FailureReason.EmptyFile ->
                            RuleRes.string.rule_subs_import_fail_empty

                        SubscriptionImportResult.FailureReason.Parse ->
                            RuleRes.string.rule_subs_import_fail_parse

                        SubscriptionImportResult.FailureReason.Save ->
                            RuleRes.string.rule_subs_import_fail_save
                    }
                    AppSnackbar.show(resId)
                }
            }
        }
    }

    /**
     * 筛选出启用且包含规则的订阅。
     *
     * @param items 订阅索引列表
     * @param entries 订阅组合项列表
     * @return 参与匹配的订阅列表
     * @author Joker.X
     */
    private fun buildUsedSubsEntries(
        items: List<com.joker.defthand.feature.rule.api.database.entity.RuleSubsItemEntity>,
        entries: List<com.joker.defthand.feature.rule.api.model.RuleSubsEntry>,
    ): List<RuleUsedSubsEntry> {
        val entryMap = entries.associateBy { it.subsItem.id }
        return items.mapNotNull { item ->
            val subscription = entryMap[item.id]?.subscription ?: return@mapNotNull null
            if (!item.enable || !subscription.hasRule) return@mapNotNull null
            RuleUsedSubsEntry(item, subscription)
        }
    }
}