package com.joker.defthand.core.ui.component.scaffold

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.state.LocalAppSettings
import com.joker.defthand.core.ui.component.text.AppText
import io.github.suqi8.coui.kmp.utils.overScrollVertical
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic

/**
 * 复杂页面统一懒加载滚动布局。
 *
 * 左右默认内边距由组件统一提供，页面内容不再单独叠加水平边距。
 * 底部默认追加系统安全区高度作为内容内边距，使列表最后一项不被小白条或导航栏遮挡，
 * 同时列表背景仍可滚动到屏幕底部，保留系统栏的沉浸效果。
 *
 * @param modifier 页面滚动容器修饰符
 * @param state LazyColumn 滚动状态
 * @param contentPadding Scaffold 提供的安全区边距
 * @param pagePadding 页面统一额外边距
 * @param horizontalPadding 页面左右统一内边距
 * @param verticalArrangement 条目垂直排列方式，默认条目间保留中等垂直间距，可显式传入覆盖
 * @param bottomSafeArea 是否在底部追加系统安全区高度。
 *   顶级页签页面的底部安全区由底部导航栏承担，应传 false。
 * @param edgeSpacing 是否在首尾各留一个空条目。
 *   空条目用于支撑短内容的越界回弹，同时会与相邻条目产生一份条目间距；
 *   抽屉这类需要紧凑上下留白的列表传 false，首尾间距改由 contentPadding 提供。
 * @param content 页面条目内容
 */
@Composable
fun MiuixPageLazyColumn(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(),
    pagePadding: PaddingValues = PaddingValues(),
    horizontalPadding: Dp = SpaceHorizontalMedium,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(SpaceVerticalMedium),
    bottomSafeArea: Boolean = true,
    edgeSpacing: Boolean = true,
    content: LazyListScope.() -> Unit,
) {
    val settings = LocalAppSettings.current
    val layoutDirection = LocalLayoutDirection.current
    // 底部安全区作为内容内边距追加，保证末项可滚动到安全区之上且不裁切列表背景。
    val resolvedSafeArea = if (bottomSafeArea) bottomSafeArea() + SpaceVerticalMedium else 0.dp
    // 合并 Scaffold 安全区边距、页面统一边距与左右默认内边距。
    val resolvedContentPadding = PaddingValues(
        top = contentPadding.calculateTopPadding() + pagePadding.calculateTopPadding(),
        bottom = contentPadding.calculateBottomPadding() +
                pagePadding.calculateBottomPadding() +
                resolvedSafeArea,
        start = contentPadding.calculateLeftPadding(layoutDirection) +
                pagePadding.calculateLeftPadding(layoutDirection) + horizontalPadding,
        end = contentPadding.calculateRightPadding(layoutDirection) +
                pagePadding.calculateRightPadding(layoutDirection) + horizontalPadding,
    )
    LazyColumn(
        modifier = modifier
            // 固定页面滚动视口，保证短内容也能参与顶部栏嵌套滚动和越界回弹。
            .fillMaxSize()
            .then(if (settings.enableScrollEndHaptic) Modifier.scrollEndHaptic() else Modifier)
            .overScrollVertical(),
        state = state,
        userScrollEnabled = true,
        contentPadding = resolvedContentPadding,
        verticalArrangement = verticalArrangement,
        content = {
            if (edgeSpacing) item { }
            content()
            if (edgeSpacing) item { }
        },
    )
}

/**
 * 页面列表预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun MiuixPageLazyColumnPreview() {
    AppTheme {
        MiuixPageLazyColumn {
            items(items = listOf("列表项一", "列表项二", "列表项三")) { item ->
                AppText(text = item)
            }
        }
    }
}