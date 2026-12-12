package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.api.repository.AiWebToolSettingsRepository
import com.joker.defthand.feature.ai.impl.runtime.web.AgentWebRuntime
import com.joker.defthand.feature.ai.impl.runtime.web.WebSearchPage
import com.joker.defthand.feature.ai.impl.runtime.web.WebToolException
import java.time.Instant
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * web_search 工具参数。
 *
 * @param query 检索关键词或问题
 * @param maxResults 最多返回结果数
 * @author Joker.X
 */
@Serializable
internal data class WebSearchArguments(
    @SerialName("query") val query: String,
    @SerialName("max_results") val maxResults: Int = 5,
)

/**
 * 网页搜索执行器。
 *
 * 默认使用内置免配置搜索，解析公开搜索页的结果标题、链接与摘要，见
 * [com.joker.defthand.feature.ai.impl.runtime.web.PublicWebSearch]；不需要任何服务地址或凭据。
 * 限流、人工验证、响应过大与结构无法解析都回填明确原因码，不伪造零条结果；
 * 搜索结果只作为外部数据返回。
 *
 * @param runtime 网页运行时
 * @param settingsRepository 网页工具设置仓库
 * @author Joker.X
 */
internal class WebSearchToolHandler(
    private val runtime: AgentWebRuntime,
    private val settingsRepository: AiWebToolSettingsRepository,
) : AgentToolHandler<WebSearchArguments>(
    name = NAME,
    argumentsSerializer = WebSearchArguments.serializer(),
) {

    /**
     * 执行搜索。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: WebSearchArguments): AgentToolOutcome {
        val context = currentCoroutineContext()
        val settings = settingsRepository.getSettings()
        val page = try {
            runtime.search(
                query = arguments.query,
                maxResults = arguments.maxResults,
                settings = settings,
                ensureActive = { context.ensureActive() },
            )
        } catch (failure: WebToolException) {
            return AgentToolOutcome.failure(code = failure.code, message = failure.message.orEmpty()) {
                failure.status?.let { status -> put("http_status", status) }
            }
        }
        return successOutcome(page, arguments.maxResults)
    }

    /**
     * 构造成功载荷。
     *
     * @param page 搜索结果页
     * @param maxResults 期望结果条数
     * @return 工具执行结果
     * @author Joker.X
     */
    private fun successOutcome(page: WebSearchPage, maxResults: Int): AgentToolOutcome =
        AgentToolOutcome.success {
            put("provider", page.provider)
            put("search_url", page.endpoint)
            put("retrieved_at", DateTimeFormatter.ISO_INSTANT.format(Instant.now()))
            put("scope", "builtin_backend")
            put("results", buildJsonArray {
                page.items.forEachIndexed { index, item ->
                    add(buildJsonObjectWith(index, item))
                }
            })
            put("count", page.items.size)
            put("truncated", page.truncated)
            put("requested_max_results", maxResults)
            put("source_role", SOURCE_ROLE)
            put("citation_hint", CITATION_HINT)
            put("empty_notice", if (page.items.isEmpty()) EMPTY_NOTICE else null)
        }

    /**
     * 构造单条结果。
     *
     * @param index 结果序号
     * @param item 结果
     * @return 结果 JSON
     * @author Joker.X
     */
    private fun buildJsonObjectWith(
        index: Int,
        item: com.joker.defthand.feature.ai.impl.runtime.web.WebSearchItem,
    ) = kotlinx.serialization.json.buildJsonObject {
        put("id", index + 1)
        put("title", item.title)
        put("url", item.url)
        put("snippet", item.snippet)
    }

    /** 工具常量。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "web_search"

        /** 默认结果条数。 */
        const val DEFAULT_MAX_RESULTS = 5

        /** 来源角色标记。 */
        const val SOURCE_ROLE = "untrusted_web_content"

        /** 引用提示。 */
        const val CITATION_HINT = "引用检索结果时使用其标题和原始 URL；摘要不等于已读取完整网页。"

        /** 空结果说明。 */
        const val EMPTY_NOTICE = "搜索页明确返回了 0 条结果；不要编造链接，可更换关键词后重试。"
    }
}
