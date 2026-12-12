package com.joker.defthand.feature.rule.impl.component

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreview
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.feature.rule.api.model.RuleSortOption
import com.joker.defthand.core.ui.component.menu.AppMenuIcon
import com.joker.defthand.core.ui.component.menu.AppDropdownGroup
import com.joker.defthand.core.ui.component.menu.AppDropdownItem
import com.joker.defthand.core.ui.component.menu.AppIconDropdownMenu
import io.github.suqi8.coui.kmp.basic.Scaffold
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 规则组排序与筛选按钮。
 *
 * 与 gkd 的应用配置页一致：排序为单选（默认顺序 / 最近触发 / 规则名称），
 * 筛选为「显示未启用」开关，关闭时只展示已启用的规则组。
 *
 * 需要 Miuix `Scaffold` 提供弹层宿主，因此只能放在页面脚手架内使用。
 *
 * @param sort 当前排序方式
 * @param showDisabledRule 是否显示未启用的规则组
 * @param onSort 排序方式变更回调
 * @param onToggleShowDisabled 显示未启用切换回调
 * @author Joker.X
 */
@Composable
fun RuleGroupSortFilterMenuButton(
    sort: RuleSortOption,
    showDisabledRule: Boolean,
    onSort: (RuleSortOption) -> Unit,
    onToggleShowDisabled: () -> Unit,
) {
    val sortItems = RuleSortOption.objects.map { option ->
        AppDropdownItem(
            text = stringResource(option.labelResId),
            selected = option == sort,
            icon = { iconModifier -> AppMenuIcon(ruleSortIcon(option), iconModifier, option == sort) },
            onClick = { onSort(option) },
        )
    }
    val filterItems = listOf(
        AppDropdownItem(
            text = stringResource(RuleRes.string.rule_app_config_show_disabled),
            selected = showDisabledRule,
            icon = { iconModifier -> AppMenuIcon(CoreRes.drawable.ic_tabler_filter, iconModifier, showDisabledRule) },
            onClick = onToggleShowDisabled,
        ),
    )
    AppIconDropdownMenu(
        groups = listOf(
            AppDropdownGroup(items = sortItems),
            AppDropdownGroup(items = filterItems),
        ),
        // 筛选为开关项，保持展开便于连续操作
        collapseOnSelection = false,
    ) {
        CommonIcon(
            painter = painterResource(CoreRes.drawable.ic_tabler_adjustments_horizontal),
            contentDescription = stringResource(RuleRes.string.rule_list_filter),
        )
    }
}

/**
 * 规则组排序与筛选按钮浅色预览。
 *
 * 依赖 `Scaffold` 提供弹层宿主，因此预览外层包一层 Miuix `Scaffold`。
 *
 * @author Joker.X
 */
@ComponentPreview
@Composable
private fun RuleGroupSortFilterMenuButtonPreview() {
    AppTheme {
        Scaffold {
            RuleGroupSortFilterMenuButton(
                sort = RuleSortOption.ByDefault,
                showDisabledRule = false,
                onSort = {},
                onToggleShowDisabled = {},
            )
        }
    }
}

/**
 * 规则组排序与筛选按钮深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun RuleGroupSortFilterMenuButtonPreviewDark() {
    AppTheme(darkTheme = true) {
        Scaffold {
            RuleGroupSortFilterMenuButton(
                sort = RuleSortOption.ByRuleName,
                showDisabledRule = true,
                onSort = {},
                onToggleShowDisabled = {},
            )
        }
    }
}


/**
 * 规则排序方式图标。
 *
 * 默认顺序用排序图标，最近触发用闪电，按规则名用字母排序图标。
 *
 * @param option 排序方式
 * @return 图标资源 ID
 * @author Joker.X
 */
@DrawableRes
private fun ruleSortIcon(option: RuleSortOption): Int = when (option) {
    RuleSortOption.ByDefault -> CoreRes.drawable.ic_tabler_arrows_sort
    RuleSortOption.ByActionTime -> RuleRes.drawable.ic_tabler_bolt
    RuleSortOption.ByRuleName -> CoreRes.drawable.ic_tabler_sort_ascending_letters
}
