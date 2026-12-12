package com.joker.defthand.feature.ai.impl.view

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.ShapeCircle
import com.joker.defthand.core.designsystem.theme.SizeIconInline
import com.joker.defthand.core.designsystem.theme.SizeTopBarControl
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXSmall
import com.joker.defthand.core.designsystem.theme.SpaceIndicator
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.impl.runtime.browser.BrowserSnapshot
import com.joker.defthand.feature.ai.impl.runtime.browser.browserPageLayers
import io.github.suqi8.coui.kmp.basic.LinearProgressIndicator

/** 工具栏行高：控件高度加上下各一个最小垂直间距。 */
private val BrowserToolbarHeight = SizeTopBarControl + SpaceVerticalXSmall

/** 地址胶囊高度，与工具栏按钮同高。 */
private val BrowserAddressCapsuleHeight = SizeTopBarControl

/** 工具栏按钮点击区域边长，工具栏与按钮文件共用。 */
internal val BrowserToolbarButtonSize = SizeTopBarControl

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
 * 浏览器自绘工具栏。
 *
 * 整页只有这一行导航：返回、历史后退与前进、地址胶囊、刷新或停止、更多操作。
 * 状态栏与横向安全区由工具栏自身消费，页面内容由脚手架从工具栏下方开始布局，因此网页不会被系统栏遮挡。
 *
 * @param snapshot 页面快照
 * @param address 地址输入值
 * @param focused 地址是否处于编辑态
 * @param actionPending 用户动作是否进行中
 * @param actions 导航与清理动作
 * @param onAddressChange 地址变化回调
 * @param onFocusChange 编辑态变化回调
 * @param onSubmit 提交地址回调
 * @param onOpenExternal 在外部应用打开回调
 * @author Joker.X
 */
@Composable
internal fun BrowserToolbar(
    snapshot: BrowserSnapshot,
    address: TextFieldValue,
    focused: Boolean,
    actionPending: Boolean,
    actions: BrowserToolbarActions,
    onAddressChange: (TextFieldValue) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    onSubmit: () -> Unit,
    onOpenExternal: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppColors.surface)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(BrowserToolbarHeight)
                .padding(horizontal = SpaceHorizontalXSmall),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 返回与其它页面一致：直接离开浏览器页，不参与历史导航；动作进行中也可以离开。
            BrowserControlButton(
                iconRes = CoreRes.drawable.ic_tabler_chevron_left,
                description = stringResource(AiImplRes.string.ai_browser_exit),
                enabled = true,
                onClick = actions.onExit,
            )
            AnimatedVisibility(
                visible = !focused,
                enter = fadeIn() + expandHorizontally(),
                exit = fadeOut() + shrinkHorizontally(),
            ) {
                Row {
                    BrowserControlButton(
                        iconRes = AiImplRes.drawable.ic_tabler_arrow_left,
                        description = stringResource(AiImplRes.string.ai_browser_back),
                        enabled = snapshot.canGoBack && !actionPending,
                        onClick = actions.onGoBack,
                    )
                    BrowserControlButton(
                        iconRes = AiImplRes.drawable.ic_tabler_arrow_right,
                        description = stringResource(AiImplRes.string.ai_browser_forward),
                        enabled = snapshot.canGoForward && !actionPending,
                        onClick = actions.onGoForward,
                    )
                }
            }
            BrowserAddressCapsule(
                modifier = Modifier.weight(1f),
                snapshot = snapshot,
                address = address,
                focused = focused,
                actionPending = actionPending,
                onAddressChange = onAddressChange,
                onFocusChange = onFocusChange,
                onSubmit = onSubmit,
            )
            AnimatedVisibility(
                visible = !focused,
                enter = fadeIn() + expandHorizontally(),
                exit = fadeOut() + shrinkHorizontally(),
            ) {
                BrowserRefreshButton(
                    loading = snapshot.isLoading,
                    enabled = snapshot.available && (snapshot.isLoading || !actionPending),
                    onClick = if (snapshot.isLoading) actions.onStop else actions.onReload,
                )
            }
            BrowserOverflowMenu(
                openExternalEnabled = !actionPending &&
                    (snapshot.url.startsWith("http://") || snapshot.url.startsWith("https://")),
                closePageEnabled = snapshot.available && !actionPending,
                clearDataEnabled = !actionPending,
                onOpenExternal = onOpenExternal,
                onClosePage = actions.onClosePage,
                onClearData = actions.onClearData,
    
        )
    }
        // 进度条画在工具栏内：原生 WebView 会盖住 Compose 内容，画在页面区域里的进度条不可见。
        if (browserPageLayers(snapshot).showProgress) {
            LinearProgressIndicator(
                progress = snapshot.progress.coerceIn(0, 100) / 100f,
                height = SpaceIndicator,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter),
            )
        }
    }
}

/**
 * 地址胶囊。
 *
 * 非编辑态只显示主机名与站点安全标识，进入编辑态时由页面把完整地址写入输入值；
 * 提交按钮固定在胶囊右端，只在编辑态出现，输入与图标动画都不改变网页布局尺寸。
 *
 * @param modifier 修饰符，由工具栏分配剩余宽度
 * @param snapshot 页面快照
 * @param address 地址输入值
 * @param focused 地址是否处于编辑态
 * @param actionPending 用户动作是否进行中
 * @param onAddressChange 地址变化回调
 * @param onFocusChange 编辑态变化回调
 * @param onSubmit 提交地址回调
 * @author Joker.X
 */
@Composable
private fun BrowserAddressCapsule(
    modifier: Modifier = Modifier,
    snapshot: BrowserSnapshot,
    address: TextFieldValue,
    focused: Boolean,
    actionPending: Boolean,
    onAddressChange: (TextFieldValue) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    onSubmit: () -> Unit,
) {
    val addressLabel = stringResource(AiImplRes.string.ai_browser_address_placeholder)
    Row(
        modifier = modifier
            .padding(horizontal = SpaceHorizontalXSmall)
            .height(BrowserAddressCapsuleHeight)
            .clip(ShapeCircle)
            .background(AppColors.surfaceContainerHigh)
            .padding(start = SpaceHorizontalMedium, end = SpaceHorizontalXSmall),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CommonIcon(
            resId = if (snapshot.url.startsWith("https://")) {
                AiImplRes.drawable.ic_tabler_lock
            } else {
                AiImplRes.drawable.ic_tabler_world
            },
            contentDescription = null,
            size = SizeIconInline,
            tint = AppColors.onSurfaceVariantSummary,
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = SpaceHorizontalSmall),
            contentAlignment = Alignment.CenterStart,
        ) {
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
                    .semantics { contentDescription = addressLabel }
                    .onFocusChanged { state -> onFocusChange(state.isFocused) },
            )
        }
        BrowserSubmitAction(
            focused = focused,
            canSubmit = address.text.isNotBlank() && !actionPending,
            onSubmit = onSubmit,
        )
    }
}