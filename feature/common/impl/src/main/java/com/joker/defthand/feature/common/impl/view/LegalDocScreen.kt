package com.joker.defthand.feature.common.impl.view

import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.webkit.WebView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.button.AppButtonStyle
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.feature.common.impl.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.base.state.BaseNetWorkUiState
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.feature.common.api.navigation.CommonNavigator
import com.joker.defthand.feature.common.api.navigation.CommonRoutes
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.feature.common.impl.viewmodel.LegalDocViewModel
import io.github.suqi8.coui.kmp.basic.CircularProgressIndicator

/**
 * 协议与隐私政策页面路由入口。
 *
 * 路由只携带参数键，正文由服务端参数配置下发，页面负责按状态渲染富文本。
 *
 * @param navKey 页面路由参数，携带参数键
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
internal fun LegalDocRoute(
    navKey: CommonRoutes.LegalDoc,
    viewModel: LegalDocViewModel = hiltViewModel<
        LegalDocViewModel,
        LegalDocViewModel.Factory,
        >(
        creationCallback = { factory -> factory.create(navKey) },
    ),
) {
    // 正文加载状态：加载中、失败或富文本内容。
    val uiState by viewModel.uiState.collectAsState()

    LegalDocScreen(
        documentKey = navKey.key,
        uiState = uiState,
        onBack = { navigateBack() },
        onRetry = viewModel::retryRequest,
    )
}

/**
 * 协议与隐私政策页面骨架。
 *
 * @param documentKey 参数键，决定页面标题
 * @param uiState 正文加载状态
 * @param onBack 返回回调
 * @param onRetry 重试回调
 * @author Joker.X
 */
@Composable
internal fun LegalDocScreen(
    documentKey: String,
    uiState: BaseNetWorkUiState<String> = BaseNetWorkUiState.Success(PREVIEW_HTML),
    onBack: () -> Unit = {},
    onRetry: () -> Unit = {},
) {
    // 页面标题由参数键决定，未知键按用户协议处理。
    val titleResId = if (documentKey == CommonNavigator.PRIVACY_POLICY_KEY) {
        R.string.legal_title_privacy_policy
    } else {
        R.string.legal_title_user_agreement
    }

    AppScaffold(
        titleText = stringResource(titleResId),
        onBackClick = onBack,
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        LegalDocContent(
            uiState = uiState,
            paddingValues = paddingValues,
            onRetry = onRetry,
        )
    }
}

/**
 * 协议页面内容。
 *
 * 加载中显示进度，失败显示错误与重试，成功后把富文本交给 WebView 渲染。
 *
 * @param uiState 正文加载状态
 * @param paddingValues 页面内边距
 * @param onRetry 重试回调
 * @author Joker.X
 */
@Composable
private fun LegalDocContent(
    uiState: BaseNetWorkUiState<String>,
    paddingValues: PaddingValues,
    onRetry: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues),
    ) {
        when (uiState) {
            is BaseNetWorkUiState.Loading -> CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
            )

            is BaseNetWorkUiState.Error -> LegalDocErrorContent(
                message = uiState.message,
                onRetry = onRetry,
                modifier = Modifier.align(Alignment.Center),
            )

            is BaseNetWorkUiState.Success -> LegalHtmlContent(html = uiState.data)
        }
    }
}

/**
 * 协议正文渲染。
 *
 * 服务端只下发正文片段，这里补齐基础排版与深浅色配色后交给 WebView，
 * 正文为空时按加载失败处理。
 *
 * @param html 富文本正文
 * @author Joker.X
 */
@Composable
private fun LegalHtmlContent(html: String) {
    // 深色模式下正文使用浅色文字，避免透明背景上不可读。
    val configuration = LocalConfiguration.current
    val isDark = configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
        Configuration.UI_MODE_NIGHT_YES
    val textColor = if (isDark) "#E8E8E8" else "#1A1A1A"
    val linkColor = if (isDark) "#7AB2FF" else "#0A66C2"
    val styledHtml = remember(html, textColor, linkColor) {
        buildStyledHtml(html = html, textColor = textColor, linkColor = linkColor)
    }

    var webView by remember { mutableStateOf<WebView?>(null) }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            WebView(context).apply {
                setBackgroundColor(AndroidColor.TRANSPARENT)
                settings.javaScriptEnabled = false
                settings.domStorageEnabled = false
                settings.builtInZoomControls = false
                settings.displayZoomControls = false
                loadDataWithBaseURL(null, styledHtml, "text/html", "utf-8", null)
                webView = this
            }
        },
        update = { view ->
            // 主题或正文变化时重新加载，避免重复刷新同一份内容。
            if (view.tag != styledHtml) {
                view.tag = styledHtml
                view.loadDataWithBaseURL(null, styledHtml, "text/html", "utf-8", null)
            }
        },
    )

    DisposableEffect(Unit) {
        onDispose {
            webView?.stopLoading()
            webView?.destroy()
            webView = null
        }
    }
}

/**
 * 加载失败内容。
 *
 * @param message 失败原因，为空时使用缺省文案
 * @param onRetry 重试回调
 * @param modifier 布局修饰符
 * @author Joker.X
 */
@Composable
private fun LegalDocErrorContent(
    message: String?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = SpaceHorizontalMedium),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
    ) {
        AppText(
            text = message?.takeIf { it.isNotBlank() }
                ?: stringResource(R.string.legal_load_failed),
        )
        AppButton(text = stringResource(R.string.legal_retry), onClick = onRetry, style = AppButtonStyle.OUTLINED)
    }
}

/**
 * 为服务端富文本片段补齐基础排版与配色。
 *
 * @param html 富文本正文
 * @param textColor 正文颜色
 * @param linkColor 链接颜色
 * @return 可直接交给 WebView 的完整 HTML
 * @author Joker.X
 */
private fun buildStyledHtml(html: String, textColor: String, linkColor: String): String {
    val style = """
        <style>
        html,body{margin:0;padding:16px;background:transparent;color:$textColor;
        font-size:15px;line-height:1.75;-webkit-text-size-adjust:100%;word-break:break-word;}
        h1,h2,h3,h4{font-size:17px;margin:16px 0 8px;color:$textColor;}
        p{margin:8px 0;}
        ul,ol{padding-left:20px;margin:8px 0;}
        a{color:$linkColor;}
        img{max-width:100%;height:auto;}
        </style>
    """.trimIndent()
    return style + html
}

/** 预览用正文片段。 */
private const val PREVIEW_HTML =
    "<h3>用户协议</h3><p>这是预览用正文，运行时由服务端参数配置下发。</p>"

/**
 * 协议页面浅色预览。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun LegalDocScreenPreview() {
    AppTheme {
        LegalDocScreen(documentKey = CommonNavigator.USER_AGREEMENT_KEY)
    }
}

/**
 * 协议页面深色预览。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun LegalDocScreenDarkPreview() {
    AppTheme {
        LegalDocScreen(documentKey = CommonNavigator.PRIVACY_POLICY_KEY)
    }
}
