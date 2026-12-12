package com.joker.defthand.core.ui.component.search

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.ui.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreview
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.ui.component.text.AppText
import io.github.suqi8.coui.kmp.basic.InputField
import io.github.suqi8.coui.kmp.basic.SearchBar
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 页面统一搜索栏。
 *
 * 基于 Miuix `SearchBar` 与 `InputField` 封装，供各页面搜索场景复用，
 * 展开后可在 `content` 中展示搜索结果或建议。
 *
 * 展开时在输入框右侧提供「取消」入口，点击清空关键词并收起，与 Miuix 首页搜索框的行为一致。
 *
 * 页面左右内边距已由 `MiuixPageLazyColumn` 统一提供，因此 `insideMargin` 默认不设置左右边距，
 * 避免出现重复的左右留白。
 *
 * 传入 [expanded] 时展开态由调用方持有：收起动作通过 [onDismiss] 通知调用方，
 * 关键词清空仍由本组件完成。
 *
 * @param query 当前搜索关键词
 * @param onQueryChange 搜索关键词变更回调
 * @param searchHintResId 搜索框占位文案资源 ID
 * @param modifier 修饰符
 * @param insideMargin 搜索栏内部边距
 * @param onSearch 提交搜索回调
 * @param expanded 受控展开态；为 null 时由组件内部维护
 * @param onDismiss 收起请求回调，受控模式下替换内部收起逻辑
 * @param showCancelAction 是否展示右侧「取消」入口；调用方有独立收起入口时传 false
 * @param content 展开时展示的搜索内容
 * @author Joker.X
 */
@Composable
fun AppSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    @StringRes searchHintResId: Int,
    modifier: Modifier = Modifier,
    insideMargin: DpSize = DpSize(0.dp, 0.dp),
    onSearch: (String) -> Unit = {},
    expanded: Boolean? = null,
    onDismiss: () -> Unit = {},
    showCancelAction: Boolean = true,
    content: @Composable () -> Unit = {},
) {
    // 受控模式下展开态来自调用方，非受控模式下由组件内部维护。
    var internalExpanded by remember { mutableStateOf(false) }
    val isExpanded = expanded ?: internalExpanded
    val setExpanded: (Boolean) -> Unit = { target ->
        if (expanded == null) {
            internalExpanded = target
        } else if (!target) {
            onDismiss()
        }
    }
    val hint = stringResource(searchHintResId)
    val cancelText = stringResource(CoreRes.string.action_cancel)
    SearchBar(
        // 展开时右侧展示取消入口，点击清空关键词并收起
        outsideEndAction = if (showCancelAction) {
            {
                AppText(
                    text = cancelText,
                    modifier = Modifier
                        // 与输入框之间保留横向留白：搜索栏 insideMargin 为 0 时，间距由取消入口补齐
                        .padding(start = SpaceHorizontalMedium, end = SpaceHorizontalMedium)
                        .clickable(
                            interactionSource = null,
                            indication = null,
                            onClick = {
                                onQueryChange("")
                                setExpanded(false)
                            },
                        ),
                    style = AppTextStyles.title4,
                    color = AppColors.primary,
                )
            }
        } else {
            null
        },
        inputField = {
            InputField(
                query = query,
                onQueryChange = onQueryChange,
                onSearch = onSearch,
                expanded = isExpanded,
                onExpandedChange = setExpanded,
                label = hint,
            )
        },
        expanded = isExpanded,
        onExpandedChange = setExpanded,
        modifier = modifier.fillMaxWidth(),
        insideMargin = insideMargin,
    ) {
        content()
    }
}

/**
 * 搜索栏浅色预览。
 *
 * @author Joker.X
 */
@ComponentPreview
@Composable
private fun AppSearchBarPreview() {
    AppTheme {
        AppSearchBar(
            query = "",
            onQueryChange = {},
            searchHintResId = android.R.string.ok,
        )
    }
}

/**
 * 搜索栏深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun AppSearchBarPreviewDark() {
    AppTheme(darkTheme = true) {
        AppSearchBar(
            query = "抖音",
            onQueryChange = {},
            searchHintResId = android.R.string.ok,
        )
    }
}