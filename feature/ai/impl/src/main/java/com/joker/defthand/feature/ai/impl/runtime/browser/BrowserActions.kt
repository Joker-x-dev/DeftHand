package com.joker.defthand.feature.ai.impl.runtime.browser

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

import java.util.Locale
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 浏览器动作实现。
 *
 * 以扩展函数形式实现各动作：会话持有锁、状态与生命周期，本文件只组合页面脚本与状态判定。
 * 所有动作都在会话的操作锁内执行，导航与动作后的加载等待走同一个加载等待者。
 *
 * @author Joker.X
 */

/**
 * 搜索关键词并导航到搜索结果页。
 *
 * @param request 动作请求
 * @return 工具结果
 * @author Joker.X
 */
internal fun AgentBrowserSession.search(request: BrowserActionRequest): BrowserToolResult {
    val query = request.query?.trim()?.takeIf { value -> value.isNotEmpty() }
        ?: throw BrowserFailure("INVALID_ARGUMENTS", "search 缺少 query")
    val url = "https://cn.bing.com/search?q=" + URLEncoder.encode(query, StandardCharsets.UTF_8.name())
    navigate(request.copy(action = "navigate", url = url))
    // 搜索一次直接返回结果正文，避免模型把 get_readable 当成独立工具再试一轮。
    return readPage(request.copy(action = "get_readable"), readable = true)
}

/**
 * 导航到指定地址。
 *
 * @param request 动作请求
 * @return 工具结果
 * @author Joker.X
 */
internal fun AgentBrowserSession.navigate(request: BrowserActionRequest): BrowserToolResult {
    val rawUrl = request.url?.trim()?.takeIf { value -> value.isNotEmpty() }
        ?: throw BrowserFailure("INVALID_ARGUMENTS", "navigate 缺少 url")
    val url = browserUrl(rawUrl)
    val timeout = (request.timeoutMs ?: AgentBrowserSession.DEFAULT_NAVIGATION_TIMEOUT_MS)
        .coerceIn(AgentBrowserSession.MIN_NAVIGATION_TIMEOUT_MS, AgentBrowserSession.MAX_NAVIGATION_TIMEOUT_MS)
    val waiter = BrowserLoadWaiter()
    state.loadWaiter = waiter
    val generation = nextGeneration()
    callOnMain {
        ensureActive()
        if (currentGeneration != generation) {
            throw BrowserFailure("BROWSER_CANCELLED", "页面导航已被新的操作替代", "cancelled")
        }
        state.markNavigating(url)
        page.load(url)
    }
    val outcome = try {
        awaitLoad(waiter, timeout)
    } finally {
        if (state.loadWaiter === waiter) state.loadWaiter = null
    }
    if (outcome == null) {
        page.stop()
        nextGeneration()
        state.markFailure("BROWSER_NAVIGATION_TIMEOUT", "页面加载超时")
        throw BrowserFailure("BROWSER_NAVIGATION_TIMEOUT", "页面加载超时", "timeout")
    }
    if (!outcome.ok) throw BrowserFailure(outcome.code, outcome.message)
    ensureActive()
    state.currentHttpStatus?.takeIf { status -> status >= 400 }?.let { status ->
        throw BrowserFailure("BROWSER_HTTP_ERROR", "网页返回 HTTP " + status)
    }
    return state.result(
        action = "navigate",
        ok = true,
        value = buildJsonObject {
            put("redirected", rawUrl != state.currentUrl)
            put("page_attached", attached)
        },
    )
}

/**
 * 读取正文或可见文本。
 *
 * @param request 动作请求
 * @param readable 是否输出 Markdown 正文
 * @return 工具结果
 * @author Joker.X
 */
internal fun AgentBrowserSession.readPage(
    request: BrowserActionRequest,
    readable: Boolean,
): BrowserToolResult {
    requirePage()
    val offset = (request.offset ?: 0).coerceIn(0, MAX_TEXT_OFFSET)
    val maxChars = (request.maxChars ?: AgentBrowserSession.DEFAULT_TEXT_CHARS).coerceIn(MIN_TEXT_CHARS, AgentBrowserSession.MAX_TEXT_CHARS)
    val selector = if (readable) null else validatedSelector(request.selector, required = false)
    val body = if (readable) {
        BrowserDomActions.readable(offset, maxChars)
    } else {
        BrowserDomActions.text(selector, offset, maxChars)
    }
    val value = page.evaluate(body, AgentBrowserSession.SCRIPT_TIMEOUT_MS) { activeEpoch != 0L }
    val action = if (readable) "get_readable" else "get_text"
    return state.result(
        action = action,
        ok = true,
        value = JsonObject(
            value + mapOf("content_format" to kotlinx.serialization.json.JsonPrimitive(if (readable) "markdown" else "text")),
        ),
    )
}

/**
 * 查找可交互元素。
 *
 * @param request 动作请求
 * @return 工具结果
 * @author Joker.X
 */
internal fun AgentBrowserSession.findElements(request: BrowserActionRequest): BrowserToolResult {
    requirePage()
    val selector = validatedSelector(request.selector, required = false)
    val value = page.evaluate(BrowserDomActions.findElements(selector), AgentBrowserSession.SCRIPT_TIMEOUT_MS) { activeEpoch != 0L }
    return state.result(action = "find_elements", ok = true, value = value)
}

/**
 * 点击元素。
 *
 * @param request 动作请求
 * @return 工具结果
 * @author Joker.X
 */
internal fun AgentBrowserSession.clickElement(request: BrowserActionRequest): BrowserToolResult {
    requirePage()
    val target = resolveTarget(request)
    val value = page.evaluate(
        BrowserDomActions.click(target.selector, target.coordinateX, target.coordinateY),
        AgentBrowserSession.SCRIPT_TIMEOUT_MS,
    ) { activeEpoch != 0L }
    waitPostAction()
    return state.result(
        action = "click",
        ok = true,
        value = JsonObject(value + mapOf("side_effect" to kotlinx.serialization.json.JsonPrimitive("possible"))),
    )
}

/**
 * 向输入元素写入文本。
 *
 * @param request 动作请求
 * @return 工具结果
 * @author Joker.X
 */
internal fun AgentBrowserSession.typeText(request: BrowserActionRequest): BrowserToolResult {
    requirePage()
    val text = request.text ?: throw BrowserFailure("INVALID_ARGUMENTS", "type 缺少 text")
    val target = resolveTarget(request)
    val value = page.evaluate(
        BrowserDomActions.type(target.selector, target.coordinateX, target.coordinateY, text, request.submit),
        AgentBrowserSession.SCRIPT_TIMEOUT_MS,
    ) { activeEpoch != 0L }
    waitPostAction()
    return state.result(
        action = "type",
        ok = true,
        value = JsonObject(
            value + mapOf(
                "side_effect" to kotlinx.serialization.json.JsonPrimitive(if (request.submit) "possible" else "local_input"),
            ),
        ),
    )
}

/**
 * 滚动页面或容器。
 *
 * @param request 动作请求
 * @return 工具结果
 * @author Joker.X
 */
internal fun AgentBrowserSession.scrollPage(request: BrowserActionRequest): BrowserToolResult {
    requirePage()
    val direction = (request.direction ?: BrowserDomActions.DIRECTION_DOWN).lowercase(Locale.ROOT)
    if (direction != BrowserDomActions.DIRECTION_UP && direction != BrowserDomActions.DIRECTION_DOWN) {
        throw BrowserFailure("INVALID_ARGUMENTS", "direction 仅支持 up 或 down")
    }
    val amount = (request.amount ?: DEFAULT_SCROLL_AMOUNT).coerceIn(1, MAX_SCROLL_AMOUNT)
    val selector = validatedSelector(request.selector, required = false)
    val value = page.evaluate(
        BrowserDomActions.scroll(selector, direction, amount),
        AgentBrowserSession.SCRIPT_TIMEOUT_MS,
    ) { activeEpoch != 0L }
    Thread.sleep(SCROLL_SETTLE_MS)
    return state.result(action = "scroll", ok = true, value = value)
}

/**
 * 截取当前视口。
 *
 * @return 工具结果
 * @author Joker.X
 */
internal fun AgentBrowserSession.screenshot(): BrowserToolResult {
    requirePage()
    val image = page.captureImage()
    return state.result(
        action = "screenshot",
        ok = true,
        value = buildJsonObject {
            put("image_width", image.width ?: 0)
            put("image_height", image.height ?: 0)
            put("image_bytes", image.bytes)
            put("image_attached", true)
        },
        images = listOf(image),
    )
}

/**
 * 读取页面信息。
 *
 * @return 工具结果
 * @author Joker.X
 */
internal fun AgentBrowserSession.pageInfo(): BrowserToolResult {
    requirePage()
    val value = page.evaluate(BrowserDomActions.pageInfo(), AgentBrowserSession.SCRIPT_TIMEOUT_MS) { activeEpoch != 0L }
    return state.result(action = "get_page_info", ok = true, value = value)
}

/**
 * 历史前进后退。
 *
 * @param backwards 是否后退
 * @return 工具结果
 * @author Joker.X
 */
internal fun AgentBrowserSession.history(backwards: Boolean): BrowserToolResult {
    requirePage()
    val available = if (backwards) page.canGoBack() else page.canGoForward()
    if (!available) {
        throw BrowserFailure("BROWSER_HISTORY_UNAVAILABLE", "当前没有可用的浏览记录")
    }
    val generation = nextGeneration()
    callOnMain {
        ensureActive()
        if (currentGeneration != generation) return@callOnMain
        state.currentLoading = true
        state.publishSnapshot()
        if (backwards) page.goBack() else page.goForward()
    }
    waitPostAction()
    return state.result(action = if (backwards) "go_back" else "go_forward", ok = true)
}

/**
 * 刷新当前页面。
 *
 * @return 工具结果
 * @author Joker.X
 */
internal fun AgentBrowserSession.reloadPage(): BrowserToolResult {
    requirePage()
    val generation = nextGeneration()
    callOnMain {
        ensureActive()
        if (currentGeneration != generation) return@callOnMain
        state.currentLoading = true
        state.publishSnapshot()
        page.reload()
    }
    waitPostAction()
    return state.result(action = "reload", ok = true)
}

/**
 * 等待元素出现。
 *
 * @param request 动作请求
 * @return 工具结果
 * @author Joker.X
 */
internal fun AgentBrowserSession.waitForSelector(request: BrowserActionRequest): BrowserToolResult {
    requirePage()
    val selector = validatedSelector(request.selector, required = true)!!
    val timeout = (request.timeoutMs ?: DEFAULT_SELECTOR_TIMEOUT_MS)
        .coerceIn(MIN_SELECTOR_TIMEOUT_MS, MAX_SELECTOR_TIMEOUT_MS)
    val deadline = System.currentTimeMillis() + timeout
    var lastValue: JsonObject = JsonObject(emptyMap())
    while (System.currentTimeMillis() < deadline) {
        ensureActive()
        lastValue = page.evaluate(BrowserDomActions.selectorState(selector), AgentBrowserSession.SCRIPT_TIMEOUT_MS) { activeEpoch != 0L }
        if ((lastValue["found"] as? kotlinx.serialization.json.JsonPrimitive)?.content == "true") {
            return state.result(
                action = "wait_for_selector",
                ok = true,
                value = JsonObject(lastValue + mapOf("selector" to kotlinx.serialization.json.JsonPrimitive(selector.take(240)))),
            )
        }
        Thread.sleep(SELECTOR_POLL_MS)
    }
    return state.result(
        action = "wait_for_selector",
        ok = false,
        status = "not_found",
        value = JsonObject(
            lastValue + mapOf(
                "code" to kotlinx.serialization.json.JsonPrimitive("BROWSER_ELEMENT_NOT_FOUND"),
                "message" to kotlinx.serialization.json.JsonPrimitive("等待的网页元素未出现"),
            ),
        ),
    )
}

/**
 * 校验并要求存在页面。
 *
 * @throws BrowserFailure 没有已加载页面时
 * @author Joker.X
 */
private fun AgentBrowserSession.requirePage() {
    ensureActive()
    if (!page.hasWebView || state.currentUrl.isBlank()) {
        throw BrowserFailure("BROWSER_NO_PAGE", "当前没有网页，请先执行 navigate")
    }
}

/**
 * 等待动作后的页面加载结束。
 *
 * @throws BrowserFailure 页面持续加载超过上限时
 * @author Joker.X
 */
private fun AgentBrowserSession.waitPostAction() {
    Thread.sleep(POST_ACTION_SETTLE_MS)
    val deadline = System.currentTimeMillis() + AgentBrowserSession.POST_ACTION_TIMEOUT_MS
    while (state.currentLoading && System.currentTimeMillis() < deadline) {
        ensureActive()
        Thread.sleep(SELECTOR_POLL_MS)
    }
    if (state.currentLoading) {
        nextGeneration()
        page.stop()
        throw BrowserFailure("BROWSER_NAVIGATION_TIMEOUT", "网页操作后的页面加载超时", "timeout")
    }
}
