package com.joker.defthand.feature.ai.impl.runtime.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 浏览器页宿主常驻与遮罩切换测试。
 *
 * 页面宿主的挂载由 [browserPageLayers] 唯一决定：它对任何快照都返回挂载，因此快照字段变化
 * 只会切换空态与进度遮罩，不会把 WebView 移出组合。同时覆盖快照语义拆分：
 * 「页面可用」只取决于 WebView 与地址，不会因为挂载状态变化而翻转。
 *
 * @author Joker.X
 */
class BrowserPageStateTest {

    @Test
    fun hostIsMountedForEverySnapshotShape() {
        snapshotMatrix().forEach { snapshot ->
            assertTrue("宿主必须常驻：$snapshot", browserPageLayers(snapshot).pageHostMounted)
        }
    }

    @Test
    fun emptyHintFollowsAvailabilityOnly() {
        assertTrue(browserPageLayers(snapshot(available = false)).showEmptyHint)
        assertFalse(browserPageLayers(snapshot(available = true)).showEmptyHint)
    }

    @Test
    fun progressFollowsLoadingOnly() {
        assertTrue(browserPageLayers(snapshot(available = true, isLoading = true)).showProgress)
        assertFalse(browserPageLayers(snapshot(available = true, isLoading = false)).showProgress)
    }

    @Test
    fun hostMountCountStaysOneAcrossAPageTimeline() {
        // 逐帧模拟一次打开网页的时间线：空态 → 开始加载 → 首屏可见 → 重载 → 出错。
        val timeline = listOf(
            snapshot(available = false, isLoading = false),
            snapshot(available = false, isLoading = true, progress = 0),
            snapshot(available = true, isLoading = true, progress = 12),
            snapshot(available = true, isLoading = false, progress = 100),
            snapshot(available = true, isLoading = true, progress = 0),
            snapshot(available = true, isLoading = false, error = "网页错误"),
        )
        var mounts = 0
        var previous = false
        timeline.forEach { snapshot ->
            val mounted = browserPageLayers(snapshot).pageHostMounted
            if (mounted && !previous) mounts++
            previous = mounted
        }

        // 页面打开期间只挂载一次，没有任何一帧把宿主移除。
        assertEquals(1, mounts)
        assertEquals(timeline.size, timeline.count { browserPageLayers(it).pageHostMounted })
    }

    @Test
    fun availabilityOscillationOnlyTogglesHintNotHost() {
        // available 反复翻转（历史上前述闪烁的触发路径）：宿主始终在组合中，只有空态遮罩切换。
        val sequence = listOf(false, true, false, true, true, false, true)
        var mounts = 0
        var previous = false
        var hintChanges = 0
        var lastHint: Boolean? = null
        sequence.forEach { available ->
            val layers = browserPageLayers(snapshot(available = available))
            if (layers.pageHostMounted && !previous) mounts++
            previous = layers.pageHostMounted
            if (lastHint != null && lastHint != layers.showEmptyHint) hintChanges++
            lastHint = layers.showEmptyHint
        }

        // 遮罩每翻转一次 available 就切换一次，翻转次数由序列本身决定。
        val expectedHintChanges = sequence.zipWithNext().count { (from, to) -> from != to }

        assertEquals(1, mounts)
        assertEquals(expectedHintChanges, hintChanges)
    }

    @Test
    fun availabilityDependsOnlyOnWebViewAndUrl() {
        assertTrue(browserSnapshotFrom(hasWebView = true, url = "https://example.com").available)
        assertFalse(browserSnapshotFrom(hasWebView = false, url = "https://example.com").available)
        assertFalse(browserSnapshotFrom(hasWebView = true, url = "  ").available)
    }

    @Test
    fun repeatedPublishWithSamePageStateDoesNotEmitNewSnapshot() {
        // 相同页面状态必须产生相等快照，否则状态流会持续发新值并带动界面重组。
        val first = browserSnapshotFrom(hasWebView = true, url = "https://example.com", isLoading = true)
        val second = browserSnapshotFrom(hasWebView = true, url = "https://example.com", isLoading = true)

        assertEquals(first, second)
    }

    @Test
    fun unavailablePageDropsUrlButKeepsLoadingState() {
        val snapshot = browserSnapshotFrom(hasWebView = false, url = "https://example.com", isLoading = true)

        assertEquals("", snapshot.url)
        assertEquals("", snapshot.host)
        assertTrue(snapshot.isLoading)
    }

    @Test
    fun differentUrlsProduceDifferentSnapshots() {
        val first = browserSnapshotFrom(hasWebView = true, url = "https://example.com/a")
        val second = browserSnapshotFrom(hasWebView = true, url = "https://example.com/b")

        assertNotEquals(first, second)
    }

    /**
     * 构造指定字段的快照。
     *
     * @param available 是否有页面
     * @param isLoading 是否加载中
     * @param progress 进度
     * @param error 错误说明
     * @return 快照
     * @author Joker.X
     */
    private fun snapshot(
        available: Boolean = true,
        isLoading: Boolean = false,
        progress: Int = 0,
        error: String? = null,
    ): BrowserSnapshot = BrowserSnapshot(
        available = available,
        url = if (available) "https://example.com" else "",
        host = if (available) "example.com" else "",
        title = if (available) "Example" else "",
        isLoading = isLoading,
        progress = progress,
        canGoBack = available,
        canGoForward = false,
        error = error,
    )

    /**
     * 覆盖快照各字段组合的样本集合。
     *
     * @return 快照列表
     * @author Joker.X
     */
    private fun snapshotMatrix(): List<BrowserSnapshot> = buildList {
        listOf(false, true).forEach { available ->
            listOf(false, true).forEach { loading ->
                listOf(0, 50, 100).forEach { progress ->
                    listOf(false, true).forEach { canGoBack ->
                        listOf(false, true).forEach { canGoForward ->
                            add(
                                snapshot(
                                    available = available,
                                    isLoading = loading,
                                    progress = progress,
                                ).copy(canGoBack = canGoBack, canGoForward = canGoForward),
                            )
                        }
                    }
                }
            }
        }
        add(snapshot(available = false, error = "网页错误"))
        add(snapshot(available = true, isLoading = true, error = "网页错误"))
    }

    /**
     * 用纯函数构造快照。
     *
     * @param hasWebView 是否已创建 WebView
     * @param url 当前地址
     * @param isLoading 是否加载中
     * @return 快照
     * @author Joker.X
     */
    private fun browserSnapshotFrom(
        hasWebView: Boolean,
        url: String,
        isLoading: Boolean = false,
    ): BrowserSnapshot = browserSnapshot(
        hasWebView = hasWebView,
        url = url,
        host = "example.com",
        title = "Example",
        isLoading = isLoading,
        progress = 100,
        canGoBack = false,
        canGoForward = false,
        error = null,
    )
}
