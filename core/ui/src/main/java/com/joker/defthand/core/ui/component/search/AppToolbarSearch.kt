package com.joker.defthand.core.ui.component.search

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconPage
import com.joker.defthand.core.state.LocalAppSettings
import io.github.suqi8.coui.kmp.basic.CancelButton
import io.github.suqi8.coui.kmp.basic.InputField
import io.github.suqi8.coui.kmp.basic.SearchBar
import io.github.suqi8.coui.kmp.basic.ToolbarFloatingSearchBar
import io.github.suqi8.coui.kmp.basic.ToolbarSearchAnchor
import io.github.suqi8.coui.kmp.basic.ToolbarSearchState
import io.github.suqi8.coui.kmp.basic.rememberToolbarSearchState
import io.github.suqi8.coui.kmp.basic.toolbarSearchEntry
import io.github.suqi8.coui.kmp.basic.toolbarSearchItem
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 顶部栏工具栏搜索状态。
 *
 * 封装 COUI [ToolbarSearchState]，向业务页面暴露展开状态、标题淡出系数与展开/收起操作，
 * 业务层无需直接依赖 COUI 组件类型。
 *
 * @param delegate COUI 工具栏搜索状态
 * @author Joker.X
 */
@Stable
class AppToolbarSearchState internal constructor(
    internal val delegate: ToolbarSearchState,
) {
    /** 搜索框是否处于展开状态。 */
    val expanded: Boolean
        get() = delegate.expanded

    /** 顶部栏标题随搜索框展开淡出的透明度系数，取值范围 0f..1f。 */
    val toolbarTitleAlpha: Float
        get() = delegate.toolbarTitleAlpha

    /** 展开搜索框。 */
    fun expand() {
        delegate.expand()
    }

    /** 收起搜索框。 */
    fun collapse() {
        delegate.collapse()
    }
}

/**
 * 创建并保存工具栏搜索状态。
 *
 * 状态通过 COUI 内部 Saver 在配置变化后恢复展开态。
 *
 * @param initiallyExpanded 初始是否展开
 * @return 工具栏搜索状态
 * @author Joker.X
 */
@Composable
fun rememberAppToolbarSearchState(initiallyExpanded: Boolean = false): AppToolbarSearchState {
    val delegate = rememberToolbarSearchState(initiallyExpanded)
    return remember(delegate) { AppToolbarSearchState(delegate) }
}

/**
 * 标记工具栏搜索入口图标。
 *
 * 入口图标在搜索框展开时按 COUI 动效缩小并淡出，收起后恢复，仅应用于触发 [expand] 的图标按钮。
 *
 * @param state 工具栏搜索状态
 * @return 附加工具栏搜索入口行为的修饰符
 * @author Joker.X
 */
fun Modifier.appToolbarSearchEntry(state: AppToolbarSearchState): Modifier =
    toolbarSearchEntry(state.delegate)

/**
 * 标记顶部栏其余操作项。
 *
 * 非搜索入口的顶部栏图标在搜索框展开时随工具栏一起淡出并缩小，收起后恢复。
 *
 * @param state 工具栏搜索状态
 * @return 附加顶部栏操作淡出行为的修饰符
 * @author Joker.X
 */
fun Modifier.appToolbarSearchItem(state: AppToolbarSearchState): Modifier =
    toolbarSearchItem(state.delegate)

/**
 * 顶部栏工具栏搜索输入框。
 *
 * 基于 COUI [SearchBar] 与 [InputField] 封装，配合 [AppToolbarSearchState] 使用：
 * 搜索框从顶部栏搜索图标展开，输入框右侧提供取消入口，点击清空关键词并收起。
 * 材质效果跟随应用模糊设置，关闭模糊时降级为纯色胶囊。
 *
 * @param state 工具栏搜索状态
 * @param query 当前搜索关键词
 * @param onQueryChange 搜索关键词变更回调
 * @param searchHintResId 搜索框占位文案资源 ID
 * @param modifier 修饰符
 * @param onSearch 提交搜索回调
 * @param showCancelAction 是否展示右侧取消入口
 * @param hints 输入框空态轮播提示词
 * @param material 是否启用材质效果；默认跟随应用模糊设置
 * @author Joker.X
 */
@Composable
fun AppToolbarSearchBar(
    state: AppToolbarSearchState,
    query: String,
    onQueryChange: (String) -> Unit,
    @StringRes searchHintResId: Int,
    modifier: Modifier = Modifier,
    onSearch: (String) -> Unit = {},
    showCancelAction: Boolean = true,
    hints: List<String> = emptyList(),
    material: Boolean = LocalAppSettings.current.enableBlur,
) {
    val hint = stringResource(searchHintResId)
    val cancelText = stringResource(CoreRes.string.action_cancel)
    // 展开态由工具栏搜索状态驱动，输入框与外部取消入口共用同一组展开/收起动作。
    val onExpandedChange: (Boolean) -> Unit = { expanded ->
        if (expanded) {
            state.expand()
        } else {
            state.collapse()
        }
    }
    SearchBar(
        inputField = {
            InputField(
                query = query,
                onQueryChange = onQueryChange,
                onSearch = onSearch,
                expanded = state.expanded,
                onExpandedChange = onExpandedChange,
                label = hint,
                material = material,
                hints = hints,
                // 与顶栏搜索入口使用同一图标资源、尺寸与着色，保证展开前后图标一致。
                leadingIcon = {
                    CommonIcon(
                        resId = CoreRes.drawable.ic_tabler_search,
                        contentDescription = null,
                        modifier = Modifier.padding(start = 8.dp, end = 6.dp),
                        size = SizeIconPage,
                        tint = AppColors.onSurface,
                    )
                },
            )
        },
        onExpandedChange = onExpandedChange,
        modifier = modifier.fillMaxWidth(),
        expanded = state.expanded,
        outsideEndAction = if (showCancelAction) {
            {
                CancelButton(
                    onClick = {
                        onQueryChange("")
                        state.collapse()
                    },
                    text = cancelText,
                    material = material,
                )
            }
        } else {
            null
        },
    ) {}
}

/**
 * 顶部栏工具栏搜索宿主布局。
 *
 * 将顶部栏内容包裹在 [ToolbarSearchAnchor] 中，并把浮动搜索框叠加在其上方，
 * 由 [AppScaffold] 统一接入，业务页面无需自行处理层级与状态栏避让。
 *
 * @param state 工具栏搜索状态
 * @param applyStatusBarPadding 浮动搜索框是否应用状态栏顶部内边距
 * @param searchBar 浮动搜索框内容
 * @param topBar 顶部栏内容
 * @author Joker.X
 */
@Composable
internal fun AppToolbarSearchLayout(
    state: AppToolbarSearchState,
    applyStatusBarPadding: Boolean,
    searchBar: @Composable () -> Unit,
    topBar: @Composable () -> Unit,
) {
    Box {
        ToolbarSearchAnchor(state = state.delegate) {
            topBar()
        }
        ToolbarFloatingSearchBar(
            state = state.delegate,
            modifier = if (applyStatusBarPadding) {
                Modifier.windowInsetsPadding(WindowInsets.statusBars)
            } else {
                Modifier
            },
        ) {
            searchBar()
        }
    }
}

/**
 * 工具栏搜索浅色与深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppToolbarSearchBarPreview() {
    AppTheme {
        val state = rememberAppToolbarSearchState(initiallyExpanded = true)
        AppToolbarSearchBar(
            state = state,
            query = "规则",
            onQueryChange = {},
            searchHintResId = android.R.string.ok,
        )
    }
}
