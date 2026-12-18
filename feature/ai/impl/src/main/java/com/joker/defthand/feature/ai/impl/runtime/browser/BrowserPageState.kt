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

/**
 * 浏览器正文的展示阶段。
 *
 * 阶段只决定正文上方显示一套说明、加载或错误视图；WebView 宿主始终保留在组合中。
 */
internal enum class BrowserPageStage {
    /** 会话尚无页面，展示输入引导。 */
    EMPTY,

    /** 首个页面尚未就绪，展示加载中。 */
    LOADING,

    /** 当前页面加载失败，展示错误与重试。 */
    ERROR,

    /** 当前页面可展示，WebView 负责正文。 */
    CONTENT,
}

/**
 * 解析浏览器正文的展示阶段。
 *
 * 错误优先于加载与内容，避免失败后仍露出 WebView 自带错误页；有页面时归入内容阶段，
 * 重新加载的进度由工具栏指示器承担，正文不切换为整页加载态以免抖动。
 *
 * @param snapshot 页面快照
 * @return 页面展示阶段
 */
internal fun browserPageStage(snapshot: BrowserSnapshot): BrowserPageStage = when {
    !snapshot.error.isNullOrBlank() -> BrowserPageStage.ERROR
    snapshot.available -> BrowserPageStage.CONTENT
    snapshot.isLoading -> BrowserPageStage.LOADING
    else -> BrowserPageStage.EMPTY
}

/**
 * 解析 WebView 宿主是否显示。
 *
 * 空态、加载态与错误态都以不透明说明层独占正文区域，宿主只切为不可见而不离开组合；
 * 有页面且无错误时恢复显示，重新加载时保持当前页面可见。
 *
 * @param snapshot 页面快照
 * @return 宿主是否显示
 */
internal fun browserPageHostVisible(snapshot: BrowserSnapshot): Boolean =
    snapshot.available && browserPageStage(snapshot) != BrowserPageStage.ERROR

/**
 * 判断页面错误是否属于网络连接类。
 *
 * 错误说明由浏览器运行时记录，网络中断与证书错误都会归入同一类；网络类错误使用网络缺省页，
 * 其余错误使用通用加载失败缺省页，界面文案由各自语言资源决定。
 *
 * @param error 页面快照中的错误说明
 * @return 属于网络连接类错误时为 true
 */
internal fun browserErrorIsNetwork(error: String?): Boolean {
    val value = error ?: return false
    return value.contains("网络") || value.contains("network", ignoreCase = true) ||
        value.contains("SSL", ignoreCase = true)
}
