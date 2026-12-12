package com.joker.defthand.feature.ai.api.model

import kotlinx.serialization.Serializable

/**
 * OpenAI 兼容接口的模型列表响应。
 *
 * 对应 `/v1/models` 返回的 `{"object":"list","data":[...]}`，本应用只取 `data[].id`。
 * 属第三方端点线格式，不套本应用的统一响应信封。
 *
 * @param data 模型条目列表
 * @author Joker.X
 */
@Serializable
data class CloudModelCatalog(
    val data: List<CloudModelEntry> = emptyList(),
)

/**
 * OpenAI 兼容接口的单个模型条目。
 *
 * @param id 模型标识
 * @author Joker.X
 */
@Serializable
data class CloudModelEntry(
    val id: String = "",
)
