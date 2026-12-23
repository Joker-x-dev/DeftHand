package com.joker.defthand.feature.rule.impl.editor.domain

import com.joker.defthand.feature.rule.api.model.RuleEditorFieldKey
import com.joker.defthand.feature.rule.api.model.RuleEditorSharedField
import com.joker.defthand.feature.rule.api.model.SubscriptionInfoField

/**
 * 订阅编辑页的标签页。
 *
 * 顺序与页面标签栏展示顺序一致，保存校验失败时按该顺序定位首个错误所在标签页。
 *
 * @author Joker.X
 */
enum class RuleEditorTab {
    /** 订阅信息。 */
    Info,

    /** 规则类别。 */
    Category,

    /** 全局规则组。 */
    Global,

    /** 应用规则组。 */
    App,
}

/**
 * 订阅编辑页的表单字段。
 *
 * 字段顺序与各标签页内的展示顺序一致，同时作为表单校验与错误定位的键。
 * [validatorField] 指向共享校验契约中承载该字段问题的目标字段；为空表示当前没有校验问题。
 *
 * @param key 字段稳定键
 * @param tab 字段所属标签页
 * @param validatorField 共享校验契约中的目标字段
 * @author Joker.X
 */
enum class SubscriptionEditorField(
    override val key: String,
    val tab: RuleEditorTab,
    val validatorField: RuleEditorFieldKey?,
) : RuleEditorFieldKey {
    /** 订阅名称。 */
    NAME("name", RuleEditorTab.Info, SubscriptionInfoField.NAME),

    /** 订阅版本号。 */
    VERSION("version", RuleEditorTab.Info, SubscriptionInfoField.VERSION),

    /** 规则类别列表。 */
    CATEGORIES("categories", RuleEditorTab.Category, RuleEditorSharedField.CATEGORIES),

    /** 全局规则组列表。 */
    GLOBAL_GROUPS("globalGroups", RuleEditorTab.Global, null),

    /** 应用规则组列表。 */
    APPS("apps", RuleEditorTab.App, null),
}
