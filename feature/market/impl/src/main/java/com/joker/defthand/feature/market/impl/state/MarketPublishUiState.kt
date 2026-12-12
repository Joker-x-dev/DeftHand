package com.joker.defthand.feature.market.impl.state

import com.joker.defthand.core.model.entity.DictItem
import com.joker.defthand.feature.market.api.model.MarketMode

/**
 * 分享到市场页面阶段状态。
 *
 * @author Joker.X
 */
sealed interface MarketPublishUiState {

    /** 加载中，正在读取分类字典。 */
    data object Loading : MarketPublishUiState

    /** 加载中完成，表单可交互。 */
    data object Success : MarketPublishUiState

    /** 请求失败。 */
    data class Error(val message: String) : MarketPublishUiState
}

/**
 * 分享到市场页面的表单数据。
 *
 * @param mode 方案类型
 * @param name 方案名称
 * @param description 方案简介
 * @param category 已选择的分类文本，为空表示未选择
 * @param categories 可选分类，来自服务端字典
 * @param summary 方案规模摘要，只读展示
 * @author Joker.X
 */
data class MarketPublishFormData(
    val mode: MarketMode = MarketMode.RULE,
    val name: String = "",
    val description: String = "",
    val category: String? = null,
    val categories: List<DictItem> = emptyList(),
    val summary: String = "",
)
