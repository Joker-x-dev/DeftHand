package com.joker.defthand.feature.ai.impl.view

import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.navigation.AiRoutes
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.component.BrowserWebViewHost
import com.joker.defthand.feature.ai.impl.runtime.browser.BrowserAddressResolver
import com.joker.defthand.feature.ai.impl.runtime.browser.BrowserSnapshot
import com.joker.defthand.feature.ai.impl.runtime.browser.browserPageLayers
import com.joker.defthand.feature.ai.impl.viewmodel.BrowserViewModel

/**
 * Agent 浏览器页路由入口。
 *
 * 会话键来自路由参数：Agent 拉起时是当前对话标识，侧边栏与设置页是当前对话或手动浏览会话。
 * 页面只转发导航与数据清理操作，动作占用阶段的重复点击由 ViewModel 忽略。
 *
 * @param navKey 导航参数，携带浏览器会话键
 * @param viewModel 浏览器页 ViewModel
 * @author Joker.X
 */
@Composable
internal fun BrowserRoute(
    navKey: AiRoutes.Browser,
    viewModel: BrowserViewModel = hiltViewModel<BrowserViewModel, BrowserViewModel.Factory>(
        creationCallback = { factory -> factory.create(navKey.sessionKey) },
    ),
) {
    // 会话页面快照：地址、主机名、标题、加载状态与前进后退能力。
    val snapshot by viewModel.snapshot.collectAsState()
    // 用户动作占用状态：为 true 时忽略重复点击。
    val actionPending by viewModel.actionPending.collectAsState()
    BrowserScreen(
        snapshot = snapshot,
        actionPending = actionPending,
        actions = BrowserToolbarActions(
            onExit = { navigateBack() },
            onGoBack = viewModel::goBack,
            onGoForward = viewModel::goForward,
            onReload = viewModel::reload,
            onStop = viewModel::stop,
            onClosePage = viewModel::closePage,
            onClearData = {
                AppDialogState.confirm(
                    title = AppDialogState.resolveString(AiImplRes.string.ai_browser_clear_data),
                    summary = AppDialogState.resolveString(AiImplRes.string.ai_browser_clear_data_summary),
                    confirmText = AppDialogState.resolveString(AiImplRes.string.ai_browser_clear_data),
                    // 清除数据属于危险操作，确认按钮使用 COUI 错误色。
                    destructive = true,
                    onConfirm = viewModel::clearBrowsingData,
                )
            },
        ),
        onNavigate = viewModel::navigate,
        webViewHost = { visible, modifier ->
            BrowserWebViewHost(
                session = viewModel.session,
                modifier = modifier,
                visible = visible,
            )
        },
    )
}

/**
 * 浏览器页骨架。
 *
 * 顶部只有一行自绘工具栏，页面内容从工具栏下方开始；WebView 宿主在整个页面组合期间常驻，
 * 空态与加载态是覆盖在宿主之上的遮罩，不会替换或重建宿主。
 *
 * @param snapshot 页面快照
 * @param actionPending 用户动作是否进行中
 * @param actions 工具栏动作
 * @param onNavigate 地址栏导航回调
 * @param webViewHost 页面内容挂载槽，参数为画面可见性与修饰符；预览传入占位内容，不创建 WebView
 * @author Joker.X
 */
@Composable
internal fun BrowserScreen(
    snapshot: BrowserSnapshot = BrowserSnapshot(),
    actionPending: Boolean = false,
    actions: BrowserToolbarActions = BrowserToolbarActions.NoOp,
    onNavigate: (String) -> Unit = {},
    webViewHost: @Composable (Boolean, Modifier) -> Unit = { visible, modifier ->
        BrowserPagePlaceholder(modifier, visible)
    },
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val noExternalAppMessage = stringResource(AiImplRes.string.ai_browser_no_external_app)
    var address by remember { mutableStateOf(TextFieldValue("")) }
    var addressFocused by remember { mutableStateOf(false) }
    // 页面错误只做轻提示，不在页面内占用常驻空间。
    val errorMessage = snapshot.error?.let { reason ->
        stringResource(AiImplRes.string.ai_browser_error, reason)
    }
    LaunchedEffect(errorMessage) {
        errorMessage?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
    // 进入编辑时还原完整地址并把光标放到末尾，便于用户直接改写。
    LaunchedEffect(addressFocused) {
        if (addressFocused) {
            address = TextFieldValue(snapshot.url, TextRange(0, snapshot.url.length))
        }
    }
    // 非编辑态只显示主机名；地址或主机名变化时同步刷新显示值。
    LaunchedEffect(snapshot.host, snapshot.url, addressFocused) {
        if (!addressFocused) {
            address = TextFieldValue(snapshot.host.ifBlank { snapshot.url })
        }
    }

    fun submitAddress() {
        val input = address.text.trim()
        // 未修改时按当前地址重新加载，修改后交给地址解析器补全 scheme。
        val target = if (input.isNotBlank() && input == snapshot.url) {
            snapshot.url.takeIf { value -> value.isNotBlank() }
        } else {
            BrowserAddressResolver.resolve(input)
        } ?: return
        focusManager.clearFocus()
        keyboard?.hide()
        onNavigate(target)
    }

    AppScaffold(
        // 页面顶部只有自绘工具栏，不再叠加标题栏。
        titleText = null,
        showBackIcon = false,
        useLargeTopBar = false,
        blurEnabled = false,
        contentShouldConsumePadding = true,
        topBar = {
            BrowserToolbar(
                snapshot = snapshot,
                address = address,
                focused = addressFocused,
                actionPending = actionPending,
                actions = actions,
                onAddressChange = { value -> address = value },
                onFocusChange = { focused -> addressFocused = focused },
                onSubmit = ::submitAddress,
                onOpenExternal = {
                    if (snapshot.url.startsWith("http://") || snapshot.url.startsWith("https://")) {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, snapshot.url.toUri()))
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(context, noExternalAppMessage, Toast.LENGTH_SHORT).show()
                        }
                    }
                },
            )
        },
    ) { paddingValues ->
        BrowserContent(
            contentPadding = paddingValues,
            snapshot = snapshot,
            webViewHost = webViewHost,
        )
    }
}

/**
 * 浏览器页内容。
 *
 * 宿主常驻是页面的结构约束：WebView 在这一层只组合一次，快照任何字段变化都只切换遮罩。
 * 空态遮罩盖住尚未加载的宿主，可见性交给宿主自己处理；加载进度画在工具栏里，
 * 因为原生 WebView 会绘制在 Compose 内容之上，画在宿主上方的进度条会被它挡住。
 *
 * @param contentPadding 页面安全区边距，顶部已包含工具栏高度
 * @param snapshot 页面快照
 * @param webViewHost 页面内容挂载槽，由页面传入可见性
 * @author Joker.X
 */
@Composable
private fun BrowserContent(
    contentPadding: PaddingValues,
    snapshot: BrowserSnapshot,
    webViewHost: @Composable (Boolean, Modifier) -> Unit,
) {
    val layers = browserPageLayers(snapshot)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
    ) {
        // 宿主常驻分支：图层模型对任何快照都返回 true，因此这里不会把 WebView 移出组合。
        // 空态只通过可见性传入，宿主本身始终在组合中。
        if (layers.pageHostMounted) {
            webViewHost(!layers.showEmptyHint, Modifier.fillMaxSize())
        }
        if (layers.showEmptyHint) {
            BrowserEmptyHint(Modifier.fillMaxSize())
        }
    }
}

/**
 * 空态遮罩。
 *
 * 覆盖在宿主之上而不是替换宿主：页面一旦加载过，遮罩消失时 WebView 内容已经就绪，
 * 因此不会出现空白跳变。遮罩使用不透明背景，避免透出宿主里的旧画面。
 *
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
private fun BrowserEmptyHint(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .background(AppColors.surface)
            .padding(horizontal = SpaceHorizontalMedium),
        contentAlignment = Alignment.Center,
    ) {
        AppText(
            text = stringResource(AiImplRes.string.ai_browser_empty),
            level = AppTextLevel.SECONDARY,
            color = AppColors.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * 预览占位。
 *
 * 预览不创建 WebView，用一段说明代替宿主内容。
 *
 * @param modifier 修饰符
 * @param visible 是否可见；与真实宿主保持同一套可见性约定
 * @author Joker.X
 */
@Composable
private fun BrowserPagePlaceholder(modifier: Modifier = Modifier, visible: Boolean = true) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        if (visible) {
            AppText(
                text = stringResource(AiImplRes.string.ai_browser_preview_placeholder),
                level = AppTextLevel.LABEL,
                color = AppColors.onSurfaceVariantSummary,
            )
        }
    }
}

/**
 * 浏览器页浅色预览（空页面）。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun BrowserScreenPreview() {
    AppTheme {
        BrowserScreen(snapshot = BrowserSnapshot(available = false, isLoading = false))
    }
}

/**
 * 浏览器页深色预览（加载中，可后退）。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun BrowserScreenPreviewDark() {
    AppTheme(darkTheme = true) {
        BrowserScreen(
            snapshot = BrowserSnapshot(
                available = true,
                url = "https://example.com/article",
                host = "example.com",
                title = "Example article",
                isLoading = true,
                progress = 42,
                canGoBack = true,
            ),
        )
    }
}
