package com.joker.defthand.feature.ai.impl.runtime.browser

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlinx.serialization.json.JsonObject

/**
 * 浏览器页面事件回调。
 *
 * 页面只负责把 WebView 的生命周期事件交给会话，状态判定与工具结果封送由会话完成。
 *
 * @author Joker.X
 */
internal interface BrowserPageListener {

    /** 主框架开始加载。 */
    fun onPageStarted(url: String, title: String)

    /** 主框架加载完成。 */
    fun onPageFinished(url: String, title: String)

    /** 主框架首屏可见。 */
    fun onPageCommitVisible(url: String)

    /** 页面标题变化。 */
    fun onTitleChanged(title: String)

    /** 加载进度变化。 */
    fun onProgressChanged(progress: Int)

    /** 主框架返回 HTTP 错误状态。 */
    fun onHttpError(status: Int)

    /** 主框架网络错误。 */
    fun onNetworkError()

    /** 渲染进程退出。 */
    fun onRendererGone()
}

/**
 * 共享 Agent 浏览器的 WebView 宿主。
 *
 * 只允许 HTTP(S) 导航：其他 scheme 的跳转被拦截，WebView 关闭文件与 content 访问，SSL 错误直接取消，
 * 混合内容不被放行。WebView 在无人挂载时按离屏尺寸布局，既能执行脚本与截图，也可以在浏览器页面
 * 挂到 Compose 容器中供用户接管；销毁统一走主线程。
 *
 * 客户端回调与脚本信封解析分别见 [BrowserWebViewClient]、[BrowserWebChromeClient] 与
 * [BrowserScriptResult]。
 *
 * @param appContext 应用上下文，WebView 常驻期间使用
 * @param listener 页面事件回调
 * @author Joker.X
 */
internal class BrowserPage(
    appContext: Context,
    private val listener: BrowserPageListener,
) {

    /** 主线程 Handler。 */
    private val mainHandler = Handler(Looper.getMainLooper())

    /** WebView 上下文包装，挂载时替换为宿主 Activity 上下文。 */
    private val contextWrapper = MutableContextWrapper(appContext)

    /** 应用上下文。 */
    private val applicationContext: Context = appContext.applicationContext

    /** 当前 WebView，销毁后为 null。 */
    @Volatile
    private var webView: WebView? = null

    /** 当前挂载容器。 */
    @Volatile
    private var attachedContainer: ViewGroup? = null

    /** 是否已销毁。 */
    @Volatile
    var closed: Boolean = false
        private set

    /** 当前是否有已创建的 WebView。 */
    val hasWebView: Boolean get() = webView != null

    /** 当前 WebView 实例，供截图等扩展逻辑读取。 */
    internal val currentWebView: WebView? get() = webView

    /**
     * 获取或创建 WebView。
     *
     * @return WebView 实例
     * @author Joker.X
     */
    fun ensureWebView(): WebView = callOnMain { webView ?: buildWebView() }

    /**
     * 把 WebView 挂到容器。
     *
     * @param container 宿主容器
     * @param hostContext 宿主上下文
     * @author Joker.X
     */
    fun attach(container: ViewGroup, hostContext: Context) {
        if (closed) return
        runOnMain {
            attachedContainer?.takeIf { current -> current !== container }?.removeAllViews()
            attachedContainer = container
            contextWrapper.baseContext = hostContext
            val view = webView ?: return@runOnMain
            attachView(view, container)
        }
    }

    /**
     * 从容器解绑 WebView，WebView 本身继续存活。
     *
     * @param container 宿主容器
     * @author Joker.X
     */
    fun detach(container: ViewGroup) {
        runOnMain {
            if (attachedContainer !== container) return@runOnMain
            webView?.takeIf { view -> view.parent === container }?.let { view -> container.removeView(view) }
            attachedContainer = null
            contextWrapper.baseContext = applicationContext
        }
    }

    /**
     * 加载地址。
     *
     * @param url 已校验的 HTTP(S) 地址
     * @author Joker.X
     */
    fun load(url: String) {
        val view = ensureWebView()
        callOnMain {
            view.loadUrl(url)
            Unit
        }
    }

    /** 停止当前加载。 */
    fun stop() {
        runOnMain { runCatching { webView?.stopLoading() } }
    }

    /** 重新加载当前页面。 */
    fun reload() {
        val view = ensureWebView()
        callOnMain {
            view.reload()
            Unit
        }
    }

    /** 返回上一页。 */
    fun goBack() {
        val view = ensureWebView()
        callOnMain {
            view.goBack()
            Unit
        }
    }

    /** 前进到下一页。 */
    fun goForward() {
        val view = ensureWebView()
        callOnMain {
            view.goForward()
            Unit
        }
    }

    /** 是否可后退。 */
    fun canGoBack(): Boolean = runCatching {
        callOnMain { webView?.canGoBack() == true }
    }.getOrDefault(false)

    /** 是否可前进。 */
    fun canGoForward(): Boolean = runCatching {
        callOnMain { webView?.canGoForward() == true }
    }.getOrDefault(false)

    /**
     * 在页面中执行 DOM 脚本并解析结果信封。
     *
     * @param body 动作脚本体
     * @param timeoutMs 脚本超时毫秒数
     * @param isActive 执行期间的有效性判断，返回 false 时按取消处理
     * @return 脚本返回值对象
     * @throws BrowserFailure 脚本失败、超时或会话已关闭时
     * @author Joker.X
     */
    fun evaluate(body: String, timeoutMs: Long, isActive: () -> Boolean): JsonObject {
        val view = webView ?: throw BrowserFailure("BROWSER_NO_PAGE", "当前没有可见网页，请先执行 navigate")
        if (closed) throw BrowserFailure("BROWSER_SESSION_CLOSED", "浏览器会话已关闭")
        val script = BrowserDomScripts.wrap(body)
        val future = CompletableFuture<String>()
        mainHandler.post {
            if (closed || webView !== view || !isActive()) {
                future.completeExceptionally(BrowserFailure("BROWSER_CANCELLED", "浏览器操作已取消", "cancelled"))
                return@post
            }
            runCatching {
                view.evaluateJavascript(script) { raw ->
                    if (!closed && isActive()) {
                        future.complete(raw ?: "null")
                    } else {
                        future.completeExceptionally(
                            BrowserFailure("BROWSER_CANCELLED", "浏览器操作已取消", "cancelled"),
                        )
                    }
                }
            }.onFailure { failure -> future.completeExceptionally(failure) }
        }
        val raw = try {
            future.get(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            future.cancel(true)
            runOnMain { runCatching { view.stopLoading() } }
            throw BrowserFailure("BROWSER_SCRIPT_TIMEOUT", "网页响应超时", "timeout")
        } catch (error: ExecutionException) {
            throw error.cause ?: error
        }
        return BrowserScriptResult.decode(raw)
    }

    /**
     * 重置页面：销毁当前 WebView 并允许重新创建。
     *
     * 与 [destroy] 的区别是不置位 [closed]：会话在清除浏览数据后仍可使用，下一次导航会重新创建
     * WebView 并挂回原容器。
     *
     * @author Joker.X
     */
    fun reset() {
        runOnMain {
            val view = webView ?: return@runOnMain
            (view.parent as? ViewGroup)?.removeView(view)
            runCatching { view.stopLoading() }
            runCatching { view.clearHistory() }
            runCatching { view.clearFormData() }
            runCatching { view.destroy() }
            webView = null
        }
    }

    /** 销毁 WebView 并清理状态。 */
    fun destroy() {
        runOnMain {
            closed = true
            val view = webView ?: return@runOnMain
            (view.parent as? ViewGroup)?.removeView(view)
            runCatching { view.stopLoading() }
            runCatching { view.clearHistory() }
            runCatching { view.clearFormData() }
            runCatching { view.destroy() }
            webView = null
            attachedContainer = null
        }
    }

    /**
     * 创建 WebView 并应用安全设置。
     *
     * @return 新建的 WebView
     * @author Joker.X
     */
    @SuppressLint("SetJavaScriptEnabled")
    private fun buildWebView(): WebView {
        val view = WebView(contextWrapper).apply {
            setBackgroundColor(Color.WHITE)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            // 网页工具只处理网络内容，禁止 file 与 content 访问，避免读取本地文件。
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.allowFileAccessFromFileURLs = false
            settings.allowUniversalAccessFromFileURLs = false
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.mediaPlaybackRequiresUserGesture = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.safeBrowsingEnabled = true
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            webViewClient = BrowserWebViewClient(
                isCurrent = { candidate -> webView === candidate },
                listener = listener,
            )
            webChromeClient = BrowserWebChromeClient(
                isCurrent = { candidate -> webView === candidate },
                listener = listener,
            )
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, true)
        webView = view
        layoutOffscreen(view)
        attachedContainer?.let { container -> attachView(view, container) }
        return view
    }

    /**
     * 把 WebView 挂入容器。
     *
     * @param view WebView
     * @param container 宿主容器
     * @author Joker.X
     */
    private fun attachView(view: WebView, container: ViewGroup) {
        view.setLayerType(View.LAYER_TYPE_NONE, null)
        (view.parent as? ViewGroup)?.takeIf { parent -> parent !== container }?.removeView(view)
        if (view.parent == null) {
            container.removeAllViews()
            container.addView(
                view,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                ),
            )
        }
    }

    /**
     * 未挂载时按离屏尺寸布局，保证脚本的可见性判断与截图可用。
     *
     * @param view WebView
     * @author Joker.X
     */
    private fun layoutOffscreen(view: WebView) {
        if (view.width > 0 && view.height > 0) return
        val metrics = applicationContext.resources.displayMetrics
        val width = metrics.widthPixels.coerceIn(720, OFFSCREEN_MAX_WIDTH)
        val height = metrics.heightPixels.coerceIn(1_280, OFFSCREEN_MAX_HEIGHT)
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, width, height)
    }

    /**
     * 在主线程执行并同步等待结果。
     *
     * @param block 主线程任务
     * @return 任务结果
     * @throws BrowserFailure 主线程响应超时或任务失败时
     * @author Joker.X
     */
    internal fun <T> callOnMain(block: () -> T): T {
        if (Looper.myLooper() == Looper.getMainLooper()) return block()
        val future = CompletableFuture<T>()
        mainHandler.post {
            runCatching(block)
                .onSuccess { value -> future.complete(value) }
                .onFailure { failure -> future.completeExceptionally(failure) }
        }
        return try {
            future.get(MAIN_THREAD_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            future.cancel(true)
            throw BrowserFailure("BROWSER_SCRIPT_TIMEOUT", "浏览器主线程响应超时", "timeout")
        } catch (error: ExecutionException) {
            throw error.cause ?: error
        }
    }

    /**
     * 提交主线程任务。
     *
     * @param block 主线程任务
     * @author Joker.X
     */
    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }

    /** 页面常量。 */
    private companion object {

        /** 主线程同步等待上限。 */
        const val MAIN_THREAD_TIMEOUT_MS = 8_000L

        /** 截图最长边上限。 */
        const val MAX_CAPTURE_LONG_SIDE = 1_080

        /** 截图 JPEG 质量。 */
        const val CAPTURE_QUALITY = 80

        /** 图片来源标记。 */
        const val IMAGE_SOURCE = "browser_use"

        /** 离屏视口宽度上限。 */
        const val OFFSCREEN_MAX_WIDTH = 1_280

        /** 离屏视口高度上限。 */
        const val OFFSCREEN_MAX_HEIGHT = 2_400
    }
}