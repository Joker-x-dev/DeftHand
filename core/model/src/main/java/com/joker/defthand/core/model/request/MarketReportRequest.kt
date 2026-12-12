package com.joker.defthand.core.model.request

import kotlinx.serialization.Serializable

/**
 * 举报方案请求体。
 *
 * @param mode 方案类型值：0 规则、1 录制
 * @param planId 方案 ID
 * @param reason 举报原因，与服务端约定：0 违规内容、1 侵权、2 无法使用、3 重复方案、4 其他
 * @param content 补充说明
 * @author Joker.X
 */
@Serializable
data class MarketReportRequest(
    val mode: Int,
    val planId: Long,
    val reason: Int,
    val content: String? = null,
)
