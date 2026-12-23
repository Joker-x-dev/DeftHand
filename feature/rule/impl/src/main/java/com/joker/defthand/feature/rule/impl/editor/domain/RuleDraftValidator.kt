package com.joker.defthand.feature.rule.impl.editor.domain

import androidx.annotation.StringRes
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.feature.rule.api.model.GlobalAppDraft
import com.joker.defthand.feature.rule.api.model.EditFieldScope
import com.joker.defthand.feature.rule.api.model.GroupDraft
import com.joker.defthand.feature.rule.api.model.GroupField
import com.joker.defthand.feature.rule.api.model.GroupListField
import com.joker.defthand.feature.rule.api.model.GroupTextField
import com.joker.defthand.feature.rule.api.model.IntMatcherDraft
import com.joker.defthand.feature.rule.api.model.PositionDraft
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.RuleDraft
import com.joker.defthand.feature.rule.api.model.RuleEditorFieldKey
import com.joker.defthand.feature.rule.api.model.RuleEditorIssue
import com.joker.defthand.feature.rule.api.model.RuleEditorIssueLevel
import com.joker.defthand.feature.rule.api.model.RuleEditorIssueTarget
import com.joker.defthand.feature.rule.api.model.RuleEditorLabelRef
import com.joker.defthand.feature.rule.api.model.RuleEditorOptions
import com.joker.defthand.feature.rule.api.model.RuleEditorSharedField
import com.joker.defthand.feature.rule.api.model.RuleEditorValidation
import com.joker.defthand.feature.rule.api.model.RuleField
import com.joker.defthand.feature.rule.api.model.RuleInheritNumberField
import com.joker.defthand.feature.rule.api.model.RuleListField
import com.joker.defthand.feature.rule.api.model.RuleSelectorField
import com.joker.defthand.feature.rule.api.model.StringMatcherDraft
import com.joker.defthand.feature.rule.api.model.SubscriptionDraft
import com.joker.defthand.feature.rule.api.model.SubscriptionInfoField
import com.joker.defthand.feature.rule.api.selector.SelectorDiagnostics
import com.joker.defthand.feature.rule.api.selector.SourceRange
import com.joker.defthand.feature.rule.api.util.isValidActivityId
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 规则编辑草稿校验。
 *
 * 校验口径与订阅写回链路绑定：阻断保存的问题只覆盖「保存后再读会静默变化」的输入，
 * 例如数值字段写入非数字、规则键与同组重名；这类问题若不拦住，用户会看到保存成功但字段被丢弃。
 * 选择器语法、缺失的选择器、失效的前置键等问题不改变落盘内容，因此只做提示。
 *
 * 规则页校验只覆盖当前作用域与动作下实际展示的字段，并按页面展示顺序收集问题；
 * 规则组校验同样只覆盖当前作用域下实际展示的字段，并按 [GroupField] 展示顺序收集问题。
 *
 * 选择器校验直接复用 [SelectorDiagnostics]，与订阅加载阶段的判定完全同源。
 * 文案以资源 ID 与格式化参数表达，校验器本身不接触 Android 资源上下文，便于单元测试断言。
 *
 * @author Joker.X
 */
object RuleDraftValidator {

    /** 需要按整数校验的规则组字段。 */
    private val groupNumericFields = listOf(
        GroupTextField.ORDER,
        GroupTextField.MATCH_TIME,
        GroupTextField.MATCH_DELAY,
        GroupTextField.ACTION_CD,
        GroupTextField.ACTION_CD_KEY,
        GroupTextField.ACTION_DELAY,
        GroupTextField.ACTION_MAXIMUM,
        GroupTextField.ACTION_MAXIMUM_KEY,
        GroupTextField.FORCED_TIME,
        GroupTextField.PRIORITY_TIME,
        GroupTextField.PRIORITY_ACTION_MAXIMUM,
    )

    /** 需要按整数校验的规则字段。 */
    private val ruleNumericFields = listOf(
        RuleInheritNumberField.ORDER,
        RuleInheritNumberField.MATCH_TIME,
        RuleInheritNumberField.MATCH_DELAY,
        RuleInheritNumberField.ACTION_CD,
        RuleInheritNumberField.ACTION_CD_KEY,
        RuleInheritNumberField.ACTION_DELAY,
        RuleInheritNumberField.ACTION_MAXIMUM,
        RuleInheritNumberField.ACTION_MAXIMUM_KEY,
        RuleInheritNumberField.FORCED_TIME,
        RuleInheritNumberField.PRIORITY_TIME,
        RuleInheritNumberField.PRIORITY_ACTION_MAXIMUM,
    )

    /**
     * 校验订阅信息与规则类别。
     *
     * @param draft 订阅草稿
     * @return 校验结果
     * @author Joker.X
     */
    fun validateSubscription(draft: SubscriptionDraft): RuleEditorValidation = build {
        if (draft.name.isBlank()) {
            warning(RuleRes.string.rule_editor_issue_subscription_name, field = SubscriptionInfoField.NAME)
        }
        requireInteger(draft.version, SubscriptionInfoField.VERSION, RuleRes.string.rule_editor_info_version)
        val nameCounts = draft.categories.groupingBy { it.name }.eachCount()
        val keyCounts = draft.categories
            .mapNotNull { category -> category.key?.trim()?.toIntOrNull() }
            .groupingBy { key -> key }
            .eachCount()
        draft.categories.forEachIndexed { index, category ->
            validateCategory(category, index, nameCounts, keyCounts)
        }
    }

    /**
     * 校验规则组表单。
     *
     * @param draft 规则组草稿
     * @param siblingGroupKeys 同作用域下其它规则组的键，用于唯一性校验
     * @param siblingGroupNames 同作用域下其它规则组的名称，用于重名提示
     * @param originalKey 编辑前的规则组键，新建时为 null
     * @return 校验结果
     * @author Joker.X
     */
    fun validateGroup(
        draft: GroupDraft,
        siblingGroupKeys: Set<Int> = emptySet(),
        siblingGroupNames: Set<String> = emptySet(),
        originalKey: Int? = null,
    ): RuleEditorValidation {
        return mergeGroupValidation(
            fields = validateGroupFields(draft, siblingGroupKeys, siblingGroupNames, originalKey),
            rules = validateGroupRules(draft.rules, draft.scope),
        )
    }

    /**
     * 只校验规则组自身字段与同作用域重名/重键，不遍历组内规则。
     *
     * 规则组页输入组字段时只需重算这一部分，组内规则校验由 [validateGroupRules] 按规则列表变化单独计算。
     *
     * @param draft 规则组草稿
     * @param siblingGroupKeys 同作用域下其它规则组的键
     * @param siblingGroupNames 同作用域下其它规则组的名称
     * @param originalKey 编辑前的规则组键，新建时为 null
     * @return 组字段校验结果
     * @author Joker.X
     */
    fun validateGroupFields(
        draft: GroupDraft,
        siblingGroupKeys: Set<Int> = emptySet(),
        siblingGroupNames: Set<String> = emptySet(),
        originalKey: Int? = null,
    ): RuleEditorValidation {
        val validation = build {
            if (draft.name.isBlank()) {
                warning(RuleRes.string.rule_editor_issue_group_name, field = GroupField.NAME)
            } else if (draft.name in siblingGroupNames) {
                warning(RuleRes.string.rule_editor_issue_group_name_duplicate, field = GroupField.NAME)
            }

            val key = requireInteger(
                text = draft.key,
                field = GroupField.KEY,
                labelResId = RuleRes.string.rule_editor_field_key,
            )
            if (key != null && key != originalKey && key in siblingGroupKeys) {
                error(
                    RuleRes.string.rule_editor_issue_group_key_duplicate,
                    listOf(key),
                    field = GroupField.KEY,
                )
            }

            groupNumericFields.forEach { field ->
                requireInteger(
                    text = field.valueOf(draft),
                    field = GroupField.valueOf(field.name),
                    labelResId = field.labelResId,
                )
            }

            if (draft.resetMatch != null && draft.resetMatch !in RuleEditorOptions.RESET_MATCHES) {
                warning(
                    RuleRes.string.rule_editor_issue_reset_match,
                    listOf(RuleEditorOptions.RESET_MATCHES.joinToString(" / ")),
                    field = GroupField.RESET_MATCH,
                )
            }

            // 作用域字段只在当前作用域下展示，隐藏字段不参与校验
            val appScope = EditFieldScope.AppOnly.matches(draft.scope)
            if (appScope) {
                validateActivityIds(
                    values = draft.activityIds,
                    field = GroupField.ACTIVITY_IDS,
                    labelResId = GroupListField.ACTIVITY_IDS.labelResId,
                )
                validateActivityIds(
                    values = draft.excludeActivityIds,
                    field = GroupField.EXCLUDE_ACTIVITY_IDS,
                    labelResId = GroupListField.EXCLUDE_ACTIVITY_IDS.labelResId,
                )
                validateMatcher(draft.versionCode, GroupField.VERSION_CODE, RuleRes.string.rule_editor_matcher_version_code)
                validateStringMatcher(
                    matcher = draft.versionName,
                    field = GroupField.VERSION_NAME,
                    labelResId = RuleRes.string.rule_editor_matcher_version_name,
                )
            }
            if (EditFieldScope.GlobalOnly.matches(draft.scope)) {
                draft.apps?.let { apps -> validateAppExceptions(apps, GroupField.APPS) }
            }
        }
        return validation.copy(
            issues = validation.issues.sortedBy { issue ->
                (issue.target.field as? GroupField)?.ordinal ?: Int.MAX_VALUE
            },
        )
    }

    /**
     * 校验组内全部规则并汇总到组级问题。
     *
     * 组内规则键集合只构建一次，避免逐条规则重复扫描全部规则；结果包含跨规则重复键错误与各规则问题。
     *
     * @param rules 组内规则草稿
     * @param scope 规则组作用域
     * @return 规则列表校验结果
     * @author Joker.X
     */
    fun validateGroupRules(
        rules: List<RuleDraft>,
        scope: com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope,
    ): RuleEditorValidation {
        val group = GroupDraft(scope = scope, rules = rules)
        val groupKeys = rules
            .mapNotNull { rule -> rule.key?.trim()?.toIntOrNull() }
            .toSet()
        val validation = build {
            // 单条规则的校验会排除自身，跨规则的重复键必须在这里统一检查
            rules
                .mapNotNull { it.key?.trim()?.takeIf(String::isNotEmpty)?.toIntOrNull() }
                .groupingBy { it }
                .eachCount()
                .filterValues { count -> count > 1 }
                .forEach { (key, count) ->
                    error(
                        RuleRes.string.rule_editor_issue_rule_key_repeated,
                        listOf(key, count),
                        field = GroupField.RULES,
                    )
                }

            rules.forEachIndexed { index, rule ->
                val ruleKey = rule.key?.trim()?.toIntOrNull()
                val ruleValidation = validateRuleInternal(
                    draft = rule,
                    group = group,
                    originalKey = ruleKey,
                    editorMode = true,
                    precomputedGroupKeys = groupKeys,
                )
                ruleValidation.issues.forEach { issue ->
                    add(issue.copy(ruleIndex = index, scope = scope))
                }
            }
        }
        return validation.copy(
            issues = validation.issues.sortedWith(
                compareBy(
                    { issue -> (issue.target.field as? GroupField)?.ordinal ?: Int.MAX_VALUE },
                    { issue -> issue.ruleIndex ?: Int.MAX_VALUE },
                    { issue -> (issue.target.field as? RuleField)?.ordinal ?: Int.MAX_VALUE },
                ),
            ),
        )
    }

    /**
     * 合并组字段与组内规则校验结果，保持原校验顺序。
     *
     * @param fields 组字段校验结果
     * @param rules 组内规则校验结果
     * @return 完整规则组校验结果
     * @author Joker.X
     */
    fun mergeGroupValidation(
        fields: RuleEditorValidation,
        rules: RuleEditorValidation,
    ): RuleEditorValidation = RuleEditorValidation(
        issues = (fields.issues + rules.issues).sortedWith(
            compareBy(
                { issue -> (issue.target.field as? GroupField)?.ordinal ?: Int.MAX_VALUE },
                { issue -> issue.ruleIndex ?: Int.MAX_VALUE },
                { issue -> (issue.target.field as? RuleField)?.ordinal ?: Int.MAX_VALUE },
            ),
        ),
    )

    /**
     * 校验规则表单。
     *
     * 只校验当前作用域与动作下实际展示的字段，并按 [RuleField] 展示顺序排列问题。
     *
     * @param draft 规则草稿
     * @param group 所属规则组草稿，用于继承取值与前置键校验
     * @param originalKey 编辑前的规则键，新建时为 null
     * @return 校验结果
     * @author Joker.X
     */
    fun validateRule(
        draft: RuleDraft,
        group: GroupDraft,
        originalKey: Int? = null,
    ): RuleEditorValidation = validateRuleInternal(draft, group, originalKey, editorMode = true)

    /**
     * 按展示顺序产出规则页阻断级字段错误。
     *
     * @param draft 规则草稿
     * @param group 所属规则组草稿
     * @param originalKey 编辑前的规则键，新建时为 null
     * @return 字段到首个阻断问题的映射，顺序与 [RuleField] 一致
     * @author Joker.X
     */
    fun validateRuleFieldErrors(
        draft: RuleDraft,
        group: GroupDraft,
        originalKey: Int? = null,
    ): Map<RuleField, RuleEditorIssue> = ruleFieldIssues(
        validation = validateRule(draft, group, originalKey),
        level = RuleEditorIssueLevel.Error,
    )

    /**
     * 按展示顺序产出规则页提示级字段问题。
     *
     * @param draft 规则草稿
     * @param group 所属规则组草稿
     * @param originalKey 编辑前的规则键，新建时为 null
     * @return 字段到首个提示问题的映射，顺序与 [RuleField] 一致
     * @author Joker.X
     */
    fun validateRuleFieldWarnings(
        draft: RuleDraft,
        group: GroupDraft,
        originalKey: Int? = null,
    ): Map<RuleField, RuleEditorIssue> = ruleFieldIssues(
        validation = validateRule(draft, group, originalKey),
        level = RuleEditorIssueLevel.Warning,
    )

    /**
     * 从校验结果中提取指定等级的字段问题。
     *
     * 每个字段只保留首个同等级问题，结果按 [RuleField] 展示顺序排列。
     *
     * @param validation 校验结果
     * @param level 问题等级
     * @return 字段到问题的映射
     * @author Joker.X
     */
    fun ruleFieldIssues(
        validation: RuleEditorValidation,
        level: RuleEditorIssueLevel,
    ): Map<RuleField, RuleEditorIssue> {
        val result = linkedMapOf<RuleField, RuleEditorIssue>()
        RuleField.entries.forEach { field ->
            validation.issues
                .firstOrNull { issue -> issue.level == level && issue.target.field == field }
                ?.let { issue -> result[field] = issue }
        }
        return result
    }

    /**
     * 按展示顺序产出规则组页阻断级字段错误。
     *
     * @param draft 规则组草稿
     * @param siblingGroupKeys 同作用域下其它规则组的键
     * @param siblingGroupNames 同作用域下其它规则组的名称
     * @param originalKey 编辑前的规则组键，新建时为 null
     * @return 字段到首个阻断问题的映射，顺序与 [GroupField] 一致
     * @author Joker.X
     */
    fun validateGroupFieldErrors(
        draft: GroupDraft,
        siblingGroupKeys: Set<Int> = emptySet(),
        siblingGroupNames: Set<String> = emptySet(),
        originalKey: Int? = null,
    ): Map<GroupField, RuleEditorIssue> = groupFieldIssues(
        validation = validateGroup(draft, siblingGroupKeys, siblingGroupNames, originalKey),
        level = RuleEditorIssueLevel.Error,
    )

    /**
     * 按展示顺序产出规则组页提示级字段问题。
     *
     * @param draft 规则组草稿
     * @param siblingGroupKeys 同作用域下其它规则组的键
     * @param siblingGroupNames 同作用域下其它规则组的名称
     * @param originalKey 编辑前的规则组键，新建时为 null
     * @return 字段到首个提示问题的映射，顺序与 [GroupField] 一致
     * @author Joker.X
     */
    fun validateGroupFieldWarnings(
        draft: GroupDraft,
        siblingGroupKeys: Set<Int> = emptySet(),
        siblingGroupNames: Set<String> = emptySet(),
        originalKey: Int? = null,
    ): Map<GroupField, RuleEditorIssue> = groupFieldIssues(
        validation = validateGroup(draft, siblingGroupKeys, siblingGroupNames, originalKey),
        level = RuleEditorIssueLevel.Warning,
    )

    /**
     * 从校验结果中提取规则组字段问题。
     *
     * 每个字段只保留首个同等级问题，结果按 [GroupField] 展示顺序排列；
     * 规则列表字段聚合组内任意规则的同类问题。
     *
     * @param validation 校验结果
     * @param level 问题等级
     * @return 字段到问题的映射
     * @author Joker.X
     */
    fun groupFieldIssues(
        validation: RuleEditorValidation,
        level: RuleEditorIssueLevel,
    ): Map<GroupField, RuleEditorIssue> {
        val result = linkedMapOf<GroupField, RuleEditorIssue>()
        GroupField.entries.forEach { field ->
            val issue = validation.issues.firstOrNull { issue ->
                if (issue.level != level) return@firstOrNull false
                if (field == GroupField.RULES) {
                    issue.target.field == GroupField.RULES || issue.ruleIndex != null
                } else {
                    issue.target.field == field
                }
            }
            issue?.let { result[field] = it }
        }
        return result
    }

    /**
     * 从订阅校验结果中提取指定等级的字段问题。
     *
     * 每个字段只保留首个同等级问题，结果按 [SubscriptionEditorField] 展示顺序排列；
     * 仅包含具有对应校验字段的订阅字段，隐藏与不适用字段不参与映射。
     *
     * @param validation 校验结果
     * @param level 问题等级
     * @return 字段到问题的映射
     * @author Joker.X
     */
    fun subscriptionFieldIssues(
        validation: RuleEditorValidation,
        level: RuleEditorIssueLevel,
    ): Map<SubscriptionEditorField, RuleEditorIssue> {
        val result = linkedMapOf<SubscriptionEditorField, RuleEditorIssue>()
        SubscriptionEditorField.entries.forEach { field ->
            val validatorField = field.validatorField ?: return@forEach
            validation.issues
                .firstOrNull { issue -> issue.level == level && issue.target.field == validatorField }
                ?.let { issue -> result[field] = issue }
        }
        return result
    }

    /**
     * 校验订阅表单并返回字段级错误映射。
     *
     * @param draft 订阅草稿
     * @return 字段到错误信息的映射
     * @author Joker.X
     */
    fun validateSubscriptionFieldErrors(draft: SubscriptionDraft): Map<SubscriptionEditorField, RuleEditorIssue> =
        subscriptionFieldIssues(validateSubscription(draft), RuleEditorIssueLevel.Error)

    /**
     * 校验订阅表单并返回字段级警告映射。
     *
     * @param draft 订阅草稿
     * @return 字段到警告信息的映射
     * @author Joker.X
     */
    fun validateSubscriptionFieldWarnings(draft: SubscriptionDraft): Map<SubscriptionEditorField, RuleEditorIssue> =
        subscriptionFieldIssues(validateSubscription(draft), RuleEditorIssueLevel.Warning)

    /**
     * 校验规则表单的统一入口。
     *
     * @param draft 规则草稿
     * @param group 所属规则组草稿
     * @param originalKey 编辑前的规则键，新建时为 null
     * @param editorMode 是否按规则页口径跳过隐藏字段并排序
     * @return 校验结果
     * @author Joker.X
     */
    private fun validateRuleInternal(
        draft: RuleDraft,
        group: GroupDraft,
        originalKey: Int?,
        editorMode: Boolean,
        precomputedGroupKeys: Set<Int>? = null,
    ): RuleEditorValidation {
        val validation = build {
            val key = requireInteger(draft.key, RuleField.KEY, RuleRes.string.rule_editor_field_rule_key)
            // 组内批量校验复用预计算键集合，并排除当前规则自身的键；单条校验按需构建同作用域兄弟键
            val duplicatedKey = if (precomputedGroupKeys != null) {
                key != null && key != originalKey && key in precomputedGroupKeys
            } else {
                key != null && group.rules
                    .mapNotNull { it.key?.trim()?.toIntOrNull() }
                    .any { sibling -> sibling != originalKey && sibling == key }
            }
            if (duplicatedKey && key != null) {
                error(
                    RuleRes.string.rule_editor_issue_rule_key_duplicate,
                    listOf(key),
                    field = RuleField.KEY,
                )
            }
            // 规则键是前置触发、共享冷却与共享次数的锚点，改名后旧引用会失效
            if (originalKey != null && key != null && key != originalKey) {
                val referencing = group.rules.count { other ->
                    other.key?.trim()?.toIntOrNull() != originalKey && other.referencesRuleKey(originalKey)
                }
                if (referencing > 0) {
                    warning(
                        RuleRes.string.rule_editor_issue_rule_key_renamed,
                        listOf(originalKey, key, referencing),
                        field = RuleField.KEY,
                    )
                }
            }

            ruleNumericFields.forEach { field ->
                requireInteger(
                    text = field.valueOf(draft),
                    field = RuleField.of(field),
                    labelResId = field.labelResId,
                )
            }

            draft.action?.let { action ->
                if (action !in RuleEditorOptions.ACTIONS) {
                    warning(
                        RuleRes.string.rule_editor_issue_action_unknown,
                        listOf(action),
                        field = RuleField.ACTION,
                    )
                }
            }

            if (!editorMode && draft.resetMatch != null && draft.resetMatch !in RuleEditorOptions.RESET_MATCHES) {
                warning(
                    RuleRes.string.rule_editor_issue_reset_match,
                    listOf(RuleEditorOptions.RESET_MATCHES.joinToString(" / ")),
                    field = RuleEditorSharedField.RESET_MATCH,
                )
            }

            // 前置键必须是整数，否则写回时会被静默丢弃
            draft.preKeys.forEachIndexed { index, text ->
                if (text.trim().toIntOrNull() == null) {
                    error(
                        RuleRes.string.rule_editor_issue_integer,
                        listOf(RuleEditorLabelRef(RuleRes.string.rule_editor_label_prekey), text),
                        field = RuleField.PRE_KEYS,
                        selectorIndex = index,
                    )
                }
            }
            val groupKeys = precomputedGroupKeys
                ?: group.rules.mapNotNull { it.key?.trim()?.toIntOrNull() }.toSet()
            draft.preKeys
                .mapNotNull { it.trim().toIntOrNull() }
                .filter { it !in groupKeys }
                .distinct()
                .forEach { missing ->
                    warning(
                        RuleRes.string.rule_editor_issue_prekey_missing,
                        listOf(missing),
                        field = RuleField.PRE_KEYS,
                    )
                }

            validateSelectors(draft)

            if (!editorMode || RuleEditorOptions.supportsPosition(draft.action)) {
                validatePosition(draft.position, RuleField.POSITION)
            }
            if (editorMode) {
                validateSwipeForEditor(draft)
            } else {
                validateSwipeLegacy(draft)
            }

            val appScope = !editorMode || draft.scope == com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope.App
            if (appScope) {
                validateActivityIds(
                    values = draft.activityIds,
                    field = RuleField.ACTIVITY_IDS,
                    labelResId = RuleListField.ACTIVITY_IDS.labelResId,
                )
                validateActivityIds(
                    values = draft.excludeActivityIds,
                    field = RuleField.EXCLUDE_ACTIVITY_IDS,
                    labelResId = RuleListField.EXCLUDE_ACTIVITY_IDS.labelResId,
                )
                validateMatcher(draft.versionCode, RuleField.VERSION_CODE, RuleRes.string.rule_editor_matcher_version_code)
                if (editorMode) {
                    validateStringMatcher(
                        matcher = draft.versionName,
                        field = RuleField.VERSION_NAME,
                        labelResId = RuleRes.string.rule_editor_matcher_version_name,
                    )
                }
            }

            val globalScope = editorMode && draft.scope == com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope.Global
            if (globalScope) {
                draft.apps?.let { apps -> validateAppExceptions(apps) }
            }
        }
        if (!editorMode) return validation
        val sorted = validation.issues.sortedWith(
            compareBy { issue -> (issue.target.field as? RuleField)?.ordinal ?: Int.MAX_VALUE },
        )
        return validation.copy(issues = sorted)
    }

    /**
     * 判断规则是否引用了指定规则键。
     *
     * @param ruleKey 被引用的规则键
     * @return 引用时返回 true
     * @author Joker.X
     */
    private fun RuleDraft.referencesRuleKey(ruleKey: Int): Boolean =
        preKeys.any { it.trim().toIntOrNull() == ruleKey } ||
            actionCdKey?.trim()?.toIntOrNull() == ruleKey ||
            actionMaximumKey?.trim()?.toIntOrNull() == ruleKey

    /**
     * 校验规则类别。
     *
     * @param category 类别草稿
     * @param index 类别下标，用于文案定位
     * @param all 全部类别，用于键与名称唯一性校验
     * @author Joker.X
     */
    private fun RuleEditorValidationBuilder.validateCategory(
        category: com.joker.defthand.feature.rule.api.model.CategoryDraft,
        index: Int,
        nameCounts: Map<String, Int>,
        keyCounts: Map<Int, Int>,
    ) {
        if (category.name.isBlank()) {
            warning(
                RuleRes.string.rule_editor_issue_category_name,
                listOf(index + 1),
                field = RuleEditorSharedField.CATEGORIES,
            )
        } else if ((nameCounts[category.name] ?: 0) > 1) {
            warning(
                RuleRes.string.rule_editor_issue_category_name_duplicate,
                listOf(category.name),
                field = RuleEditorSharedField.CATEGORIES,
            )
        }
        val key = requireInteger(
            text = category.key,
            field = RuleEditorSharedField.CATEGORIES,
            labelResId = RuleRes.string.rule_editor_label_category_key,
            labelArgs = listOf(index + 1),
        )
        if (key != null && (keyCounts[key] ?: 0) > 1) {
            error(
                RuleRes.string.rule_editor_issue_category_key_duplicate,
                listOf(key),
                field = RuleEditorSharedField.CATEGORIES,
            )
        }
    }

    /**
     * 校验全部选择器字段。
     *
     * @param draft 规则草稿
     * @author Joker.X
     */
    private fun RuleEditorValidationBuilder.validateSelectors(draft: RuleDraft) {
        RuleSelectorField.entries.forEach { field ->
            val issueField = RuleField.of(field)
            field.valueOf(draft).forEachIndexed { index, selector ->
                val diagnostic = SelectorDiagnostics.diagnose(selector) ?: return@forEachIndexed
                warning(
                    RuleRes.string.rule_editor_issue_selector_invalid,
                    listOf(field.key, index + 1, diagnostic.message),
                    field = issueField,
                    selectorIndex = index,
                    range = diagnostic.range,
                )
            }
        }
        if (draft.matches.isEmpty() && draft.anyMatches.isEmpty()) {
            warning(RuleRes.string.rule_editor_issue_no_selector, field = RuleField.MATCHES)
        }
    }

    /**
     * 校验坐标位置表达式。
     *
     * 表达式非法时规则组会被标记为非法，但内容仍原样保留，因此只做提示。
     *
     * @param position 位置草稿
     * @param field 问题归属字段
     * @author Joker.X
     */
    private fun RuleEditorValidationBuilder.validatePosition(
        position: PositionDraft?,
        field: RuleEditorFieldKey,
    ) {
        val draft = position ?: return
        if (draft.isEmpty) return
        val raw = RawSubscription.Position(
            left = draft.left,
            top = draft.top,
            right = draft.right,
            bottom = draft.bottom,
            x = draft.x,
            y = draft.y,
        )
        if (!raw.isValid) {
            warning(RuleRes.string.rule_editor_issue_position, field = field)
        }
    }

    /**
     * 按规则页口径校验滑动参数：仅滑动动作校验，参数缺失只提示必填。
     *
     * @param draft 规则草稿
     * @author Joker.X
     */
    private fun RuleEditorValidationBuilder.validateSwipeForEditor(draft: RuleDraft) {
        if (!RuleEditorOptions.needsSwipeArgument(draft.action)) return
        val swipe = draft.swipeArg
        if (swipe == null) {
            warning(RuleRes.string.rule_editor_issue_swipe_required, field = RuleField.SWIPE_ARG)
            return
        }
        requireInteger(swipe.duration, RuleField.SWIPE_ARG, RuleRes.string.rule_editor_field_swipe_duration)
        validatePosition(swipe.start, RuleField.SWIPE_ARG)
        validatePosition(swipe.end, RuleField.SWIPE_ARG)
    }

    /**
     * 按规则组既有口径校验滑动参数。
     *
     * @param draft 规则草稿
     * @author Joker.X
     */
    private fun RuleEditorValidationBuilder.validateSwipeLegacy(draft: RuleDraft) {
        if (!RuleEditorOptions.needsSwipeArgument(draft.action)) {
            if (draft.swipeArg != null && draft.action != null) {
                warning(RuleRes.string.rule_editor_issue_swipe_unused, field = RuleField.SWIPE_ARG)
            }
            return
        }
        val swipe = draft.swipeArg
        if (swipe == null) {
            warning(RuleRes.string.rule_editor_issue_swipe_required, field = RuleField.SWIPE_ARG)
            return
        }
        requireInteger(swipe.duration, RuleField.SWIPE_ARG, RuleRes.string.rule_editor_field_swipe_duration)
        validatePosition(swipe.start, RuleField.POSITION)
        validatePosition(swipe.end, RuleField.POSITION)
    }

    /**
     * 校验页面名列表。
     *
     * @param values 页面名列表
     * @param field 问题归属字段
     * @param labelResId 字段可读名称资源 ID
     * @author Joker.X
     */
    private fun RuleEditorValidationBuilder.validateActivityIds(
        values: List<String>?,
        field: RuleEditorFieldKey,
        @StringRes labelResId: Int,
    ) {
        values.orEmpty().filter { it.isNotBlank() && !it.isValidActivityId() }.forEach { value ->
            warning(
                RuleRes.string.rule_editor_issue_activity_invalid,
                listOf(RuleEditorLabelRef(labelResId), value),
                field = field,
            )
        }
    }

    /**
     * 校验整数匹配器中的取值列表。
     *
     * 取值列表里的非数字项写回时会被丢弃，因此按阻断处理。
     *
     * @param matcher 匹配器草稿
     * @param field 问题归属字段
     * @param labelResId 字段可读名称资源 ID
     * @param selectorIndex 列表项下标
     * @author Joker.X
     */
    private fun RuleEditorValidationBuilder.validateMatcher(
        matcher: IntMatcherDraft?,
        field: RuleEditorFieldKey,
        @StringRes labelResId: Int,
        selectorIndex: Int? = null,
    ) {
        val draft = matcher ?: return
        requireInteger(draft.minimum, field, RuleRes.string.rule_editor_matcher_minimum, selectorIndex = selectorIndex)
        requireInteger(draft.maximum, field, RuleRes.string.rule_editor_matcher_maximum, selectorIndex = selectorIndex)
        draft.include.forEach { value ->
            if (value.trim().toIntOrNull() == null) {
                error(
                    RuleRes.string.rule_editor_issue_matcher_integer,
                    listOf(RuleEditorLabelRef(labelResId), value),
                    field = field,
                    selectorIndex = selectorIndex,
                )
            }
        }
        draft.exclude.forEach { value ->
            if (value.trim().toIntOrNull() == null) {
                error(
                    RuleRes.string.rule_editor_issue_matcher_integer,
                    listOf(RuleEditorLabelRef(labelResId), value),
                    field = field,
                    selectorIndex = selectorIndex,
                )
            }
        }
        val minimum = draft.minimum?.trim()?.toIntOrNull()
        val maximum = draft.maximum?.trim()?.toIntOrNull()
        if (minimum != null && maximum != null && minimum > maximum) {
            warning(
                RuleRes.string.rule_editor_issue_matcher_range,
                listOf(RuleEditorLabelRef(labelResId)),
                field = field,
                selectorIndex = selectorIndex,
            )
        }
    }

    /**
     * 校验字符串匹配器的正则表达式。
     *
     * 非法正则在写回时原样保留，但匹配阶段会失效，因此只做提示。
     *
     * @param matcher 字符串匹配器草稿
     * @param field 问题归属字段
     * @param labelResId 字段可读名称资源 ID
     * @param selectorIndex 列表项下标
     * @author Joker.X
     */
    private fun RuleEditorValidationBuilder.validateStringMatcher(
        matcher: StringMatcherDraft?,
        field: RuleEditorFieldKey,
        @StringRes labelResId: Int,
        selectorIndex: Int? = null,
    ) {
        val pattern = matcher?.pattern ?: return
        if (pattern.isBlank()) return
        if (runCatching { Regex(pattern) }.isFailure) {
            warning(
                RuleRes.string.rule_editor_issue_matcher_pattern_invalid,
                listOf(RuleEditorLabelRef(labelResId), pattern),
                field = field,
                selectorIndex = selectorIndex,
            )
        }
    }

    /**
     * 校验全局规则的应用例外列表。
     *
     * 包名缺失或重复会导致写回后例外合并失效，按阻断处理；界面与版本约束不合法只做提示。
     *
     * @param apps 应用例外列表
     * @author Joker.X
     */
    private fun RuleEditorValidationBuilder.validateAppExceptions(
        apps: List<GlobalAppDraft>,
        field: RuleEditorFieldKey = RuleField.APP_EXCEPTIONS,
    ) {
        val idCounts = apps.groupingBy { it.id }.eachCount()
        apps.forEachIndexed { index, app ->
            val appId = app.id.trim()
            if (appId.isEmpty()) {
                error(
                    RuleRes.string.rule_editor_issue_app_exception_empty,
                    listOf(index + 1),
                    field = field,
                    selectorIndex = index,
                )
            } else if ((idCounts[app.id] ?: 0) > 1) {
                error(
                    RuleRes.string.rule_editor_issue_app_exception_duplicate,
                    listOf(appId),
                    field = field,
                    selectorIndex = index,
                )
            }
            validateAppExceptionActivityIds(app.activityIds, appId, index, RuleListField.ACTIVITY_IDS.labelResId, field)
            validateAppExceptionActivityIds(app.excludeActivityIds, appId, index, RuleListField.EXCLUDE_ACTIVITY_IDS.labelResId, field)
            validateMatcher(
                matcher = app.versionCode,
                field = field,
                labelResId = RuleRes.string.rule_editor_matcher_version_code,
                selectorIndex = index,
            )
            validateStringMatcher(
                matcher = app.versionName,
                field = field,
                labelResId = RuleRes.string.rule_editor_matcher_version_name,
                selectorIndex = index,
            )
        }
    }

    /**
     * 校验应用例外中的页面名列表。
     *
     * @param values 页面名列表
     * @param appId 应用包名
     * @param index 应用例外下标
     * @param labelResId 列表字段可读名称资源 ID
     * @author Joker.X
     */
    private fun RuleEditorValidationBuilder.validateAppExceptionActivityIds(
        values: List<String>?,
        appId: String,
        index: Int,
        @StringRes labelResId: Int,
        field: RuleEditorFieldKey = RuleField.APP_EXCEPTIONS,
    ) {
        values.orEmpty().filter { it.isNotBlank() && !it.isValidActivityId() }.forEach { value ->
            warning(
                RuleRes.string.rule_editor_issue_app_exception_activity_invalid,
                listOf(appId.ifBlank { "#${index + 1}" }, RuleEditorLabelRef(labelResId), value),
                field = field,
                selectorIndex = index,
            )
        }
    }

    /**
     * 要求文本为整数。
     *
     * @param text 文本，为空表示未填写
     * @param field 问题归属字段
     * @param labelResId 字段可读名称资源 ID
     * @param labelArgs 字段名称的格式化参数
     * @param selectorIndex 列表项下标
     * @return 解析出的整数，未填写时返回 null
     * @author Joker.X
     */
    private fun RuleEditorValidationBuilder.requireInteger(
        text: String?,
        field: RuleEditorFieldKey,
        @StringRes labelResId: Int,
        labelArgs: List<Any> = emptyList(),
        selectorIndex: Int? = null,
    ): Int? {
        if (text == null || text.isBlank()) return null
        val value = text.trim().toIntOrNull()
        if (value == null) {
            error(
                RuleRes.string.rule_editor_issue_integer,
                listOf(RuleEditorLabelRef(labelResId, labelArgs), text),
                field = field,
                selectorIndex = selectorIndex,
            )
        }
        return value
    }

    /**
     * 以构建器风格收集问题。
     *
     * @param block 校验过程
     * @return 校验结果
     * @author Joker.X
     */
    private inline fun build(block: RuleEditorValidationBuilder.() -> Unit): RuleEditorValidation {
        val builder = RuleEditorValidationBuilder()
        builder.block()
        return RuleEditorValidation(builder.issues)
    }

    /**
     * 校验问题收集器。
     *
     * @author Joker.X
     */
    private class RuleEditorValidationBuilder {
        /** 已收集的问题。 */
        val issues = mutableListOf<RuleEditorIssue>()

        /**
         * 记录阻断保存的问题。
         *
         * @param messageResId 提示文案资源 ID
         * @param formatArgs 文案格式化参数
         * @param field 问题归属字段
         * @param selectorIndex 列表项下标
         * @param range 字符区间
         * @author Joker.X
         */
        fun error(
            @StringRes messageResId: Int,
            formatArgs: List<Any> = emptyList(),
            field: RuleEditorFieldKey? = null,
            selectorIndex: Int? = null,
            range: SourceRange? = null,
        ) {
            add(RuleEditorIssueLevel.Error, messageResId, formatArgs, field, selectorIndex, range)
        }

        /**
         * 记录仅提示的问题。
         *
         * @param messageResId 提示文案资源 ID
         * @param formatArgs 文案格式化参数
         * @param field 问题归属字段
         * @param selectorIndex 列表项下标
         * @param range 字符区间
         * @author Joker.X
         */
        fun warning(
            @StringRes messageResId: Int,
            formatArgs: List<Any> = emptyList(),
            field: RuleEditorFieldKey? = null,
            selectorIndex: Int? = null,
            range: SourceRange? = null,
        ) {
            add(RuleEditorIssueLevel.Warning, messageResId, formatArgs, field, selectorIndex, range)
        }

        /**
         * 追加外部产生的问题。
         *
         * @param issue 问题
         * @author Joker.X
         */
        fun add(issue: RuleEditorIssue) {
            issues += issue
        }

        /**
         * 构造并收集问题。
         *
         * @param level 问题等级
         * @param messageResId 提示文案资源 ID
         * @param formatArgs 文案格式化参数
         * @param field 问题归属字段
         * @param selectorIndex 列表项下标
         * @param range 字符区间
         * @author Joker.X
         */
        private fun add(
            level: RuleEditorIssueLevel,
            @StringRes messageResId: Int,
            formatArgs: List<Any>,
            field: RuleEditorFieldKey?,
            selectorIndex: Int?,
            range: SourceRange?,
        ) {
            issues += RuleEditorIssue(
                level = level,
                messageResId = messageResId,
                formatArgs = formatArgs,
                target = RuleEditorIssueTarget(field = field, selectorIndex = selectorIndex),
                range = range,
            )
        }
    }
}
