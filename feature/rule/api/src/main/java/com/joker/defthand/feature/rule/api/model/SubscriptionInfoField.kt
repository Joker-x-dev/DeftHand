package com.joker.defthand.feature.rule.api.model

import androidx.annotation.StringRes
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 订阅信息可编辑字段。
 *
 * 只包含编辑模式允许改写的元信息；订阅 id、来源地址、作者与两个外部地址由导入流程或订阅自身决定，
 * 页面只做只读展示，避免把外部地址改坏导致订阅无法更新。
 *
 * @param titleResId 编辑对话框标题
 * @param hintResId 输入提示，为空表示不展示
 * @param numeric 是否使用数字键盘
 * @author Joker.X
 */
enum class SubscriptionInfoField(
    @StringRes val titleResId: Int,
    @StringRes val hintResId: Int? = null,
    val numeric: Boolean = false,
) : RuleEditorFieldKey {
    /** 订阅名称。 */
    NAME(RuleRes.string.rule_editor_info_name),

    /** 订阅版本号。 */
    VERSION(RuleRes.string.rule_editor_info_version, RuleRes.string.rule_editor_info_version_hint, numeric = true),

    ;

    /** 字段标识，与草稿属性名保持一致。 */
    override val key: String get() = name

    /**
     * 读取该字段在订阅草稿中的当前取值。
     *
     * @param draft 订阅草稿
     * @return 当前取值，未填写时返回空字符串
     * @author Joker.X
     */
    fun valueOf(draft: SubscriptionDraft): String = when (this) {
        NAME -> draft.name
        VERSION -> draft.version.orEmpty()
    }

    /**
     * 把输入写回订阅草稿。
     *
     * @param draft 订阅草稿
     * @param value 输入内容
     * @return 写回后的订阅草稿
     * @author Joker.X
     */
    fun applyTo(draft: SubscriptionDraft, value: String): SubscriptionDraft {
        val text = value.trim()
        return when (this) {
            NAME -> draft.copy(name = text)
            VERSION -> draft.copy(version = text.ifEmpty { null })
        }
    }
}
