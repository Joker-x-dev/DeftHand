package com.joker.defthand.core.model.request

import kotlinx.serialization.Serializable

/**
 * 更新已发布方案的请求体。
 *
 * 只提交正文：方案 ID 定位目标方案，名称、简介、分类与版本号沿用服务端记录，
 * 更新后版本号由服务端自增并重新进入审核流程。
 *
 * @param id 已发布方案 ID
 * @param content 方案正文，规则方案为 JSON5，录制方案为 JSON
 * @author Joker.X
 */
@Serializable
data class MarketUpdateRequest(
    val id: Long,
    val content: String,
)
