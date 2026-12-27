package com.joker.defthand.feature.rule.impl.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.preference.AppSwitchWithDividerPreference
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.ui.component.icon.AppIcon
import com.joker.defthand.core.ui.component.icon.AppIconSize
import com.joker.defthand.core.ui.component.icon.rememberAppIconByPackage
import com.joker.defthand.feature.rule.api.model.RuleAppRow
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 规则模块统一的应用行卡片
 *
 * 左侧应用图标、中间名称与说明、右侧开关；左侧整行可点进入规则组列表，右侧开关独立切换，
 * 两者之间由竖分隔线隔开。规则模块的多个应用列表共用此组件，保证图标、排版与交互完全一致。
 *
 * @param row 应用行数据
 * @param onToggle 开关切换回调
 * @param modifier 修饰符
 * @param onClick 整行点击回调，为空时整行不可点
 * @param enabled 是否允许切换开关，禁用时整行点击与开关一起置灰
 * @author Joker.X
 */
@Composable
fun RuleAppCard(
    row: RuleAppRow,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    AppCard(modifier = modifier.fillMaxWidth()) {
        // 左侧整行进入应用规则组列表，右侧开关独立控制应用总开关，两者之间由竖分隔线隔开。
        AppSwitchWithDividerPreference(
            title = row.name,
            checked = row.checked,
            onCheckedChange = onToggle,
            containerTransform = true,
            onClick = onClick,
            enabled = enabled,
            // 说明优先取行内文案，其次按规则组数量生成，最后回落到包名
            summary = row.summary ?: if (row.totalGroups > 0) {
                stringResource(RuleRes.string.rule_apps_summary, row.totalGroups, row.enabledGroups)
            } else {
                row.appId
            },
            startAction = {
                AppIcon(
                    name = row.name,
                    icon = rememberAppIconByPackage(row.appId),
                    size = AppIconSize.SMALL,
                )
            },
        )
    }
}

/**
 * 应用卡片预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RuleAppCardPreview() {
    AppTheme {
        Column(verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
            RuleAppCard(
                row = RuleAppRow(
                    appId = "com.example.demo",
                    name = "示例应用",
                    totalGroups = 12,
                    enabledGroups = 8,
                    checked = true,
                ),
                onToggle = {},
                onClick = {},
            )
            RuleAppCard(
                row = RuleAppRow(
                    appId = "com.example.system",
                    name = "系统应用",
                    globalGroups = 2,
                    checked = false,
                    isSystem = true,
                ),
                onToggle = {},
                enabled = false,
            )
        }
    }
}
