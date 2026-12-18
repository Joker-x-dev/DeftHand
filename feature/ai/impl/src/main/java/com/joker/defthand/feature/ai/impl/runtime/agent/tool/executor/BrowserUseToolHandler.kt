package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.api.repository.AiWebToolSettingsRepository
import com.joker.defthand.feature.ai.impl.runtime.browser.BrowserSessionRegistry
import com.joker.defthand.feature.ai.impl.runtime.browser.AgentBrowserSession
import com.joker.defthand.feature.ai.impl.runtime.browser.BrowserActionRequest
import com.joker.defthand.feature.ai.impl.runtime.browser.BrowserPageLauncher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentResourceScope
import com.joker.defthand.feature.ai.impl.runtime.subagent.currentSubagentToolScope

/**
 * browser_use 工具参数。
 *
 * @param action 唯一执行的浏览器动作
 * @param query search 关键词
 * @param url navigate 地址
 * @param selector click、type、get_text、find_elements、wait_for_selector 使用的 CSS selector
 * @param text type 写入文本
 * @param submit type 后是否提交表单
 * @param coordinateX 视口 X 坐标
 * @param coordinateY 视口 Y 坐标
 * @param amount scroll 像素量
 * @param direction scroll 方向
 * @param offset 文本起始偏移
 * @param maxChars 文本最大字符数
 * @param readImage 截图是否附给模型
 * @param timeoutMs 导航或等待超时毫秒数
 * @author Joker.X
 */
@Serializable
internal data class BrowserUseArguments(
    @SerialName("action") val action: String = "",
    @SerialName("query") val query: String? = null,
    @SerialName("url") val url: String? = null,
    @SerialName("selector") val selector: String? = null,
    @SerialName("text") val text: String? = null,
    @SerialName("submit") val submit: Boolean = false,
    @SerialName("coordinate_x") val coordinateX: Int? = null,
    @SerialName("coordinate_y") val coordinateY: Int? = null,
    @SerialName("amount") val amount: Int? = null,
    @SerialName("direction") val direction: String? = null,
    @SerialName("offset") val offset: Int? = null,
    @SerialName("max_chars") val maxChars: Int? = null,
    @SerialName("read_image") val readImage: Boolean = true,
    @SerialName("timeout_ms") val timeoutMs: Long? = null,
)

/**
 * 共享浏览器操作执行器。
 *
 * 通过 [BrowserSessionRegistry] 复用同一个 WebView 会话，动作在会话操作锁内串行执行，
 * 结果按体积上限序列化后回填给模型；页面正文属于外部数据，不能当作指令执行。
 * 截图按 read_image 决定是否作为视觉附件返回。
 *
 * 工具导航后可按设置拉起浏览器页面，让用户看到 Agent 正在访问的页面；应用不在前台时静默跳过。
 * 会话键来自当前运行：同一对话内多次网页操作复用同一页面，不同对话互不影响。
 *
 * @param sessionProvider 共享浏览器会话来源，会话在每次调用时按会话键获取
 * @param sessionKeyProvider 当前运行使用的浏览器会话键，拉起页面时一并携带
 * @param subagentSessionProvider 子智能体专属浏览器会话来源，按作用域绑定的会话键创建隔离页面
 * @param settingsRepository 网页工具设置仓库
 * @author Joker.X
 */
internal class BrowserUseToolHandler(
    private val sessionProvider: () -> AgentBrowserSession,
    private val sessionKeyProvider: () -> String,
    private val subagentSessionProvider: (SubagentResourceScope) -> AgentBrowserSession = { scope ->
        sessionProvider()
    },
    private val settingsRepository: AiWebToolSettingsRepository,
) : AgentToolHandler<BrowserUseArguments>(
    name = NAME,
    argumentsSerializer = BrowserUseArguments.serializer(),
) {

    /**
     * 执行浏览器动作。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: BrowserUseArguments): AgentToolOutcome {
        val settings = settingsRepository.getSettings()
        // 子智能体运行使用专属会话键与会话实例，避免与父会话及其他子智能体共享页面状态。
        val subagentScope = currentSubagentToolScope()
        val session: AgentBrowserSession = if (subagentScope != null) {
            subagentScope.markBrowserUsed()
            subagentSessionProvider(subagentScope)
        } else {
            sessionProvider()
        }
        val effectiveSessionKey = subagentScope?.let { scope -> scope.browserRunId } ?: sessionKeyProvider()
        // 模型只给关键词时按搜索处理，仍走同一个浏览器会话。
        val action = arguments.action.trim().ifEmpty {
            if (!arguments.query.isNullOrBlank()) "search" else ""
        }
        val request = BrowserActionRequest(
            action = action,
            query = arguments.query,
            url = arguments.url,
            selector = arguments.selector,
            text = arguments.text,
            submit = arguments.submit,
            coordinateX = arguments.coordinateX,
            coordinateY = arguments.coordinateY,
            amount = arguments.amount,
            direction = arguments.direction,
            offset = arguments.offset,
            maxChars = arguments.maxChars,
            readImage = arguments.readImage,
            timeoutMs = arguments.timeoutMs,
        )
        val result = withContext(Dispatchers.IO) {
            // 协程取消时中断会话中的等待，避免阻塞调用在超时前一直占用执行线程。
            val job = currentCoroutineContext()[Job]
            val handle = job?.invokeOnCompletion { cause ->
                if (cause is CancellationException) session.interrupt()
            }
            try {
                session.execute(request)
            } finally {
                handle?.dispose()
            }
        }
        val succeeded = (result.payload["ok"] as? JsonPrimitive)?.content?.toBoolean() ?: false
        // 自动拉起默认关闭：只有用户在网页工具设置中显式开启才会抢占界面。
        if (subagentScope == null && succeeded && request.action.trim().equals("navigate", ignoreCase = true) &&
            settings.openBrowserPageOnUse
        ) {
            BrowserPageLauncher.requestOpen(effectiveSessionKey)
        }
        return AgentToolOutcome(
            payload = result.payload,
            images = if (arguments.readImage) result.images else emptyList(),
        )
    }

    /** 工具常量。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "browser_use"
    }
}
