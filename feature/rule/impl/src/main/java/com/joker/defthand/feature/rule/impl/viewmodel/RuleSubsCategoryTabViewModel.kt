package com.joker.defthand.feature.rule.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.state.BaseDbListUiState
import com.joker.defthand.core.base.state.DbListStateHolder
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.rule.api.repository.RuleConfigRepository
import com.joker.defthand.feature.rule.api.repository.SubscriptionRepository
import com.joker.defthand.feature.rule.api.navigation.RuleNavigator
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
 * 订阅规则类别标签页 ViewModel
 *
 * 负责读取与写入类别启用配置。类别开关是批量启用规则组的主要入口：
 * 打开一个类别会同时启用该类别下所有规则组。
 *
 * @param navKey 导航参数
 * @param configRepository 规则组用户配置仓库
 * @param subscriptionRepository 订阅仓库，用于计算标签页缺省状态
 * @author Joker.X
 */
@HiltViewModel(assistedFactory = RuleSubsCategoryTabViewModel.Factory::class)
class RuleSubsCategoryTabViewModel @AssistedInject constructor(
    @Assisted private val subscriptionId: Long?,
    private val configRepository: RuleConfigRepository,
    private val subscriptionRepository: SubscriptionRepository,
) : BaseViewModel() {

    /** 类别启用配置可变状态源。 */
    private val _categoryConfigs = MutableStateFlow<Map<Int, Boolean?>>(emptyMap())

    /** 类别键到用户设置值的映射，null 表示未配置。 */
    val categoryConfigs: StateFlow<Map<Int, Boolean?>> = _categoryConfigs.asStateFlow()

    /** 列表缺省状态时序，与 ViewModel 同生命周期，返回页面不会重复进入加载态。 */
    private val listStateHolder = DbListStateHolder(viewModelScope)

    /** 列表缺省状态：首次加载保证最短加载时长，之后按是否有可见规则组切换成功或空数据。 */
    val listState: StateFlow<BaseDbListUiState> = listStateHolder.state

    init {
        listStateHolder.bind(
            subscriptionRepository.observeSubsEntries().map { entries ->
                val subscription = entries.firstOrNull { it.subsItem.id == subscriptionId }?.subscription
                (subscription != null) to (subscription?.categories?.isNotEmpty() == true)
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
            configRepository.observeCategoryConfigs(id).collect { configs ->
                _categoryConfigs.value = configs
            }
        }
    }

    /**
     * 切换类别启用状态。
     *
     * @param categoryKey 类别键
     * @param enable 是否启用
     * @author Joker.X
     */
    fun onToggleCategory(categoryKey: Int, enable: Boolean) {
        val id = subscriptionId ?: return
        viewModelScope.launch {
            configRepository.setCategoryEnabled(id, categoryKey, enable)
        }
    }

    /**
     * 打开类别下的规则组列表。
     *
     * @param categoryKey 类别键
     * @author Joker.X
     */
    fun onOpenCategory(categoryKey: Int) {
        val id = subscriptionId ?: return
        RuleNavigator.toRuleGroups(subscriptionId = id, categoryKey = categoryKey)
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
        fun create(subscriptionId: Long?): RuleSubsCategoryTabViewModel
    }
}
