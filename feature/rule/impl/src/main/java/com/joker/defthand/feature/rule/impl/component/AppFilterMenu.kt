package com.joker.defthand.feature.rule.impl.component

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreview
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.model.entity.AppGroupOption
import com.joker.defthand.core.model.entity.AppSortOption
import com.joker.defthand.core.ui.component.menu.AppMenuIcon
import com.joker.defthand.core.ui.component.menu.AppDropdownGroup
import com.joker.defthand.core.ui.component.menu.AppDropdownItem
import com.joker.defthand.core.ui.component.menu.AppIconDropdownMenu
import io.github.suqi8.coui.kmp.basic.Scaffold
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 应用列表排序按钮。
 *
 * 基于 [AppIconDropdownMenu] 实现，点击后展开排序方式单选菜单：
 * 按应用名称 / 按最近使用 / 按最近触发，与 gkd 一致。选中后自动收起。
 *
 * 需要 Miuix `Scaffold` 提供弹层宿主，因此只能放在页面脚手架内使用。
 *
 * @param sort 当前排序方式
 * @param onSort 排序方式变更回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
fun AppSortMenuButton(
    sort: AppSortOption,
    onSort: (AppSortOption) -> Unit,
    modifier: Modifier = Modifier,
) {
    AppIconDropdownMenu(
        modifier = modifier,
        group = AppDropdownGroup(
            items = AppSortOption.objects.map { option ->
                AppDropdownItem(
                    text = stringResource(option.labelResId),
                    selected = option == sort,
                    icon = { iconModifier -> AppMenuIcon(appSortIcon(option), iconModifier, option == sort) },
                    onClick = { onSort(option) },
                )
            },
        ),
    ) {
        CommonIcon(
            painter = painterResource(CoreRes.drawable.ic_tabler_arrows_sort),
            contentDescription = stringResource(RuleRes.string.rule_list_sort),
        )
    }
}

/**
 * 应用列表筛选按钮。
 *
 * 基于 [AppIconDropdownMenu] 实现，点击后展开两段分组菜单：
 * 分组（系统应用 / 用户应用 / 未安装应用，多选）与筛选（白名单），与 gkd 一致。
 * 多选场景保持展开，便于连续点击。
 *
 * 需要 Miuix `Scaffold` 提供弹层宿主，因此只能放在页面脚手架内使用。
 *
 * @param groupFlags 当前分组标记
 * @param showWhiteListOnly 是否仅展示白名单应用
 * @param onGroupFlags 分组标记变更回调
 * @param onToggleWhiteList 白名单筛选切换回调
 * @param groupOptions 分组候选项，默认全部；应用列表页只列已安装应用时传 [AppGroupOption.normalObjects]
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
fun AppFilterMenuButton(
    groupFlags: Int,
    showWhiteListOnly: Boolean,
    onGroupFlags: (Int) -> Unit,
    onToggleWhiteList: () -> Unit,
    groupOptions: List<AppGroupOption> = AppGroupOption.objects,
    modifier: Modifier = Modifier,
) {
    val groupItems = groupOptions.map { option ->
        val next = option.invert(groupFlags)
        AppDropdownItem(
            text = stringResource(option.labelResId),
            selected = option.include(groupFlags),
            icon = { iconModifier -> AppMenuIcon(appGroupIcon(option), iconModifier, option.include(groupFlags)) },
            // 至少保留一个分组，避免出现空列表
            enabled = next != 0,
            onClick = { onGroupFlags(next) },
        )
    }
    val whitelistItems = listOf(
        AppDropdownItem(
            text = stringResource(RuleRes.string.app_whitelist),
            selected = showWhiteListOnly,
            icon = { iconModifier -> AppMenuIcon(CoreRes.drawable.ic_tabler_list_check, iconModifier, showWhiteListOnly) },
            onClick = onToggleWhiteList,
        ),
    )
    AppIconDropdownMenu(
        modifier = modifier,
        groups = listOf(
            AppDropdownGroup(items = groupItems),
            AppDropdownGroup(items = whitelistItems),
        ),
        // 多选分组与白名单需要连续点击，保持展开
        collapseOnSelection = false,
    ) {
        CommonIcon(
            painter = painterResource(CoreRes.drawable.ic_tabler_adjustments_horizontal),
            contentDescription = stringResource(RuleRes.string.rule_list_filter),
        )
    }
}

/**
 * 排序与筛选按钮浅色预览。
 *
 * 依赖 `Scaffold` 提供弹层宿主，因此预览外层包一层 Miuix `Scaffold`。
 *
 * @author Joker.X
 */
@ComponentPreview
@Composable
private fun AppListMenuButtonsPreview() {
    AppTheme {
        Scaffold {
            AppSortMenuButton(sort = AppSortOption.ByUsedTime, onSort = {})
            AppFilterMenuButton(
                groupFlags = AppGroupOption.SystemApp.flag or AppGroupOption.UserApp.flag,
                showWhiteListOnly = false,
                onGroupFlags = {},
                onToggleWhiteList = {},
            )
        }
    }
}

/**
 * 排序与筛选按钮深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun AppListMenuButtonsPreviewDark() {
    AppTheme(darkTheme = true) {
        Scaffold {
            AppSortMenuButton(sort = AppSortOption.ByAppName, onSort = {})
            AppFilterMenuButton(
                groupFlags = AppGroupOption.SystemApp.flag,
                showWhiteListOnly = true,
                onGroupFlags = {},
                onToggleWhiteList = {},
            )
        }
    }
}


/**
 * 应用排序方式图标。
 *
 * 名称排序用字母排序图标，最近使用用时钟，最近触发用闪电，与排序语义一致。
 *
 * @param option 排序方式
 * @return 图标资源 ID
 * @author Joker.X
 */
@DrawableRes
private fun appSortIcon(option: AppSortOption): Int = when (option) {
    AppSortOption.ByAppName -> CoreRes.drawable.ic_tabler_sort_ascending_letters
    AppSortOption.ByUsedTime -> CoreRes.drawable.ic_tabler_clock
    AppSortOption.ByActionTime -> RuleRes.drawable.ic_tabler_bolt
}

/**
 * 应用分组图标。
 *
 * 系统应用用应用集合图标，用户应用用用户图标，未安装应用用卸载图标。
 *
 * @param option 分组项
 * @return 图标资源 ID
 * @author Joker.X
 */
@DrawableRes
private fun appGroupIcon(option: AppGroupOption): Int = when (option) {
    AppGroupOption.SystemApp -> CoreRes.drawable.ic_tabler_apps
    AppGroupOption.UserApp -> CoreRes.drawable.ic_tabler_user
    AppGroupOption.UninstalledApp -> CoreRes.drawable.ic_tabler_package_off
}
