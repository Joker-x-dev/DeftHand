package com.joker.defthand.feature.ai.impl.runtime.browser

import android.net.Uri
import com.joker.defthand.feature.ai.api.model.agent.ModelImage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 浏览器会话状态。
 *
 * 收敛页面地址、标题、加载状态、快照发布与工具结果封送：会话负责执行与锁，
 * 本类负责把 WebView 回调转换为可渲染快照，并把动作结果按体积上限序列化为工具载荷。
 *
 * 快照只由页面自身状态产生：挂载与解绑不写入快照，因此 WebView 宿主的挂载条件不会被
 * 生命周期回调反向影响。
 *
 * @param page WebView 宿主，用于读取前进后退能力
 * @author Joker.X
 */
internal class BrowserSessionState(
    private val page: BrowserPage,
) {

    /** 页面可变快照。 */
    private val mutableSnapshot = MutableStateFlow(BrowserSnapshot())

    /** 对外暴露的页面快照。 */
    val snapshot: StateFlow<BrowserSnapshot> = mutableSnapshot.asStateFlow()

    /** 当前地址。 */
    @Volatile
    var currentUrl: String = ""

    /** 当前主机名。 */
    @Volatile
    var currentHost: String = ""

    /** 当前标题。 */
    @Volatile
    var currentTitle: String = ""

    /** 当前错误说明。 */
    @Volatile
    var currentError: String? = null

    /** 当前 HTTP 状态码。 */
    @Volatile
    var currentHttpStatus: Int? = null

    /** 当前是否加载中。 */
    @Volatile
    var currentLoading: Boolean = false

    /** 当前加载进度。 */
    @Volatile
    var currentProgress: Int = 0

    /** 已提交的主框架地址。 */
    @Volatile
    var committedUrl: String = ""

    /** 当前导航等待者。 */
    @Volatile
    var loadWaiter: BrowserLoadWaiter? = null

    /**
     * 主框架开始加载。
     *
     * @param url 地址
     * @param title 标题
     * @author Joker.X
     */
    fun onPageStarted(url: String, title: String) {
        // 空地址来自被中断或合成的文档回调，不代表发生了导航，不能据此清空当前页面。
        if (url.isNotBlank()) {
            currentUrl = url
            currentHost = hostOf(url)
        }
        currentTitle = title
        currentError = null
        currentHttpStatus = null
        currentLoading = true
        currentProgress = 0
        publishSnapshot()
    }

    /**
     * 标记开始导航。
     *
     * @param url 目标地址
     * @author Joker.X
     */
    fun markNavigating(url: String) {
        currentUrl = url
        currentHost = hostOf(url)
        currentTitle = ""
        currentError = null
        currentHttpStatus = null
        currentLoading = true
        currentProgress = 0
        publishSnapshot()
    }

    /**
     * 标记导航失败。
     *
     * @param code 失败原因码
     * @param message 失败说明
     * @author Joker.X
     */
    fun markFailure(code: String, message: String) {
        currentLoading = false
        currentError = message
        loadWaiter?.complete(BrowserLoadOutcome(false, code, message))
        publishSnapshot()
    }

    /**
     * 主框架加载完成。
     *
     * @param url 地址
     * @param title 标题
     * @author Joker.X
     */
    fun onPageFinished(url: String, title: String) {
        if (url.isNotBlank()) {
            currentUrl = url
            currentHost = hostOf(url)
            committedUrl = url
        }
        currentTitle = title
        currentLoading = false
        currentProgress = 100
        publishSnapshot()
        loadWaiter?.complete(BrowserLoadOutcome(true, "BROWSER_OK", ""))
    }

    /**
     * 主框架首屏可见。
     *
     * @param url 地址
     * @author Joker.X
     */
    fun onPageCommitVisible(url: String) {
        committedUrl = url
        publishSnapshot()
    }

    /**
     * 标题变化。
     *
     * @param title 标题
     * @author Joker.X
     */
    fun onTitleChanged(title: String) {
        currentTitle = title
        publishSnapshot()
    }

    /**
     * 加载进度变化。
     *
     * @param progress 进度
     * @author Joker.X
     */
    fun onProgressChanged(progress: Int) {
        currentProgress = progress.coerceIn(0, 100)
        publishSnapshot()
    }

    /**
     * 主框架返回 HTTP 错误。
     *
     * @param status 状态码
     * @author Joker.X
     */
    fun onHttpError(status: Int) {
        currentHttpStatus = status
        if (status >= 400) currentError = "网页返回 HTTP " + status
        publishSnapshot()
    }

    /**
     * 主框架网络错误。
     *
     * @author Joker.X
     */
    fun onNetworkError() {
        currentLoading = false
        currentError = "页面加载失败，请检查网络连接"
        loadWaiter?.complete(BrowserLoadOutcome(false, "WEB_NETWORK_ERROR", currentError.orEmpty()))
        publishSnapshot()
    }

    /** 发布页面快照。 */
    fun publishSnapshot() {
        mutableSnapshot.value = browserSnapshot(
            hasWebView = page.hasWebView,
            url = currentUrl,
            host = currentHost,
            title = safeTitle(currentTitle),
            isLoading = currentLoading,
            progress = currentProgress,
            canGoBack = page.canGoBack(),
            canGoForward = page.canGoForward(),
            error = currentError,
        )
    }

    /**
     * 构造结果载荷。
     *
     * @param action 动作名
     * @param ok 是否成功
     * @param status 状态
     * @param value 附加字段
     * @param images 图片附件
     * @return 工具结果
     * @author Joker.X
     */
    fun result(
        action: String,
        ok: Boolean,
        status: String = if (ok) "ok" else "error",
        value: JsonObject = JsonObject(emptyMap()),
        images: List<ModelImage> = emptyList(),
    ): BrowserToolResult {
        val envelope = buildJsonObject {
            put("ok", ok)
            put("tool", AGENT_BROWSER_TOOL_NAME)
            put("action", action)
            put("status", status)
            put("url", currentUrl)
            put("display_url", currentUrl)
            put("host", currentHost)
            put("title", currentTitle)
            put("is_loading", currentLoading)
            put("can_go_back", page.canGoBack())
            put("can_go_forward", page.canGoForward())
            currentHttpStatus?.let { code -> put("http_status", code) }
            value.forEach { (key, element) -> put(key, element) }
        }
        val limited = BrowserPayloadLimiter.serialize(envelope)
        val payload = runCatching { Json.parseToJsonElement(limited) }.getOrNull() as? JsonObject
            ?: JsonObject(emptyMap())
        return BrowserToolResult(payload = payload, images = images)
    }

    /**
     * 构造失败结果。
     *
     * @param action 动作名
     * @param failure 失败原因
     * @return 工具结果
     * @author Joker.X
     */
    fun failureResult(action: String, failure: BrowserFailure): BrowserToolResult {
        if (failure.code != "BROWSER_CANCELLED") {
            currentLoading = false
            currentError = failure.message
            publishSnapshot()
        }
        return result(
            action = action,
            ok = false,
            status = failure.status,
            value = buildJsonObject {
                put("code", failure.code)
                put("message", failure.message)
            },
        )
    }

    /** 清理页面状态。 */
    fun clear() {
        currentUrl = ""
        currentHost = ""
        currentTitle = ""
        currentError = null
        currentHttpStatus = null
        currentLoading = false
        currentProgress = 0
        committedUrl = ""
        publishSnapshot()
    }

    /**
     * 收敛标题显示。
     *
     * @param value 原始标题
     * @return 无控制字符且长度受限的标题
     * @author Joker.X
     */
    private fun safeTitle(value: String): String = value
        .filterNot(Char::isISOControl)
        .replace(WHITESPACE, " ")
        .trim()
        .take(MAX_TITLE_CHARS)

    /**
     * 解析主机名。
     *
     * @param url 地址
     * @return 主机名，解析失败时为空字符串
     * @author Joker.X
     */
    private fun hostOf(url: String): String =
        runCatching { Uri.parse(url).host.orEmpty() }.getOrDefault("")

    /** 状态常量。 */
    private companion object {

        /** 空白压缩规则。 */
        val WHITESPACE = Regex("\\s+")

        /** 标题字符上限。 */
        const val MAX_TITLE_CHARS = 160
    }
}
