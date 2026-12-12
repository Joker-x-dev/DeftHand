package com.joker.defthand.feature.market.impl.state

import androidx.annotation.StringRes
import com.joker.defthand.feature.market.api.R
import com.joker.defthand.feature.market.api.model.MarketMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.joker.defthand.feature.market.api.R as MarketRes

/**
 * 方案市场子标签。
 *
 * 规则标签在前：枚举序号与 [MarketMode] 的类型值一一对应，
 * 导航入参可以直接作为子标签序号使用。
 *
 * @param mode 该标签对应的方案类型
 * @param titleResId 标签栏文案资源
 * @author Joker.X
 */
enum class MarketTab(
    val mode: MarketMode,
    @param:StringRes val titleResId: Int,
) {
    /** 规则方案标签。 */
    RULE(MarketMode.RULE, MarketRes.string.market_tab_rule),

    /** 录制方案标签。 */
    RECORD(MarketMode.RECORD, MarketRes.string.market_tab_record),
}

/**
 * 方案市场当前选中子标签。
 *
 * 状态独立于单次页面组合，从市场页切到其它页面再返回时仍保留上次选择。
 *
 * @author Joker.X
 */
object MarketTabState {

    private val _selectedTab = MutableStateFlow(MarketTab.RULE)

    /** 当前选中的市场子标签。 */
    val selectedTab: StateFlow<MarketTab> = _selectedTab.asStateFlow()

    /**
     * 选中一个子标签。
     *
     * @param tab 目标子标签
     * @author Joker.X
     */
    fun select(tab: MarketTab) {
        _selectedTab.value = tab
    }
}