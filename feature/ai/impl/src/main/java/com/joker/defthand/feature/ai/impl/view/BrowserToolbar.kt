package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.RadiusLarge
import com.joker.defthand.core.designsystem.theme.SizeIconCompact
import com.joker.defthand.core.designsystem.theme.SizeTopBarControl
import com.joker.defthand.core.designsystem.theme.SpaceDivider
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.loading.AppLinearProgressIndicator
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.impl.runtime.browser.BrowserSnapshot
import com.joker.defthand.feature.ai.impl.runtime.browser.browserPageLayers

/**
 * 浏览器工具栏动作集合。
 *
 * 六个入口按钮与三个菜单项的动作收敛为一个参数，使工具栏形参保持在项目限制内。
 * 动作实例每次组合重建，不参与相等性判断。
 *
 * @param onExit 返回上一级页面
 * @param onGoBack 历史后退
 * @param onGoForward 历史前进
 * @param onReload 刷新
 * @param onStop 停止加载
 * @param onClosePage 关闭页面
 * @param onClearData 清除浏览数据
 * @author Joker.X
 */
internal class BrowserToolbarActions(
    val onExit: () -> Unit,
    val onGoBack: () -> Unit,
    val onGoForward: () -> Unit,
    val onReload: () -> Unit,
    val onStop: () -> Unit,
    val onClosePage: () -> Unit,
    val onClearData: () -> Unit,
) {

    companion object {

        /** 预览用空动作。 */
        val NoOp = BrowserToolbarActions(
            onExit = {},
            onGoBack = {},
            onGoForward = {},
            onReload = {},
            onStop = {},
            onClosePage = {},
            onClearData = {},
        )
    }
}

/**
 * 浏览器顶部工具栏。
 *
 * 标题行沿用项目顶栏的蒙层返回按钮，地址行使用一张全宽卡片组织历史导航、地址输入、
 * 刷新/停止与更多操作，避免多个圆形按钮挤压输入区域。进度条贴在工具栏底边，
 * 不占用正文区域，也不依赖正文图层绘制。
 *
 * @param snapshot 页面快照
 * @param address 地址输入值
 * @param focused 地址是否处于编辑态
 * @param actionPending 用户动作是否进行中
 * @param actions 导航与清理动作
 * @param menuExpanded 更多菜单是否展开
 * @param onMenuExpandedChange 更多菜单展开状态变化回调
 * @param onAddressChange 地址变化回调
 * @param onFocusChange 编辑态变化回调
 * @param onSubmit 提交地址回调
 * @param onOpenExternal 在外部应用打开回调
 * @param focusRequester 地址输入焦点请求器，供空态引导动作聚焦地址栏
 * @author Joker.X
 */
@Composable
internal fun BrowserToolbar(
    snapshot: BrowserSnapshot,
    address: TextFieldValue,
    focused: Boolean,
    actionPending: Boolean,
    actions: BrowserToolbarActions,
    menuExpanded: Boolean,
    onMenuExpandedChange: (Boolean) -> Unit,
    onAddressChange: (TextFieldValue) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    onSubmit: () -> Unit,
    onOpenExternal: () -> Unit,
    focusRequester: FocusRequester,
) {
    val appTitle = stringResource(AiImplRes.string.ai_browser_title)
    val title = when {
        !snapshot.available -> appTitle
        snapshot.title.isNotBlank() -> snapshot.title
        snapshot.host.isNotBlank() -> snapshot.host
        else -> appTitle
    }
    val canGoBack = snapshot.canGoBack && !actionPending
    val canGoForward = snapshot.canGoForward && !actionPending
    val hasPage = snapshot.available
    val httpUrl = snapshot.url.startsWith("http://") || snapshot.url.startsWith("https://")
    val progress = browserPageLayers(snapshot)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppColors.surface)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            ),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                AppRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(SizeTopBarControl)
                        .padding(horizontal = SpaceHorizontalLarge),
                ) {
                    AppIconButton(
                        painter = painterResource(CoreRes.drawable.ic_tabler_chevron_left),
                        contentDescription = stringResource(AiImplRes.string.ai_browser_exit),
                        onClick = actions.onExit,
                        tint = AppColors.onSurface,
                    )
                    AppText(
                        text = title,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = SpaceHorizontalSmall),
                        style = AppTextStyles.headline2,
                        color = AppColors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                AppCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = SpaceHorizontalLarge,
                            end = SpaceHorizontalLarge,
                            top = SpaceVerticalXSmall,
                            bottom = SpaceVerticalMedium,
                        ),
                    cornerRadius = RadiusLarge,
                    insideMargin = PaddingValues(horizontal = SpaceHorizontalXSmall),
                ) {
                    AppRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(SizeTopBarControl),
                    ) {
                        BrowserHistoryButton(
                            iconRes = AiImplRes.drawable.ic_tabler_arrow_left,
                            description = stringResource(AiImplRes.string.ai_browser_back),
                            enabled = canGoBack,
                            onClick = actions.onGoBack,
                        )
                        BrowserHistoryButton(
                            iconRes = AiImplRes.drawable.ic_tabler_arrow_right,
                            description = stringResource(AiImplRes.string.ai_browser_forward),
                            enabled = canGoForward,
                            onClick = actions.onGoForward,
                        )
                        // 分组分隔：历史导航与地址输入位于同一张卡片内，细线只作语义分隔。
                        Box(
                            modifier = Modifier
                                .padding(horizontal = SpaceHorizontalXSmall)
                                .width(SpaceDivider)
                                .height(SizeIconCompact)
                                .background(AppColors.dividerLine),
                        )
                        CommonIcon(
                            resId = when {
                                snapshot.url.startsWith("https://") -> AiImplRes.drawable.ic_tabler_lock
                                else -> AiImplRes.drawable.ic_tabler_world
                            },
                            contentDescription = null,
                            size = SizeIconCompact,
                            tint = if (focused) AppColors.primary else AppColors.onSurfaceVariantSummary,
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = SpaceHorizontalSmall),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            val addressLabel = stringResource(AiImplRes.string.ai_browser_address_placeholder)
                            if (address.text.isEmpty()) {
                                AppText(
                                    text = addressLabel,
                                    level = AppTextLevel.SECONDARY,
                                    color = AppColors.onSurfaceVariantSummary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = address,
                                onValueChange = onAddressChange,
                                singleLine = true,
                                textStyle = AppTextStyles.body2.copy(color = AppColors.onSurface),
                                cursorBrush = SolidColor(AppColors.primary),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Go,
                                ),
                                keyboardActions = KeyboardActions(onGo = { onSubmit() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                                    .semantics { contentDescription = addressLabel }
                                    .onFocusChanged { state -> onFocusChange(state.isFocused) },
                            )
                        }
                        if (focused) {
                            BrowserSubmitAction(
                                canSubmit = address.text.isNotBlank() && !actionPending,
                                onSubmit = onSubmit,
                            )
                        } else {
                            BrowserRefreshButton(
                                loading = snapshot.isLoading,
                                enabled = hasPage && (snapshot.isLoading || !actionPending),
                                onClick = if (snapshot.isLoading) actions.onStop else actions.onReload,
                            )
                        }
                        BrowserOverflowMenu(
                            expanded = menuExpanded,
                            onExpandedChange = onMenuExpandedChange,
                            openExternalEnabled = !actionPending && httpUrl,
                            closePageEnabled = hasPage && !actionPending,
                            clearDataEnabled = !actionPending,
                            onOpenExternal = {
                                onMenuExpandedChange(false)
                                onOpenExternal()
                            },
                            onClosePage = {
                                onMenuExpandedChange(false)
                                actions.onClosePage()
                            },
                            onClearData = {
                                onMenuExpandedChange(false)
                                actions.onClearData()
                            },
                        )
                    }
                }
            }
            // 进度指示器位于工具栏底边，不出界进入正文区域。
            if (progress.showProgress) {
                AppLinearProgressIndicator(
                    progress = snapshot.progress.coerceIn(0, 100) / 100f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter),
                )
            }
        }
    }
}
