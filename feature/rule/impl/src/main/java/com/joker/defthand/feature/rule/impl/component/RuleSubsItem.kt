package com.joker.defthand.feature.rule.impl.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.feature.rule.api.preview.RuleSubsListPreviewParameterProvider
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.feature.rule.api.model.RuleSubsViewEntry
import com.joker.defthand.core.ui.component.preference.AppSwitchWithDividerPreference
import com.joker.defthand.core.ui.component.tag.AppTag
import com.joker.defthand.feature.rule.api.R as RuleRes
import com.joker.defthand.core.ui.component.card.AppCard

/**
 * 订阅概览条目。
 *
 * 只呈现订阅名称、规则规模与启用状态，用于规则首页这类只需要看个大概的位置；
 * 左侧整行进入订阅详情，右侧开关独立控制启用状态，订阅级操作放在订阅列表的管理卡片里。
 *
 * @param entry 订阅索引与正文
 * @param onToggleEnable 启用状态切换回调
 * @param onClick 进入订阅详情回调
 * @param modifier 修饰符
 * @param updateAvailable 是否发现新版本，为 true 时在竖分隔线之前展示更新标记
 * @author Joker.X
 */
@Composable
fun RuleSubsItem(
    entry: RuleSubsViewEntry,
    onToggleEnable: (Long, Boolean) -> Unit,
    onClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
    updateAvailable: Boolean = false,
) {
    val subscription = entry.subscription
    // 条目不再自带卡片，由规则首页的「我的订阅」容器统一成一张卡片
    // 左侧整行进入订阅详情，右侧开关独立控制启用状态，两者之间由竖分隔线隔开。
    AppSwitchWithDividerPreference(
        modifier = modifier.fillMaxWidth(),
        // 订阅正文读取失败时退回订阅标识，保证条目仍然可见。
        title = subscription?.name ?: entry.subsItem.id.toString(),
        checked = entry.subsItem.enable,
        onCheckedChange = { checked -> onToggleEnable(entry.subsItem.id, checked) },
        containerTransform = true,
        onClick = { onClick(entry.subsItem.id) },
        // 规则规模与启用状态共同决定该订阅是否参与匹配。
        summary = if (subscription == null) {
            stringResource(RuleRes.string.rule_subs_item_load_failed)
        } else {
            stringResource(
                RuleRes.string.rule_subs_item_summary,
                subscription.apps.size,
                subscription.groupsSize,
                if (entry.subsItem.enable) {
                    stringResource(RuleRes.string.rule_subs_item_enabled)
                } else {
                    stringResource(RuleRes.string.rule_subs_item_disabled)
                },
            )
        },
        endActions = {
            // 更新标记位于竖分隔线之前的行尾槽位，与开关分属不同操作。
            if (updateAvailable) {
                AppTag(
                    text = stringResource(RuleRes.string.rule_home_subs_update),
                    containerColor = AppColors.warningContainer,
                    contentColor = AppColors.onWarningContainer,
                )
            }
        },
    )
}

/**
 * 订阅概览条目浅色 + 深色预览
 *
 * @param entries 订阅样本，覆盖启用与停用两种摘要
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RuleSubsItemPreview(
    @PreviewParameter(RuleSubsListPreviewParameterProvider::class) entries: List<RuleSubsViewEntry>,
) {
    AppTheme {
        entries.firstOrNull()?.let { entry ->
            // 组件本身不再自带卡片，预览时补上规则首页使用的卡片容器
            AppCard {
                RuleSubsItem(
                    entry = entry,
                    onToggleEnable = { _, _ -> },
                    onClick = {},
                    updateAvailable = true,
                )
            }
        }
    }
}
