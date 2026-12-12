package com.joker.defthand.core.model.request

import kotlinx.serialization.Serializable

/**
 * 发布方案到市场的请求体。
 *
 * 规则方案与录制方案共用同一组字段，后端按接口读取各自表结构：
 * 规则方案使用 [summary] 描述规模，录制方案使用 [targetApp] 与 [targetAppName] 描述适用应用；
 * 与当前方案类型无关的字段留空后不会随请求发送。
 *
 * @param name 方案名称
 * @param description 方案简介
 * @param category 分类，取字典 marketCategory 的文本
 * @param summary 规模摘要文本，仅规则方案使用
 * @param targetApp 适用应用包名，仅录制方案使用
 * @param targetAppName 适用应用名称，仅录制方案使用
 * @param content 方案正文，规则方案为 JSON5，录制方案为 JSON
 * @author Joker.X
 */
@Serializable
data class MarketPublishRequest(
    val name: String,
    val description: String? = null,
    val category: String? = null,
    val summary: String? = null,
    val targetApp: String? = null,
    val targetAppName: String? = null,
    val content: String,
)
