package com.joker.defthand.feature.rule.impl.editor.domain

import androidx.annotation.StringRes
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.selector.SelectorDiagnostics
import com.joker.defthand.feature.rule.api.selector.SourceRange
import com.joker.defthand.feature.rule.api.util.isValidActivityId
import com.joker.defthand.feature.rule.api.model.CategoryDraft
import com.joker.defthand.feature.rule.api.model.GroupDraft
import com.joker.defthand.feature.rule.api.model.GroupListField
import com.joker.defthand.feature.rule.api.model.GroupTextField
import com.joker.defthand.feature.rule.api.model.IntMatcherDraft
import com.joker.defthand.feature.rule.api.model.PositionDraft
import com.joker.defthand.feature.rule.api.model.RuleDraft
import com.joker.defthand.feature.rule.api.model.RuleEditorIssue
import com.joker.defthand.feature.rule.api.model.RuleEditorIssueLevel
import com.joker.defthand.feature.rule.api.model.RuleEditorIssueTarget
import com.joker.defthand.feature.rule.api.model.RuleEditorLabelRef
import com.joker.defthand.feature.rule.api.model.RuleEditorOptions
import com.joker.defthand.feature.rule.api.model.RuleEditorValidation
import com.joker.defthand.feature.rule.api.model.SubscriptionDraft
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 规则编辑草稿校验。
 *
 * 校验口径与订阅写回链路绑定：阻断保存的问题只覆盖「保存后再读会静默变化」的输入，
 * 例如数值字段写入非数字、规则键与同组重名；这类问题若不拦住，用户会看到保存成功但字段被丢弃。
 * 选择器语法、缺失的选择器、失效的前置键等问题不改变落盘内容，因此只做提示。
 *
 * 选择器校验直接复用 [SelectorDiagnostics]，与订阅加载阶段的判定完全同源。
 * 文案以资源 ID 与格式化参数表达，校验器本身不接触 Android 资源上下文，便于单元测试断言。
 *
 * @author Joker.X
 */
object RuleDraftValidator {

    /** 需要校验的选择器字段名。 */
    private val selectorFields = listOf("matches", "anyMatches", "excludeMatches", "excludeAllMatches")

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

    /**
     * 校验订阅信息与规则类别。
     *
     * @param draft 订阅草稿
     * @return 校验结果
     * @author Joker.X
     */
    fun validateSubscription(draft: SubscriptionDraft): RuleEditorValidation = build {
        if (draft.name.isBlank()) {
            warning(RuleRes.string.rule_editor_issue_subscription_name, field = "name")
        }
        requireInteger(draft.version, "version", RuleRes.string.rule_editor_info_version)
        draft.categories.forEachIndexed { index, category ->
            validateCategory(category, index, draft.categories)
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
    ): RuleEditorValidation = build {
        if (draft.name.isBlank()) {
            warning(RuleRes.string.rule_editor_issue_group_name, field = GroupTextField.NAME.name)
        } else if (draft.name in siblingGroupNames) {
            warning(RuleRes.string.rule_editor_issue_group_name_duplicate, field = GroupTextField.NAME.name)
        }

        val key = requireInteger(
            text = draft.key,
            field = GroupTextField.KEY.name,
            labelResId = RuleRes.string.rule_editor_field_key,
        )
        if (key != null && key != originalKey && key in siblingGroupKeys) {
            error(
                RuleRes.string.rule_editor_issue_group_key_duplicate,
                listOf(key),
                field = GroupTextField.KEY.name,
            )
        }

        groupNumericFields.forEach { field ->
            requireInteger(
                text = field.valueOf(draft),
                field = field.name,
                labelResId = field.labelResId,
            )
        }

        if (draft.resetMatch != null && draft.resetMatch !in RuleEditorOptions.RESET_MATCHES) {
            warning(
                RuleRes.string.rule_editor_issue_reset_match,
                listOf(RuleEditorOptions.RESET_MATCHES.joinToString(" / ")),
                field = "resetMatch",
            )
        }

        validateActivityIds(draft.activityIds, GroupListField.ACTIVITY_IDS)
        validateActivityIds(draft.excludeActivityIds, GroupListField.EXCLUDE_ACTIVITY_IDS)
        validateMatcher(draft.versionCode, "versionCode", RuleRes.string.rule_editor_matcher_version_code)

        // 单条规则的校验会排除自身，跨规则的重复键必须在这里统一检查
        draft.rules
            .mapNotNull { it.key?.trim()?.takeIf(String::isNotEmpty)?.toIntOrNull() }
            .groupingBy { it }
            .eachCount()
            .filterValues { count -> count > 1 }
            .forEach { (key, count) ->
                error(
                    RuleRes.string.rule_editor_issue_rule_key_repeated,
                    listOf(key, count),
                    field = RULE_FIELD_KEY,
                )
            }

        draft.rules.forEachIndexed { index, rule ->
            val ruleValidation = validateRule(rule, draft, originalKey = rule.key?.trim()?.toIntOrNull())
            ruleValidation.issues.forEach { issue ->
                add(issue.copy(ruleIndex = index, scope = draft.scope))
            }
        }
    }

    /**
     * 校验规则表单。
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
    ): RuleEditorValidation = build {
        val key = requireInteger(draft.key, RULE_FIELD_KEY, RuleRes.string.rule_editor_field_rule_key)
        val siblingKeys = group.rules
            .mapNotNull { it.key?.trim()?.toIntOrNull() }
            .filter { it != originalKey }
            .toSet()
        if (key != null && key in siblingKeys) {
            error(
                RuleRes.string.rule_editor_issue_rule_key_duplicate,
                listOf(key),
                field = RULE_FIELD_KEY,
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
                    field = RULE_FIELD_KEY,
                )
            }
        }

        ruleNumericFields.forEach { (field, labelResId) ->
            requireInteger(draft.textOf(field), field, labelResId)
        }

        draft.action?.let { action ->
            if (action !in RuleEditorOptions.ACTIONS) {
                warning(
                    RuleRes.string.rule_editor_issue_action_unknown,
                    listOf(action),
                    field = "action",
                )
            }
        }

        if (draft.resetMatch != null && draft.resetMatch !in RuleEditorOptions.RESET_MATCHES) {
            warning(
                RuleRes.string.rule_editor_issue_reset_match,
                listOf(RuleEditorOptions.RESET_MATCHES.joinToString(" / ")),
                field = "resetMatch",
            )
        }

        // 前置键必须是整数，否则写回时会被静默丢弃
        draft.preKeys.forEachIndexed { index, text ->
            if (text.trim().toIntOrNull() == null) {
                error(
                    RuleRes.string.rule_editor_issue_integer,
                    listOf(RuleEditorLabelRef(RuleRes.string.rule_editor_label_prekey), text),
                    field = "preKeys",
                    selectorIndex = index,
                )
            }
        }
        val groupKeys = group.rules.mapNotNull { it.key?.trim()?.toIntOrNull() }.toSet()
        draft.preKeys
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it !in groupKeys }
            .distinct()
            .forEach { missing ->
                warning(
                    RuleRes.string.rule_editor_issue_prekey_missing,
                    listOf(missing),
                    field = "preKeys",
                )
            }

        validateSelectors(draft)
        validatePosition(draft.position)
        validateSwipe(draft)
        validateActivityIds(draft.activityIds, GroupListField.ACTIVITY_IDS)
        validateActivityIds(draft.excludeActivityIds, GroupListField.EXCLUDE_ACTIVITY_IDS)
        validateMatcher(draft.versionCode, "versionCode", RuleRes.string.rule_editor_matcher_version_code)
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
        category: CategoryDraft,
        index: Int,
        all: List<CategoryDraft>,
    ) {
        if (category.name.isBlank()) {
            warning(
                RuleRes.string.rule_editor_issue_category_name,
                listOf(index + 1),
                field = "categories",
            )
        } else if (all.count { it.name == category.name } > 1) {
            warning(
                RuleRes.string.rule_editor_issue_category_name_duplicate,
                listOf(category.name),
                field = "categories",
            )
        }
        val key = requireInteger(
            text = category.key,
            field = "categories",
            labelResId = RuleRes.string.rule_editor_label_category_key,
            labelArgs = listOf(index + 1),
        )
        if (key != null && all.count { it.key?.trim()?.toIntOrNull() == key } > 1) {
            error(
                RuleRes.string.rule_editor_issue_category_key_duplicate,
                listOf(key),
                field = "categories",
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
        selectorFields.forEach { field ->
            draft.selectorsOf(field).forEachIndexed { index, selector ->
                val diagnostic = SelectorDiagnostics.diagnose(selector) ?: return@forEachIndexed
                warning(
                    RuleRes.string.rule_editor_issue_selector_invalid,
                    listOf(field, index + 1, diagnostic.message),
                    field = field,
                    selectorIndex = index,
                    range = diagnostic.range,
                )
            }
        }
        if (draft.matches.isEmpty() && draft.anyMatches.isEmpty()) {
            warning(RuleRes.string.rule_editor_issue_no_selector, field = "matches")
        }
    }

    /**
     * 校验坐标位置表达式。
     *
     * 表达式非法时规则组会被标记为非法，但内容仍原样保留，因此只做提示。
     *
     * @param position 位置草稿
     * @author Joker.X
     */
    private fun RuleEditorValidationBuilder.validatePosition(position: PositionDraft?) {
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
            warning(RuleRes.string.rule_editor_issue_position, field = "position")
        }
    }

    /**
     * 校验滑动参数。
     *
     * @param draft 规则草稿
     * @author Joker.X
     */
    private fun RuleEditorValidationBuilder.validateSwipe(draft: RuleDraft) {
        if (!RuleEditorOptions.needsSwipeArgument(draft.action)) {
            if (draft.swipeArg != null && draft.action != null) {
                warning(RuleRes.string.rule_editor_issue_swipe_unused, field = "swipeArg")
            }
            return
        }
        val swipe = draft.swipeArg
        if (swipe == null) {
            warning(RuleRes.string.rule_editor_issue_swipe_required, field = "swipeArg")
            return
        }
        requireInteger(swipe.duration, "swipeArg", RuleRes.string.rule_editor_field_swipe_duration)
        validatePosition(swipe.start)
        validatePosition(swipe.end)
    }

    /**
     * 校验页面名列表。
     *
     * @param values 页面名列表
     * @param field 列表字段
     * @author Joker.X
     */
    private fun RuleEditorValidationBuilder.validateActivityIds(
        values: List<String>?,
        field: GroupListField,
    ) {
        values.orEmpty().filter { it.isNotBlank() && !it.isValidActivityId() }.forEach { value ->
            warning(
                RuleRes.string.rule_editor_issue_activity_invalid,
                listOf(RuleEditorLabelRef(field.labelResId), value),
                field = field.name,
            )
        }
    }

    /**
     * 校验整数匹配器中的取值列表。
     *
     * 取值列表里的非数字项写回时会被丢弃，因此按阻断处理。
     *
     * @param matcher 匹配器草稿
     * @param field 字段名
     * @param labelResId 字段可读名称资源 ID
     * @author Joker.X
     */
    private fun RuleEditorValidationBuilder.validateMatcher(
        matcher: IntMatcherDraft?,
        field: String,
        @StringRes labelResId: Int,
    ) {
        val draft = matcher ?: return
        requireInteger(draft.minimum, field, RuleRes.string.rule_editor_matcher_minimum)
        requireInteger(draft.maximum, field, RuleRes.string.rule_editor_matcher_maximum)
        draft.include.forEach { value ->
            if (value.trim().toIntOrNull() == null) {
                error(
                    RuleRes.string.rule_editor_issue_matcher_integer,
                    listOf(RuleEditorLabelRef(labelResId), value),
                    field = field,
                )
            }
        }
        draft.exclude.forEach { value ->
            if (value.trim().toIntOrNull() == null) {
                error(
                    RuleRes.string.rule_editor_issue_matcher_integer,
                    listOf(RuleEditorLabelRef(labelResId), value),
                    field = field,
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
            )
        }
    }

        /**
     * 要求文本为整数。
     *
     * @param text 文本，为空表示未填写
     * @param field 字段名
     * @param labelResId 字段可读名称资源 ID
     * @param labelArgs 字段名称的格式化参数
     * @return 解析出的整数，未填写时返回 null
     * @author Joker.X
     */
    private fun RuleEditorValidationBuilder.requireInteger(
        text: String?,
        field: String,
        @StringRes labelResId: Int,
        labelArgs: List<Any> = emptyList(),
    ): Int? {
        if (text == null || text.isBlank()) return null
        val value = text.trim().toIntOrNull()
        if (value == null) {
            error(
                RuleRes.string.rule_editor_issue_integer,
                listOf(RuleEditorLabelRef(labelResId, labelArgs), text),
                field = field,
            )
        }
        return value
    }

    /**
     * 读取规则草稿中的数值文本。
     *
     * @param field 字段名
     * @return 数值文本
     * @author Joker.X
     */
    private fun RuleDraft.textOf(field: String): String? = when (field) {
        "order" -> order
        "matchTime" -> matchTime
        "matchDelay" -> matchDelay
        "actionCd" -> actionCd
        "actionCdKey" -> actionCdKey
        "actionDelay" -> actionDelay
        "actionMaximum" -> actionMaximum
        "actionMaximumKey" -> actionMaximumKey
        "forcedTime" -> forcedTime
        "priorityTime" -> priorityTime
        "priorityActionMaximum" -> priorityActionMaximum
        else -> null
    }

    /**
     * 读取规则草稿中的选择器列表。
     *
     * @param field 字段名
     * @return 选择器列表
     * @author Joker.X
     */
    private fun RuleDraft.selectorsOf(field: String): List<String> = when (field) {
        "matches" -> matches
        "anyMatches" -> anyMatches
        "excludeMatches" -> excludeMatches
        "excludeAllMatches" -> excludeAllMatches
        else -> emptyList()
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
         * @param field 字段名
         * @param selectorIndex 选择器下标
         * @param range 字符区间
         * @author Joker.X
         */
        fun error(
            @StringRes messageResId: Int,
            formatArgs: List<Any> = emptyList(),
            field: String? = null,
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
         * @param field 字段名
         * @param selectorIndex 选择器下标
         * @param range 字符区间
         * @author Joker.X
         */
        fun warning(
            @StringRes messageResId: Int,
            formatArgs: List<Any> = emptyList(),
            field: String? = null,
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
         * @param field 字段名
         * @param selectorIndex 选择器下标
         * @param range 字符区间
         * @author Joker.X
         */
        private fun add(
            level: RuleEditorIssueLevel,
            @StringRes messageResId: Int,
            formatArgs: List<Any>,
            field: String?,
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

    /** 需要按整数校验的规则字段与对应文案资源。 */
    private val ruleNumericFields = listOf(
        "order" to RuleRes.string.rule_editor_field_order,
        "matchTime" to RuleRes.string.rule_editor_field_match_time,
        "matchDelay" to RuleRes.string.rule_editor_field_match_delay,
        "actionCd" to RuleRes.string.rule_editor_field_action_cd,
        "actionCdKey" to RuleRes.string.rule_editor_field_action_cd_key,
        "actionDelay" to RuleRes.string.rule_editor_field_action_delay,
        "actionMaximum" to RuleRes.string.rule_editor_field_action_maximum,
        "actionMaximumKey" to RuleRes.string.rule_editor_field_action_maximum_key,
        "forcedTime" to RuleRes.string.rule_editor_field_forced_time,
        "priorityTime" to RuleRes.string.rule_editor_field_priority_time,
        "priorityActionMaximum" to RuleRes.string.rule_editor_field_priority_action_maximum,
    )

    /** 规则键字段名。 */
    private const val RULE_FIELD_KEY = "key"
}
