package com.joker.defthand.feature.rule.impl.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.button.AppTextButtonTone
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreview
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 应用规则限制卡。
 *
 * 与 gkd 一致：当该应用受应用白名单或局部关闭限制时，在规则组列表顶部提示，
 * 并提供一键移除对应限制的入口；移除只解除限制，不改变任何规则组开关配置。
 *
 * @param whitelisted 该应用是否已加入应用白名单
 * @param partialDisabled 该应用是否被局部关闭禁用规则
 * @param onRemoveWhitelist 移出应用白名单回调
 * @param onRemovePartialDisable 取消局部关闭回调
 * @author Joker.X
 */
@Composable
fun RuleAppRestrictionCard(
    whitelisted: Boolean,
    partialDisabled: Boolean,
    onRemoveWhitelist: () -> Unit,
    onRemovePartialDisable: () -> Unit,
) {
    if (!whitelisted && !partialDisabled) return
    AppCard(modifier = Modifier.fillMaxWidth()) {
        // 行间分隔线与首末行位置由 COUI 列表分组绘制。
        AppListGroup {
            if (whitelisted) {
                item(key = "restriction-whitelist") {
                    AppBasicComponent(
                        title = stringResource(RuleRes.string.rule_app_config_whitelisted),
                        endActions = {
                            AppTextButton(
                                onClick = onRemoveWhitelist,
                                text = stringResource(RuleRes.string.rule_app_config_remove_whitelist),
                                tone = AppTextButtonTone.FILLED,
                            )
                        },
                    )
                }
            }
            if (partialDisabled) {
                item(key = "restriction-partial-disable") {
                    AppBasicComponent(
                        title = stringResource(RuleRes.string.rule_app_config_partial_disabled),
                        endActions = {
                            AppTextButton(
                                onClick = onRemovePartialDisable,
                                text = stringResource(RuleRes.string.rule_app_config_remove_partial),
                                tone = AppTextButtonTone.FILLED,
                            )
                        },
                    )
                }
            }
        }
    }
}

/**
 * 应用规则限制卡浅色预览
 *
 * @author Joker.X
 */
@ComponentPreview
@Composable
private fun RuleAppRestrictionCardPreview() {
    AppTheme {
        RuleAppRestrictionCard(
            whitelisted = true,
            partialDisabled = true,
            onRemoveWhitelist = {},
            onRemovePartialDisable = {},
        )
    }
}

/**
 * 应用规则限制卡深色预览
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun RuleAppRestrictionCardPreviewDark() {
    AppTheme(darkTheme = true) {
        RuleAppRestrictionCard(
            whitelisted = true,
            partialDisabled = false,
            onRemoveWhitelist = {},
            onRemovePartialDisable = {},
        )
    }
}
