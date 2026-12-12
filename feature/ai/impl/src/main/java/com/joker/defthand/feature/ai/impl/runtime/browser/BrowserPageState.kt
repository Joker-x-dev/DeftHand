package com.joker.defthand.feature.ai.impl.runtime.browser

/**
 * 浏览器页面快照构造。
 *
 * 把「页面是否可用」从「视图是否挂载」中拆开：可用性只取决于 WebView 是否存在与地址是否非空，
 * 与用户是否正在浏览器页面里查看无关，因此挂载与解绑不会改变这个字段。
 *
 * @param hasWebView 是否已创建 WebView
 * @param url 当前地址
 * @param host 当前主机名
 * @param title 页面标题
 * @param isLoading 是否正在加载
 * @param progress 加载进度，0 到 100
 * @param canGoBack 是否可后退
 * @param canGoForward 是否可前进
 * @param error 最近一次错误说明
 * @return 页面快照
 * @author Joker.X
 */
internal fun browserSnapshot(
    hasWebView: Boolean,
    url: String,
    host: String,
    title: String,
    isLoading: Boolean,
    progress: Int,
    canGoBack: Boolean,
    canGoForward: Boolean,
    error: String?,
): BrowserSnapshot {
    // 可用性只由页面自身决定：没有 WebView 或地址为空才算没有页面。
    val available = hasWebView && url.isNotBlank()
    return BrowserSnapshot(
        available = available,
        url = if (available) url else "",
        host = if (available) host else "",
        title = title,
        isLoading = isLoading,
        progress = progress.coerceIn(0, 100),
        canGoBack = canGoBack,
        canGoForward = canGoForward,
        error = error,
    )
}

/**
 * 浏览器页面的图层状态。
 *
 * 宿主常驻是页面的结构约束：WebView 在页面组合期间只创建一次，快照任何字段变化都只切换遮罩，
 * 不会把宿主移出组合。空态与加载态因此是覆盖层，而不是替换宿主的另一棵树。
 *
 * @param pageHostMounted 宿主是否在组合中；页面组合期间恒为 true
 * @param showEmptyHint 是否显示空态遮罩
 * @param showProgress 是否显示加载进度
 * @author Joker.X
 */
internal data class BrowserPageLayers(
    val pageHostMounted: Boolean,
    val showEmptyHint: Boolean,
    val showProgress: Boolean,
)

/**
 * 解析页面图层状态。
 *
 * 与快照字段的关系只有两条：没有可用页面时显示空态遮罩，正在加载时显示进度条；
 * 宿主挂载不随任何快照字段变化。
 *
 * @param snapshot 页面快照
 * @return 图层状态
 * @author Joker.X
 */
internal fun browserPageLayers(snapshot: BrowserSnapshot): BrowserPageLayers = BrowserPageLayers(
    // 宿主常驻：不读取快照任何字段，避免挂载状态与页面数据互相触发。
    pageHostMounted = true,
    showEmptyHint = !snapshot.available,
    showProgress = snapshot.isLoading,
)
