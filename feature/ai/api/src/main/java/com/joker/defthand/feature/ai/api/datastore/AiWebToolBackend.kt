package com.joker.defthand.feature.ai.api.datastore

import kotlinx.serialization.Serializable

/**
 * 网页搜索服务实现。
 *
 * 只列出现有运行时真正实现的取值：内置免配置搜索。搜索页为 DuckDuckGo 的 HTML 结果页，
 * 由运行时直接请求并解析标题、链接与摘要；不提供自定义接口配置，也不要求任何凭据。
 *
 * @author Joker.X
 */
@Serializable
enum class AiWebSearchBackend {

    /** 内置免配置搜索，解析 DuckDuckGo HTML 结果页。 */
    DUCKDUCKGO_HTML,
}
