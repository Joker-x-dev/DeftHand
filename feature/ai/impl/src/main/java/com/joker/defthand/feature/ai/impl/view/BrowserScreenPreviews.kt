package com.joker.defthand.feature.ai.impl.view

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewMultiDevice
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.feature.ai.impl.runtime.browser.BrowserSnapshot

/** 预览用已加载页快照。 */
private val PreviewPage = BrowserSnapshot(
    available = true,
    url = "https://example.com/article",
    host = "example.com",
    title = "Example article",
    progress = 100,
    canGoBack = true,
    canGoForward = true,
)

/** 预览用网络错误快照。 */
private val PreviewNetworkError = BrowserSnapshot(
    available = true,
    url = "https://example.com/article",
    host = "example.com",
    title = "Example article",
    error = "页面加载失败，请检查网络连接",
    canGoBack = true,
)

/**
 * 浏览器页地址编辑焦点预览。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun BrowserScreenEditingPreview() {
    AppTheme {
        BrowserScreen(snapshot = PreviewPage, initiallyEditing = true)
    }
}

/**
 * 浏览器页通用错误预览。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun BrowserScreenErrorPreview() {
    AppTheme {
        BrowserScreen(
            snapshot = PreviewPage.copy(
                error = "网页返回 HTTP 404",
                progress = 0,
            ),
        )
    }
}

/**
 * 浏览器页网络错误预览。
 *
 * @author Joker.X
 */
@Preview(
    name = "Phone Dark",
    showBackground = true,
    device = Devices.PHONE,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun BrowserScreenNetworkErrorPreview() {
    AppTheme(darkTheme = true) {
        BrowserScreen(snapshot = PreviewNetworkError)
    }
}

/**
 * 浏览器页深色空态预览。
 *
 * @author Joker.X
 */
@Preview(
    name = "Phone Dark",
    showBackground = true,
    device = Devices.PHONE,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun BrowserScreenEmptyDarkPreview() {
    AppTheme(darkTheme = true) {
        BrowserScreen(snapshot = BrowserSnapshot())
    }
}

/**
 * 浏览器页首个页面加载预览。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun BrowserScreenLoadingPreview() {
    AppTheme {
        BrowserScreen(
            snapshot = BrowserSnapshot(isLoading = true, progress = 42),
        )
    }
}

/**
 * 浏览器页更多菜单展开预览。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun BrowserScreenMenuPreview() {
    AppTheme {
        BrowserScreen(snapshot = BrowserSnapshot(), initiallyMenuExpanded = true)
    }
}

/**
 * 浏览器页深色更多菜单展开预览。
 *
 * @author Joker.X
 */
@Preview(
    name = "Phone Dark",
    showBackground = true,
    device = Devices.PHONE,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun BrowserScreenMenuDarkPreview() {
    AppTheme(darkTheme = true) {
        BrowserScreen(snapshot = PreviewPage, initiallyMenuExpanded = true)
    }
}

/**
 * 浏览器页空态多设备预览：手机、折叠屏与平板。
 *
 * @author Joker.X
 */
@ScreenPreviewMultiDevice
@Composable
private fun BrowserScreenEmptyMultiDevicePreview() {
    AppTheme {
        BrowserScreen(snapshot = BrowserSnapshot())
    }
}

/**
 * 浏览器页网页内容多设备预览：手机、折叠屏与平板。
 *
 * @author Joker.X
 */
@ScreenPreviewMultiDevice
@Composable
private fun BrowserScreenContentMultiDevicePreview() {
    AppTheme {
        BrowserScreen(snapshot = PreviewPage)
    }
}

/**
 * 浏览器页平板深色网页内容预览。
 *
 * @author Joker.X
 */
@Preview(
    name = "Tablet Dark",
    showBackground = true,
    device = Devices.TABLET,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun BrowserScreenContentTabletDarkPreview() {
    AppTheme(darkTheme = true) {
        BrowserScreen(snapshot = PreviewPage.copy(isLoading = true, progress = 42))
    }
}

/**
 * 浏览器页中文空态预览。
 *
 * @author Joker.X
 */
@Preview(
    name = "Phone zh",
    showBackground = true,
    device = Devices.PHONE,
    locale = "zh-rCN",
)
@Composable
private fun BrowserScreenChinesePreview() {
    AppTheme {
        BrowserScreen(snapshot = BrowserSnapshot())
    }
}

/**
 * 浏览器页中文更多菜单展开预览。
 *
 * @author Joker.X
 */
@Preview(
    name = "Phone zh",
    showBackground = true,
    device = Devices.PHONE,
    locale = "zh-rCN",
)
@Composable
private fun BrowserScreenChineseMenuPreview() {
    AppTheme {
        BrowserScreen(snapshot = BrowserSnapshot(), initiallyMenuExpanded = true)
    }
}
