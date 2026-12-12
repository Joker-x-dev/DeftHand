package com.joker.defthand.feature.rule.api.model

import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 规则设置页可编辑的文本字段。
 *
 * 触发提示文案与常驻通知的标题、内容共用同一套编辑态，避免重复维护三份弹窗逻辑。
 *
 * @param titleResId 弹窗标题资源 ID
 * @param hintResId 输入框占位资源 ID
 * @author Joker.X
 */
enum class RuleSettingsEditField(
    @androidx.annotation.StringRes val titleResId: Int,
    @androidx.annotation.StringRes val hintResId: Int,
) {
    /** 触发提示文案。 */
    ToastText(RuleRes.string.rule_settings_toast_text_edit, RuleRes.string.rule_settings_toast_text_hint),

    /** 常驻通知标题。 */
    NotifTitle(RuleRes.string.rule_settings_notif_title, RuleRes.string.rule_settings_notif_hint),

    /** 常驻通知内容。 */
    NotifText(RuleRes.string.rule_settings_notif_text, RuleRes.string.rule_settings_notif_hint),
}
