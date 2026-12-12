package com.joker.defthand.feature.rule.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.state.BaseDbListUiState
import com.joker.defthand.core.base.state.DbListStateHolder
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.rule.api.repository.RuleConfigRepository
import com.joker.defthand.feature.rule.api.repository.SubscriptionRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * 订阅全局规则标签页 ViewModel
 *
 * 负责读取与写入全局规则组的启用配置。全局规则组对所有应用生效，
 * 其单个应用例外在规则组详情内维护。
 *
 * @param navKey 导航参数
 * @param configRepository 规则组用户配置仓库
 * @param subscriptionRepository 订阅仓库，用于计算标签页缺省状态
 * @author Joker.X
 */
@HiltViewModel(assistedFactory = RuleSubsGlobalTabViewModel.Factory::class)
class RuleSubsGlobalTabViewModel @AssistedInject constructor(
    @Assisted private val subscriptionId: Long?,
    private val configRepository: RuleConfigRepository,
    private val subscriptionRepository: SubscriptionRepository,
) : BaseViewModel() {

    /** 全局规则组启用配置可变状态源。 */
    private val _globalGroupConfigs = MutableStateFlow<Map<Int, Boolean?>>(emptyMap())

    /** 规则组键到用户设置值的映射，null 表示未配置。 */
    val globalGroupConfigs: StateFlow<Map<Int, Boolean?>> = _globalGroupConfigs.asStateFlow()

    /** 列表缺省状态时序，与 ViewModel 同生命周期，返回页面不会重复进入加载态。 */
    private val listStateHolder = DbListStateHolder(viewModelScope)

    /** 列表缺省状态：首次加载保证最短加载时长，之后按是否有可见规则组切换成功或空数据。 */
    val listState: StateFlow<BaseDbListUiState> = listStateHolder.state

    init {
        listStateHolder.bind(
            subscriptionRepository.observeSubsEntries().map { entries ->
                val subscription = entries.firstOrNull { it.subsItem.id == subscriptionId }?.subscription
                (subscription != null) to (subscription?.globalGroups?.isNotEmpty() == true)
            },
        )
        observeConfigs()
    }

    /**
     * 观察用户配置变化。
     *
     * @author Joker.X
     */
    private fun observeConfigs() {
        val id = subscriptionId ?: return
        viewModelScope.launch {
            configRepository.observeGlobalGroupConfigs(id).collect { configs ->
                _globalGroupConfigs.value = configs
            }
        }
    }

    /**
     * 切换全局规则组启用状态。
     *
     * @param groupKey 规则组键
     * @param enable 是否启用
     * @author Joker.X
     */
    fun onToggleGlobalGroup(groupKey: Int, enable: Boolean) {
        val id = subscriptionId ?: return
        viewModelScope.launch {
            configRepository.setGlobalGroupEnabled(id, groupKey, enable)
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
         * @param subscriptionId 订阅 ID
         * @return ViewModel 实例
         * @author Joker.X
         */
        fun create(subscriptionId: Long?): RuleSubsGlobalTabViewModel
    }
}
