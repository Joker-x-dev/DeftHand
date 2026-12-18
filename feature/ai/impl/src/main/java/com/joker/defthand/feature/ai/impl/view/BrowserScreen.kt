package com.joker.defthand.feature.ai.impl.view

import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.empty.Empty
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.empty.EmptyNetwork
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.navigation.AiRoutes
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.component.BrowserWebViewHost
import com.joker.defthand.feature.ai.impl.runtime.browser.BrowserAddressResolver
import com.joker.defthand.feature.ai.impl.runtime.browser.BrowserPageStage
import com.joker.defthand.feature.ai.impl.runtime.browser.BrowserSnapshot
import com.joker.defthand.feature.ai.impl.runtime.browser.browserErrorIsNetwork
import com.joker.defthand.feature.ai.impl.runtime.browser.browserPageHostVisible
import com.joker.defthand.feature.ai.impl.runtime.browser.browserPageLayers
import com.joker.defthand.feature.ai.impl.runtime.browser.browserPageStage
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
 * 页面由紧凑标题栏、地址工具卡片和正文组成；WebView 宿主在整个组合期间常驻，
 * 空态、加载态与错误态是独占正文区域的不透明状态层，只切换宿主可见性，不重建 WebView。
 * 正文区域消费 Scaffold 内边距后再处理输入法内边距，软键盘弹出时不会遮挡地址栏与空态操作。
 *
 * @param snapshot 页面快照
 * @param actionPending 用户动作是否进行中
 * @param actions 工具栏动作
 * @param onNavigate 地址栏导航回调
 * @param webViewHost 页面内容挂载槽，参数为画面可见性与修饰符；预览传入占位内容，不创建 WebView
 * @param initiallyEditing 预览用初始编辑态，正式页面由焦点变化驱动
 * @param initiallyMenuExpanded 预览用初始菜单展开态，正式页面由点击驱动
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
    initiallyEditing: Boolean = false,
    initiallyMenuExpanded: Boolean = false,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val noExternalAppMessage = stringResource(AiImplRes.string.ai_browser_no_external_app)
    val focusRequester = remember { FocusRequester() }
    // 地址输入值：非编辑态显示主机名，进入编辑态后还原为完整地址。
    var address by remember { mutableStateOf(TextFieldValue("")) }
    // 地址是否处于编辑态，由输入框焦点回调驱动。
    var addressFocused by remember { mutableStateOf(initiallyEditing) }
    // 更多菜单展开态提升到页面，便于预览完整展开效果并统一收起时机。
    var menuExpanded by remember { mutableStateOf(initiallyMenuExpanded) }
    // 预览用编辑态在首帧后请求真实焦点，使输入框焦点回调进入编辑分支。
    LaunchedEffect(initiallyEditing) {
        if (initiallyEditing) {
            runCatching { focusRequester.requestFocus() }
        }
    }
    // 进入编辑时还原完整地址并把光标放到末尾，便于直接改写。
    LaunchedEffect(addressFocused) {
        if (addressFocused) {
            address = TextFieldValue(snapshot.url, TextRange(snapshot.url.length))
        }
    }
    // 非编辑态只显示主机名；地址、主机名或编辑态变化时同步显示值。
    LaunchedEffect(snapshot.host, snapshot.url, addressFocused) {
        if (!addressFocused) {
            address = TextFieldValue(snapshot.host.ifBlank { snapshot.url })
        }
    }
    // 地址输入获得焦点时收起操作菜单，避免弹层遮挡键盘下方的可用操作。
    LaunchedEffect(addressFocused) {
        if (addressFocused) {
            menuExpanded = false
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
                menuExpanded = menuExpanded,
                onMenuExpandedChange = { expanded -> menuExpanded = expanded },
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
                focusRequester = focusRequester,
            )
        },
    ) { paddingValues ->
        BrowserContent(
            contentPadding = paddingValues,
            snapshot = snapshot,
            actionPending = actionPending,
            actions = actions,
            onRequestEdit = { focusRequester.requestFocus() },
            webViewHost = webViewHost,
        )
    }
}

/**
 * 浏览器页正文。
 *
 * 宿主常驻是页面的结构约束：WebView 在这一层始终只组合一次，快照字段变化只切换宿主可见性与
 * 状态层；空态、加载与错误视图均使用不透明表面独占正文区域，不叠加在可见网页之上。
 * 正文先消费 Scaffold 内边距再追加输入法内边距，键盘出现时剩余正文高度仍可容纳操作入口。
 *
 * @param contentPadding 页面安全区边距，顶部已包含工具栏高度
 * @param snapshot 页面快照
 * @param actionPending 用户动作是否进行中
 * @param actions 工具栏动作，供错误态重试
 * @param onRequestEdit 空态引导动作，请求地址栏获得输入焦点
 * @param webViewHost 页面内容挂载槽，由页面传入可见性
 * @author Joker.X
 */
@Composable
private fun BrowserContent(
    contentPadding: PaddingValues,
    snapshot: BrowserSnapshot,
    actionPending: Boolean,
    actions: BrowserToolbarActions,
    onRequestEdit: () -> Unit,
    webViewHost: @Composable (Boolean, Modifier) -> Unit,
) {
    val layers = browserPageLayers(snapshot)
    val stage = browserPageStage(snapshot)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            // Scaffold 已扣除系统栏与顶栏，交给内部继续扣除剩余输入法插入边距。
            .consumeWindowInsets(contentPadding)
            .imePadding(),
    ) {
        // 宿主常驻分支：图层模型对任何快照都返回 true，快照变化不会把 WebView 移出组合。
        if (layers.pageHostMounted) {
            webViewHost(browserPageHostVisible(snapshot), Modifier.fillMaxSize())
        }
        when (stage) {
            BrowserPageStage.EMPTY -> BrowserEmptyState(
                onStartInput = onRequestEdit,
                modifier = Modifier.fillMaxSize(),
            )

            BrowserPageStage.LOADING -> BrowserLoadingState(modifier = Modifier.fillMaxSize())

            BrowserPageStage.ERROR -> BrowserErrorState(
                isNetworkError = browserErrorIsNetwork(snapshot.error),
                // 只有存在可重新加载的页面且没有其它用户动作时提供重试入口。
                onRetry = actions.onReload.takeIf { snapshot.available && !actionPending },
                modifier = Modifier.fillMaxSize(),
            )

            BrowserPageStage.CONTENT -> Unit
        }
    }
}

/**
 * 空态说明。
 *
 * 复用项目缺省态组件，提供网页图标、标题、输入引导与可点击的「输入网址」操作；
 * 操作只请求地址栏焦点，不创建页面或绕过地址解析。背景不透明，避免透出隐藏宿主中的旧画面。
 *
 * @param onStartInput 请求编辑地址回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
private fun BrowserEmptyState(modifier: Modifier = Modifier, onStartInput: () -> Unit) {
    Box(modifier = modifier.background(AppColors.surface)) {
        Empty(
            modifier = Modifier.fillMaxSize(),
            message = AiImplRes.string.ai_browser_empty_title,
            subtitle = AiImplRes.string.ai_browser_empty_subtitle,
            retryButtonText = AiImplRes.string.ai_browser_empty_action,
            icon = AiImplRes.drawable.ic_tabler_world,
            onRetryClick = onStartInput,
        )
    }
}

/**
 * 首个页面加载态。
 *
 * 加载进度由地址栏底部指示器承载，正文展示项目统一的加载视图；不透明背景避免亮暗切换闪烁。
 *
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
private fun BrowserLoadingState(modifier: Modifier = Modifier) {
    Box(modifier = modifier.background(AppColors.surface)) {
        PageLoading()
    }
}

/**
 * 页面错误态。
 *
 * 网络连接类错误使用网络缺省页与无网图标，其余错误使用通用加载失败缺省页；
 * 两类状态文案均来自当前语言的资源，重试沿用原有刷新动作。
 *
 * @param isNetworkError 是否网络连接类错误
 * @param onRetry 重试回调，为空时不展示操作
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
private fun BrowserErrorState(
    isNetworkError: Boolean,
    onRetry: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.background(AppColors.surface)) {
        if (isNetworkError) {
            EmptyNetwork(
                modifier = Modifier.fillMaxSize(),
                onRetryClick = onRetry,
            )
        } else {
            EmptyError(
                modifier = Modifier.fillMaxSize(),
                message = AiImplRes.string.ai_browser_error_title,
                subtitle = AiImplRes.string.ai_browser_error_subtitle,
                retryButtonText = AiImplRes.string.ai_browser_retry,
                onRetryClick = onRetry,
            )
        }
    }
}

/**
 * 预览网页占位。
 *
 * 预览不创建 WebView，用一段静态文章结构模拟已加载网页，检查工具栏与正文之间的空间关系。
 * 占位内容只在预览宿主可见时绘制，与真实宿主共用同一套可见性约定。
 *
 * @param modifier 修饰符
 * @param visible 是否可见
 * @author Joker.X
 */
@Composable
internal fun BrowserPagePlaceholder(modifier: Modifier = Modifier, visible: Boolean = true) {
    if (!visible) return
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AppColors.surface),
    ) {
        AppColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SpaceHorizontalLarge),
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            AppText(
                text = "Example domain",
                level = AppTextLevel.TITLE,
                color = AppColors.onSurface,
                modifier = Modifier.padding(top = SpaceVerticalLarge),
            )
            AppText(
                text = "https://example.com",
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurfaceSecondary,
            )
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppColumn(
                    modifier = Modifier.padding(SpaceVerticalLarge),
                    verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
                ) {
                    AppText(
                        text = "A simple page, rendered for preview",
                        level = AppTextLevel.SUBTITLE,
                        color = AppColors.onSurface,
                    )
                    AppText(
                        text = "This card stands in for the shared WebView. The live page keeps its own view and scroll position beneath the browser toolbar.",
                        level = AppTextLevel.SECONDARY,
                        color = AppColors.onSurfaceContainerVariant,
                    )
                }
            }
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppColumn(
                    modifier = Modifier.padding(SpaceVerticalLarge),
                    verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
                ) {
                    AppText(
                        text = "Reading view",
                        level = AppTextLevel.SUBTITLE,
                        color = AppColors.onSurface,
                    )
                    AppText(
                        text = "The address bar stays compact on narrow screens. On wider windows the toolbar keeps the same order and only gains breathing room.",
                        level = AppTextLevel.SECONDARY,
                        color = AppColors.onSurfaceContainerVariant,
                    )
                }
            }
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
 * 浏览器页深色预览（加载中，有页面与进度）。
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
