package com.joker.defthand.feature.rule.impl.editor.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.component.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 订阅规则规模统计卡
 *
 * 四项统计等分一行，用于在编辑模式下快速判断这份订阅的体量。
 *
 * @param categoryCount 规则类别数量
 * @param appCount 应用数量
 * @param groupCount 规则组数量
 * @param ruleCount 规则数量
 * @author Joker.X
 */
@Composable
fun RuleEditorScaleCard(
    categoryCount: Int,
    appCount: Int,
    groupCount: Int,
    ruleCount: Int,
) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        AppRow(
            modifier = Modifier.padding(
                horizontal = SpacePaddingLarge,
                vertical = SpacePaddingMedium,
            ),
        ) {
            RuleEditorScaleItem(
                value = categoryCount,
                labelResId = RuleRes.string.rule_subs_info_stat_categories,
                modifier = Modifier.weight(1f),
            )
            RuleEditorScaleItem(
                value = appCount,
                labelResId = RuleRes.string.rule_subs_info_stat_apps,
                modifier = Modifier.weight(1f),
            )
            RuleEditorScaleItem(
                value = groupCount,
                labelResId = RuleRes.string.rule_subs_info_stat_groups,
                modifier = Modifier.weight(1f),
            )
            RuleEditorScaleItem(
                value = ruleCount,
                labelResId = RuleRes.string.rule_subs_info_stat_rules,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * 单项规模统计
 *
 * @param value 统计数值
 * @param labelResId 统计名称资源 ID
 * @param modifier 布局修饰符
 * @author Joker.X
 */
@Composable
private fun RuleEditorScaleItem(
    value: Int,
    labelResId: Int,
    modifier: Modifier = Modifier,
) {
    AppColumn(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        AppText(
            text = value.toString(),
            style = AppTextStyles.title4,
        )
        SpaceVerticalXSmall()
        AppText(
            text = stringResource(labelResId),
            level = AppTextLevel.LABEL,
            color = AppColors.onSurfaceContainerVariant,
        )
    }
}

/**
 * 订阅规模统计卡浅色 + 深色预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RuleEditorScaleCardPreview() {
    AppTheme {
        AppColumn(
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
            padding = SpacePaddingMedium,
        ) {
            RuleEditorScaleCard(
                categoryCount = 11,
                appCount = 128,
                groupCount = 356,
                ruleCount = 742,
            )
        }
    }
}
