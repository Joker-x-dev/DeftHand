package com.joker.defthand.feature.ai.impl.runtime.browser

import android.graphics.Bitmap
import android.net.http.SslError
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient

/**
 * 浏览器 WebView 客户端。
 *
 * 只放行 HTTP(S) 主框架导航，SSL 错误直接取消，渲染进程退出上报会话。
 * 非主框架的子资源错误不改变页面状态。
 *
 * @param isCurrent 判断回调是否来自当前 WebView
 * @param listener 页面事件回调
 * @author Joker.X
 */
internal class BrowserWebViewClient(
    private val isCurrent: (WebView) -> Boolean,
    private val listener: BrowserPageListener,
) : WebViewClient() {

    /**
     * 拦截非 HTTP(S) 跳转。
     *
     * @param view 发起跳转的 WebView
     * @param request 跳转请求
     * @return 是否拦截本次跳转
     * @author Joker.X
     */
    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        if (!isCurrent(view)) return true
        val target = request.url?.toString().orEmpty()
        // 只允许 HTTP(S)：intent、mailto、tel、file 等一律拦截。
        return !target.startsWith("http://") && !target.startsWith("https://")
    }

    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
        if (!isCurrent(view)) return
        listener.onPageStarted(url.orEmpty(), view.title.orEmpty())
    }

    override fun onPageFinished(view: WebView, url: String?) {
        if (!isCurrent(view)) return
        listener.onPageFinished(url.orEmpty(), view.title.orEmpty())
    }

    override fun onPageCommitVisible(view: WebView, url: String?) {
        if (!isCurrent(view)) return
        listener.onPageCommitVisible(url.orEmpty())
    }

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        if (!isCurrent(view) || !request.isForMainFrame) return
        listener.onNetworkError()
    }

    override fun onReceivedHttpError(
        view: WebView,
        request: WebResourceRequest,
        errorResponse: WebResourceResponse,
    ) {
        if (!isCurrent(view) || !request.isForMainFrame) return
        listener.onHttpError(errorResponse.statusCode)
    }

    override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
        // 证书错误直接取消，不提供绕过入口。
        handler.cancel()
        if (isCurrent(view)) listener.onNetworkError()
    }

    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        if (isCurrent(view)) listener.onRendererGone()
        return true
    }
}

/**
 * 浏览器 WebChrome 客户端。
 *
 * 只回传标题与加载进度，不处理全屏媒体、文件选择等需要额外授权的能力。
 *
 * @param isCurrent 判断回调是否来自当前 WebView
 * @param listener 页面事件回调
 * @author Joker.X
 */
internal class BrowserWebChromeClient(
    private val isCurrent: (WebView) -> Boolean,
    private val listener: BrowserPageListener,
) : WebChromeClient() {

    override fun onReceivedTitle(view: WebView, title: String?) {
        if (!isCurrent(view)) return
        listener.onTitleChanged(title.orEmpty())
    }

    override fun onProgressChanged(view: WebView, newProgress: Int) {
        if (!isCurrent(view)) return
        listener.onProgressChanged(newProgress)
    }
}
