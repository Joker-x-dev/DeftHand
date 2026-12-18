package com.joker.defthand.feature.ai.impl.runtime.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 浏览器页面展示阶段与宿主可见性测试。
 *
 * 阶段划分只读取快照：空态、加载、错误与内容互不重叠，错误态隐藏宿主但宿主仍常驻组合。
 * 网络类错误由错误说明归类，用于选择网络缺省页或通用加载失败缺省页。
 */
class BrowserPagePresentationTest {

    @Test
    fun freshSessionShowsEmptyOnly() {
        val snapshot = BrowserSnapshot()
        assertEquals(BrowserPageStage.EMPTY, browserPageStage(snapshot))
        assertFalse(browserPageHostVisible(snapshot))
    }

    @Test
    fun firstNavigationShowsLoadingInsteadOfEmpty() {
        val snapshot = BrowserSnapshot(isLoading = true, progress = 42)
        assertEquals(BrowserPageStage.LOADING, browserPageStage(snapshot))
        assertFalse(browserPageHostVisible(snapshot))
        assertTrue(browserPageLayers(snapshot).showProgress)
    }

    @Test
    fun reloadKeepsContentStageAndVisibleHost() {
        val snapshot = previewPage(isLoading = true, progress = 42)
        assertEquals(BrowserPageStage.CONTENT, browserPageStage(snapshot))
        assertTrue(browserPageHostVisible(snapshot))
        assertTrue(browserPageLayers(snapshot).showProgress)
    }

    @Test
    fun loadedContentShowsHostWithoutStateLayer() {
        val snapshot = previewPage()
        assertEquals(BrowserPageStage.CONTENT, browserPageStage(snapshot))
        assertTrue(browserPageHostVisible(snapshot))
        assertFalse(browserPageLayers(snapshot).showProgress)
    }

    @Test
    fun errorOverridesLoadingAndContentWithoutRemountingHost() {
        val snapshot = previewPage(isLoading = true, progress = 42, error = "网页返回 HTTP 503")
        assertEquals(BrowserPageStage.ERROR, browserPageStage(snapshot))
        assertFalse(browserPageHostVisible(snapshot))
        assertTrue(browserPageLayers(snapshot).pageHostMounted)
    }

    @Test
    fun blankErrorDoesNotHideContent() {
        assertEquals(BrowserPageStage.CONTENT, browserPageStage(previewPage(error = "  ")))
        assertTrue(browserPageHostVisible(previewPage(error = "  ")))
    }

    @Test
    fun errorCategorySeparatesNetworkFromPageErrors() {
        assertTrue(browserErrorIsNetwork("页面加载失败，请检查网络连接"))
        assertTrue(browserErrorIsNetwork("Network is unreachable"))
        assertFalse(browserErrorIsNetwork("网页返回 HTTP 404"))
        assertFalse(browserErrorIsNetwork("页面加载超时"))
        assertFalse(browserErrorIsNetwork(null))
    }

    /**
     * 构造有页面时的快照。
     *
     * @param isLoading 是否加载中
     * @param progress 进度
     * @param error 错误说明
     * @return 页面快照
     */
    private fun previewPage(
        isLoading: Boolean = false,
        progress: Int = 100,
        error: String? = null,
    ): BrowserSnapshot = BrowserSnapshot(
        available = true,
        url = "https://example.com/article",
        host = "example.com",
        title = "Example article",
        isLoading = isLoading,
        progress = progress,
        canGoBack = true,
        error = error,
    )
}
