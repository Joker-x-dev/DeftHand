package com.joker.defthand.feature.rule.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.rule.api.repository.SubscriptionImportResult
import com.joker.defthand.feature.rule.api.repository.SubscriptionRepository
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.core.state.AppSnackbar
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 订阅详情页面 ViewModel
 *
 * @param navKey 导航参数
 * @param repository 规则订阅仓库
 * @author Joker.X
 */
@HiltViewModel(assistedFactory = RuleSubsDetailViewModel.Factory::class)
class RuleSubsDetailViewModel @AssistedInject constructor(
    @Assisted private val navKey: RuleRoutes.RuleSubsDetail,
    private val repository: SubscriptionRepository,
) : BaseViewModel() {

    /** 订阅 ID，为空表示新建订阅。 */
    val subscriptionId: Long? = navKey.subscriptionId

    /** 当前订阅可变状态源。 */
    private val _subscription = MutableStateFlow<RawSubscription?>(null)

    /** 当前订阅数据，新建订阅时保持为空。 */
    val subscription: StateFlow<RawSubscription?> = _subscription.asStateFlow()

    init {
        loadSubscription()
    }

    /**
     * 读取订阅数据。
     *
     * 新建订阅没有订阅 ID，保持订阅数据为空并渲染空白表单。
     *
     * @author Joker.X
     */
    private fun loadSubscription() {
        val id = subscriptionId ?: return
        viewModelScope.launch {
            // 订阅正文以 Flow 读取，编辑或更新订阅后详情页与标签页自动跟随，避免停留过期数据
            repository.observeSubsEntries().collect { entries ->
                _subscription.value = entries.firstOrNull { it.subsItem.id == id }?.subscription
            }
        }
    }

    /**
     * 更新订阅信息。
     *
     * 持久化编辑后的订阅并同步本地状态；写入失败时提示用户，不改变当前展示数据。
     *
     * @param subscription 编辑后的订阅数据
     * @author Joker.X
     */
    fun onUpdateSubscription(subscription: RawSubscription) {
        viewModelScope.launch {
            when (repository.updateSubscription(subscription)) {
                is SubscriptionImportResult.Success -> _subscription.value = subscription

                is SubscriptionImportResult.Failure ->
                    AppSnackbar.show(RuleRes.string.rule_subs_detail_save_failed)
            }
        }
    }

    /**
     * Assisted Factory
     *
     * @author Joker.X
     */
    @AssistedFactory
    interface Factory {
        /**
         * 创建 ViewModel 实例
         *
         * @param navKey 导航参数
         * @return ViewModel 实例
         * @author Joker.X
         */
        fun create(navKey: RuleRoutes.RuleSubsDetail): RuleSubsDetailViewModel
    }
}
