package com.joker.defthand.feature.main.impl.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.joker.defthand.feature.main.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalLarge
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.market.api.navigation.MarketNavigator
import com.joker.defthand.feature.rule.api.navigation.RuleNavigator
import com.joker.defthand.feature.main.api.R as MainRes
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 规则模式的侧边抽屉条目。
 *
 * 收起模式特征，只呈现规则域可跳转的二级页面入口。
 *
 * @author Joker.X
 */
@Composable
fun RuleSidebarTab() {
    SidebarEntryCard(
        entries = listOf(
            SidebarEntry(
                iconResId = MainRes.drawable.ic_tabler_history,
                titleResId = MainRes.string.workspace_sidebar_triggers,
                onClick = { RuleNavigator.toRuleTriggers() },
            ),
            SidebarEntry(
                iconResId = MainRes.drawable.ic_tabler_building_store,
                titleResId = MainRes.string.workspace_sidebar_rule_market,
                onClick = { MarketNavigator.toHome(tab = MarketMode.RULE.value) },
            ),
            SidebarEntry(
                iconResId = MainRes.drawable.ic_tabler_apps,
                titleResId = MainRes.string.workspace_sidebar_apps,
                onClick = { RuleNavigator.toRuleApps() },
            ),
            SidebarEntry(
                iconResId = MainRes.drawable.ic_tabler_upload,
                titleResId = MainRes.string.workspace_sidebar_my_publish,
                onClick = { MarketNavigator.toMyPublish() },
            ),
            SidebarEntry(
                iconResId = CoreRes.drawable.ic_tabler_heart,
                titleResId = MainRes.string.workspace_sidebar_favorite,
                onClick = { MarketNavigator.toFavorite() },
            ),
        ),
    )
}
/**
 * 规则模式抽屉条目浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RuleSidebarTabPreview() {
    AppTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppColors.background)
                .padding(
                    horizontal = SpaceHorizontalLarge,
                    vertical = SpaceVerticalLarge,
                ),
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalLarge),
        ) {
            RuleSidebarTab()
        }
    }
}
