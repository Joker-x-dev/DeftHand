package com.joker.defthand.feature.rule.impl.editor.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.feature.rule.api.model.SubscriptionDraft
import com.joker.defthand.feature.rule.api.model.SubscriptionInfoField
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 订阅信息编辑字段。
 *
 * 采用与订阅详情一致的「标题 + 当前值 + 箭头」设置行，点击后由页面弹出单值输入对话框；
 * 订阅 id 与来源地址由导入流程决定，只做只读展示。
 *
 * @param draft 订阅草稿
 * @param onFieldClick 字段点击回调，参数为目标字段与当前取值
 * @author Joker.X
 */
@Composable
fun RuleEditorInfoFields(
    draft: SubscriptionDraft,
    onFieldClick: (SubscriptionInfoField, String) -> Unit,
) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        // 行间分隔线与首末行位置由 COUI 列表分组绘制。
        AppListGroup {
            SubscriptionInfoField.entries.forEach { field ->
                item(key = field) {
                    AppArrowPreference(
                        title = stringResource(field.titleResId),
                        summary = field.valueOf(draft)
                            .ifEmpty { stringResource(RuleRes.string.rule_editor_info_not_set) },
                        onClick = { onFieldClick(field, field.valueOf(draft)) },
                    )
                }
            }
        }
    }
}

/**
 * 订阅只读信息行。
 *
 * @param draft 订阅草稿
 * @author Joker.X
 */
@Composable
fun RuleEditorInfoReadOnlyFields(draft: SubscriptionDraft) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        // 行间分隔线与首末行位置由 COUI 列表分组绘制。
        AppListGroup {
            item(key = "info-id") {
                AppArrowPreference(
                    title = stringResource(RuleRes.string.rule_editor_info_id),
                    summary = draft.id?.toString() ?: stringResource(RuleRes.string.rule_editor_info_not_set),
                    enabled = false,
                    onClick = null,
                )
            }
            // 作者由订阅自身声明，编辑模式只做展示：改写作者会让订阅来源与署名不一致。
            item(key = "info-author") {
                AppArrowPreference(
                    title = stringResource(RuleRes.string.rule_editor_info_author),
                    summary = draft.author?.takeIf { it.isNotBlank() }
                        ?: stringResource(RuleRes.string.rule_editor_info_not_set),
                    enabled = false,
                    onClick = null,
                )
            }
            if (!draft.updateUrl.isNullOrBlank()) {
                item(key = "info-update-url") {
                    AppArrowPreference(
                        title = stringResource(RuleRes.string.rule_editor_info_update_url),
                        summary = draft.updateUrl,
                        enabled = false,
                        onClick = null,
                    )
                }
            }
        }
    }
}

/**
 * 订阅信息字段浅色 + 深色预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RuleEditorInfoFieldsPreview() {
    AppTheme {
        AppColumn(
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
            padding = SpaceHorizontalMedium,
        ) {
            RuleEditorInfoFields(
                draft = SubscriptionDraft(
                    id = 9,
                    name = "Mrlc的战神—天下无敌",
                    version = "152",
                    author = "Mrlc",
                ),
                onFieldClick = { _, _ -> },
            )
        }
    }
}
