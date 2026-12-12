package com.joker.defthand.feature.ai.impl.runtime.browser

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.ReentrantLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/**
 * 共享 Agent 浏览器会话。
 *
 * 一个会话对应一个 WebView：Agent 工具与浏览器页面共用同一页面，所有动作经同一把操作锁串行执行。
 * 导航通过 [BrowserLoadWaiter] 等待完成，取消经执行纪元与 [interrupt] 传播。
 * 页面可以离屏执行脚本与截图，也可以在浏览器页面挂载供用户查看与导航；挂载不改变工具执行结果，
 * 两侧动作排队执行，不会互相打断正在进行的脚本。
 *
 * 动作实现见 [BrowserActions]，结果封送与快照见 [BrowserSessionState]。
 *
 * @param appContext 应用上下文
 * @author Joker.X
 */
internal class AgentBrowserSession(appContext: Context) : BrowserPageListener {

    /** 主线程 Handler。 */
    private val mainHandler = Handler(Looper.getMainLooper())

    /** 串行操作锁。 */
    private val operationLock = ReentrantLock()

    /** 取消标记。 */
    private val interrupted = AtomicBoolean(false)

    /** 当前执行纪元。 */
    private val operationEpoch = AtomicLong(0L)

    /** 导航纪元。 */
    private val navigationGeneration = AtomicLong(0L)

    /** WebView 宿主。 */
    internal val page: BrowserPage = BrowserPage(appContext, this)

    /** 会话状态。 */
    internal val state: BrowserSessionState = BrowserSessionState(page)

    /** 对外暴露的页面快照。 */
    val snapshot: StateFlow<BrowserSnapshot> = state.snapshot

    /** 当前动作纪元。 */
    @Volatile
    internal var activeEpoch: Long = 0L

    /** 页面是否挂载在浏览器页面中。 */
    @Volatile
    internal var attached: Boolean = false
        private set

    /** 最近一次使用时间，供空闲回收判定。 */
    @Volatile
    var lastActiveAt: Long = System.currentTimeMillis()
        private set

    /** 当前导航纪元。 */
    internal val currentGeneration: Long get() = navigationGeneration.get()

    /**
     * 执行一次浏览器动作。
     *
     * @param request 动作请求
     * @return 工具结果
     * @author Joker.X
     */
    suspend fun execute(request: BrowserActionRequest): BrowserToolResult = withContext(Dispatchers.IO) {
        lastActiveAt = System.currentTimeMillis()
        val action = request.action.trim().lowercase(Locale.ROOT)
        if (action !in SUPPORTED_ACTIONS) {
            return@withContext state.failureResult(
                action = action.ifBlank { "unknown" },
                failure = BrowserFailure("INVALID_ARGUMENTS", "浏览器 action 无效或缺失"),
            )
        }
        // 等待操作锁时也响应取消，避免取消信号被排队等待吞掉。
        while (!operationLock.tryLock(LOCK_POLL_MS, TimeUnit.MILLISECONDS)) {
            if (interrupted.get()) {
                return@withContext state.failureResult(
                    action = action,
                    failure = BrowserFailure("BROWSER_CANCELLED", "浏览器操作已取消", "cancelled"),
                )
            }
        }
        try {
            if (page.closed) {
                return@withContext state.failureResult(
                    action = action,
                    failure = BrowserFailure("BROWSER_SESSION_CLOSED", "浏览器会话已关闭"),
                )
            }
            interrupted.set(false)
            activeEpoch = operationEpoch.incrementAndGet()
            callOnMain {
                state.currentError = null
                state.publishSnapshot()
            }
            runCatching { dispatch(action, request) }
                .getOrElse { failure ->
                    state.failureResult(
                        action = action,
                        failure = failure as? BrowserFailure ?: BrowserFailure(
                            "TOOL_EXECUTION_FAILED",
                            "浏览器操作失败：" + failure.javaClass.simpleName,
                        ),
                    )
                }
        } finally {
            activeEpoch = 0L
            operationLock.unlock()
        }
    }

    /**
     * 动作分派。
     *
     * @param action 规范化动作名
     * @param request 动作请求
     * @return 工具结果
     * @author Joker.X
     */
    private suspend fun dispatch(action: String, request: BrowserActionRequest): BrowserToolResult = when (action) {
        "navigate" -> navigate(request)
        "search" -> search(request)
        "get_readable" -> readPage(request, readable = true)
        "get_text" -> readPage(request, readable = false)
        "find_elements" -> findElements(request)
        // 模型常把链接地址当 selector；给 URL 时按导航处理，避免 CSS 选择器校验失败。
        "click" -> {
            val selector = request.selector.orEmpty()
            if (selector.startsWith("http://", ignoreCase = true) ||
                selector.startsWith("https://", ignoreCase = true)
            ) {
                navigate(request.copy(action = "navigate", url = selector))
            } else {
                clickElement(request)
            }
        }
        "type" -> typeText(request)
        "scroll" -> scrollPage(request)
        "screenshot" -> screenshot()
        "get_page_info" -> pageInfo()
        "go_back" -> history(backwards = true)
        "go_forward" -> history(backwards = false)
        "reload" -> reloadPage()
        "wait_for_selector" -> waitForSelector(request)
        else -> state.failureResult(action, BrowserFailure("INVALID_ARGUMENTS", "浏览器 action 无效"))
    }

    /**
     * 挂载页面到容器。
     *
     * @param container 宿主容器
     * @param hostContext 宿主上下文
     * @author Joker.X
     */
    fun attach(container: ViewGroup, hostContext: Context) {
        if (page.closed) return
        page.attach(container, hostContext)
        attached = true
        lastActiveAt = System.currentTimeMillis()
        // 挂载只影响空闲回收判定，不写入页面快照：否则挂载会反过来改变宿主的挂载条件。
    }

    /**
     * 从容器解绑页面。
     *
     * @param container 宿主容器
     * @author Joker.X
     */
    fun detach(container: ViewGroup) {
        page.detach(container)
        attached = false
        // 解绑同样不写快照：页面内容与可导航能力由页面自身状态决定。
    }

    /**
     * 用户发起导航。
     *
     * @param url 目标地址
     * @return 工具结果
     * @author Joker.X
     */
    suspend fun navigateFromUser(url: String): BrowserToolResult =
        execute(BrowserActionRequest(action = "navigate", url = url))

    /** 用户后退。 */
    suspend fun goBackFromUser(): BrowserToolResult = execute(BrowserActionRequest(action = "go_back"))

    /** 用户前进。 */
    suspend fun goForwardFromUser(): BrowserToolResult = execute(BrowserActionRequest(action = "go_forward"))

    /** 用户刷新。 */
    suspend fun reloadFromUser(): BrowserToolResult = execute(BrowserActionRequest(action = "reload"))

    /** 用户停止加载当前页面。 */
    fun stopFromUser() {
        interrupt()
    }

    /** 记录一次使用时间，供空闲回收判定。 */
    fun touch() {
        lastActiveAt = System.currentTimeMillis()
    }

    /**
     * 重置页面并保留会话。
     *
     * 清除浏览数据后 WebView 与缓存都必须丢弃，但会话仍可继续使用：页面被销毁、状态被清空，
     * 下一次导航会重新创建 WebView 并挂回原容器。
     *
     * @author Joker.X
     */
    fun resetPage() {
        interrupt()
        page.reset()
        callOnMain { state.clear() }
    }

    /** 中断当前动作并使等待中的导航立即返回取消。 */
    fun interrupt() {
        interrupted.set(true)
        operationEpoch.incrementAndGet()
        navigationGeneration.incrementAndGet()
        state.loadWaiter?.complete(BrowserLoadOutcome(false, "BROWSER_CANCELLED", "浏览器操作已取消"))
        page.stop()
    }

    /** 销毁会话。 */
    fun close() {
        interrupt()
        page.destroy()
        callOnMain { state.clear() }
    }

    /**
     * 校验当前动作仍然有效。
     *
     * @throws BrowserFailure 会话关闭或动作已取消时
     * @author Joker.X
     */
    internal fun ensureActive() {
        if (page.closed) throw BrowserFailure("BROWSER_SESSION_CLOSED", "浏览器会话已关闭")
        if (interrupted.get() || Thread.currentThread().isInterrupted) {
            throw BrowserFailure("BROWSER_CANCELLED", "浏览器操作已取消", "cancelled")
        }
    }

    /**
     * 推进导航纪元。
     *
     * @return 新的导航纪元
     * @author Joker.X
     */
    internal fun nextGeneration(): Long = navigationGeneration.incrementAndGet()

    /**
     * 提交主线程任务。
     *
     * @param block 主线程任务
     * @author Joker.X
     */
    internal fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }

    /**
     * 在主线程执行并同步等待结果。
     *
     * @param block 主线程任务
     * @return 任务结果
     * @author Joker.X
     */
    internal fun <T> callOnMain(block: () -> T): T = page.callOnMain(block)

    /**
     * 等待导航完成。
     *
     * @param waiter 导航等待者
     * @param timeoutMs 超时毫秒数
     * @return 加载结果，超时为 null
     * @author Joker.X
     */
    internal fun awaitLoad(waiter: BrowserLoadWaiter, timeoutMs: Long): BrowserLoadOutcome? =
        waiter.await(timeoutMs)

    override fun onPageStarted(url: String, title: String) = state.onPageStarted(url, title)

    override fun onPageFinished(url: String, title: String) = state.onPageFinished(url, title)

    override fun onPageCommitVisible(url: String) = state.onPageCommitVisible(url)

    override fun onTitleChanged(title: String) = state.onTitleChanged(title)

    override fun onProgressChanged(progress: Int) = state.onProgressChanged(progress)

    override fun onHttpError(status: Int) = state.onHttpError(status)

    override fun onNetworkError() {
        // 网络错误让当前导航立即失败，后续动作不继承这次失败。
        navigationGeneration.incrementAndGet()
        state.onNetworkError()
    }

    override fun onRendererGone() {
        page.destroy()
        state.currentError = "网页渲染进程已退出，请重新导航"
        state.currentLoading = false
        state.committedUrl = ""
        state.loadWaiter?.complete(
            BrowserLoadOutcome(false, "BROWSER_SESSION_CLOSED", "网页渲染进程已退出"),
        )
        state.publishSnapshot()
    }

    /** 会话常量。 */
    internal companion object {

        /** 操作锁轮询间隔。 */
        const val LOCK_POLL_MS = 100L

        /** 默认导航超时。 */
        const val DEFAULT_NAVIGATION_TIMEOUT_MS = 25_000L

        /** 最小导航超时。 */
        const val MIN_NAVIGATION_TIMEOUT_MS = 1_000L

        /** 最大导航超时。 */
        const val MAX_NAVIGATION_TIMEOUT_MS = 60_000L

        /** 动作后的等待超时。 */
        const val POST_ACTION_TIMEOUT_MS = 10_000L

        /** 脚本超时。 */
        const val SCRIPT_TIMEOUT_MS = 8_000L

        /** 默认文本字符数。 */
        const val DEFAULT_TEXT_CHARS = 8_000

        /** 单次文本字符上限。 */
        const val MAX_TEXT_CHARS = 12_000

        /** 支持的动作集合。 */
        val SUPPORTED_ACTIONS = setOf(
            "navigate",
            "search",
            "get_readable",
            "get_text",
            "find_elements",
            "click",
            "type",
            "scroll",
            "screenshot",
            "get_page_info",
            "go_back",
            "go_forward",
            "reload",
            "wait_for_selector",
        )
    }
}
