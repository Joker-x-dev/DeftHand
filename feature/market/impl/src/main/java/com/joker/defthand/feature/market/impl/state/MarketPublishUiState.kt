package com.joker.defthand.feature.market.impl.state

import com.joker.defthand.core.model.request.MarketPublishRequest
import com.joker.defthand.feature.market.api.R as MarketRes
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.market.api.state.MarketShareState

/** 发布来源阶段，分类字典独立加载。 */
sealed interface MarketPublishUiState {
    /** 分享入口已提供方案。 */
    data object Success : MarketPublishUiState

    /** 来源已失效，禁止提交。 */
    data object Missing : MarketPublishUiState
}

/**
 * 分享到市场页面的表单数据。
 *
 * @param mode 方案类型
 * @param name 方案名称
 * @param description 方案简介
 * @param category 已选择的分类文本，为空表示未选择
 * @param summary 方案规模摘要，只读展示
 * @author Joker.X
 */
data class MarketPublishFormData(
    val mode: MarketMode = MarketMode.RULE,
    val name: String = "",
    val description: String = "",
    val category: String? = null,
    val summary: String = "",
)

/** 发布字段按正文顺序排列。 */
enum class MarketPublishField {
    /** 方案名称。 */
    Name,
    /** 方案简介。 */
    Description,
}

/**
 * @param draft 当前发布草稿
 * @return 按展示顺序收集的全部必填错误
 */
internal fun validatePublish(draft: MarketPublishFormData): Map<MarketPublishField, Int> = buildMap {
    if (draft.name.isBlank()) put(MarketPublishField.Name, MarketRes.string.market_publish_name_required)
    if (draft.description.isBlank()) {
        put(MarketPublishField.Description, MarketRes.string.api_market_publish_description_required)
    }
}

/**
 * 仅规则方案上传规模摘要，录制方案由服务端统计。
 * @param source 分享入口提供的只读正文
 * @return 提交审核请求
 */
internal fun MarketPublishFormData.toRequest(source: MarketShareState.Draft) = MarketPublishRequest(
    name = name.trim(),
    description = description.trim(),
    category = category,
    summary = source.summary.takeIf { source.mode == MarketMode.RULE && it.isNotBlank() },
    content = source.content,
)
