package com.joker.defthand.feature.rule.impl.editor.view

import com.joker.defthand.core.ui.component.form.AppFormItems
import com.joker.defthand.feature.rule.api.model.GroupField
import com.joker.defthand.feature.rule.api.model.RuleField
import com.joker.defthand.feature.rule.api.model.RuleInheritNumberField

/**
 * 规则组编辑页高级参数折叠区字段集合。
 */
internal val ADVANCED_GROUP_FIELDS: Set<GroupField> = GroupField.entries.filter { it.advanced }.toSet()

/**
 * 规则编辑页高级设置折叠区字段集合。
 */
internal val ADVANCED_RULE_FIELDS: Set<RuleField> = RuleInheritNumberField.entries.map(RuleField::of).toSet()

/**
 * 计算高级折叠区展开状态。
 * @param userExpanded 用户是否手动展开高级区
 * @param errors 当前字段错误
 * @param advancedFields 高级区字段集合
 * @return 用户手动展开或存在高级字段错误时为 true
 */
internal fun <K : Any> resolveAdvancedExpanded(
    userExpanded: Boolean,
    errors: Map<K, String>,
    advancedFields: Set<K>,
): Boolean = userExpanded || errors.keys.any { it in advancedFields }

/**
 * 在最新表单条目中解析待定位字段的可见下标。
 * @param rows 当前组合状态下的表单条目
 * @param field 待定位字段
 * @return 可见条目零起始下标，字段未注册或未展示时为空
 */
internal fun <K : Any> resolveFocusIndex(
    rows: AppFormItems<K>,
    field: K?,
): Int? = field?.let(rows::indexOf)
