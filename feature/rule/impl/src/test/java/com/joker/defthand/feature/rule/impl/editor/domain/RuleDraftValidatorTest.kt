package com.joker.defthand.feature.rule.impl.editor.domain

import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.SubscriptionJson5
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftMutations
import com.joker.defthand.feature.rule.impl.editor.domain.RuleDraftValidator
import com.joker.defthand.feature.rule.api.model.CategoryDraft
import com.joker.defthand.feature.rule.api.model.GroupDraft
import com.joker.defthand.feature.rule.api.model.GroupField
import com.joker.defthand.feature.rule.api.model.GroupTextField
import com.joker.defthand.feature.rule.api.model.IntMatcherDraft
import com.joker.defthand.feature.rule.api.model.StringMatcherDraft
import com.joker.defthand.feature.rule.api.model.GlobalAppDraft
import com.joker.defthand.feature.rule.api.model.RuleField
import com.joker.defthand.feature.rule.api.model.SubscriptionInfoField
import com.joker.defthand.feature.rule.api.model.PositionDraft
import com.joker.defthand.feature.rule.api.model.RuleDraft
import com.joker.defthand.feature.rule.api.model.SubscriptionDraft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 规则编辑校验测试。
 *
 * 校验策略是「阻断保存的问题只覆盖保存后再读会静默变化的输入」，因此需要同时验证两件事：
 * 真实订阅打开后不应出现任何阻断类问题，而会丢数据的输入必须被拦住。
 *
 * 文案以资源 ID 表达，断言直接比对资源 ID，不依赖任何一种语言。
 *
 * @author Joker.X
 */
class RuleDraftValidatorTest {

    @Test
    fun realSubscriptionDraftsHaveNoBlockingIssue() {
        val subscription = realSubscription()
        val blocking = mutableListOf<String>()

        val globalKeys = subscription.globalGroups.map { it.key }.toSet()
        subscription.globalGroups.forEach { group ->
            val draft = RuleDraftMutations.groupDraft(subscription, RuleGroupScope.Global, null, group.key)
            assertNotNull(draft, "全局规则组应能读取到草稿")
            RuleDraftValidator.validateGroup(
                draft = draft,
                siblingGroupKeys = globalKeys - group.key,
                originalKey = group.key,
            ).issues.filter { it.isBlocking }.forEach { issue ->
                blocking += "全局组 ${group.name} ${issue.messageResId}"
            }
        }

        subscription.apps.forEach { app ->
            val appKeys = app.groups.map { it.key }.toSet()
            app.groups.forEach { group ->
                val draft = RuleDraftMutations.groupDraft(subscription, RuleGroupScope.App, app.id, group.key)
                assertNotNull(draft, "应用规则组应能读取到草稿")
                RuleDraftValidator.validateGroup(
                    draft = draft,
                    siblingGroupKeys = appKeys - group.key,
                    originalKey = group.key,
                ).issues.filter { it.isBlocking }.forEach { issue ->
                    blocking += "${app.id} ${group.name} ${issue.messageResId}"
                }
            }
        }

        assertEquals(emptyList(), blocking.take(10), "真实订阅打开编辑器时不应出现阻断保存的问题")
    }

    @Test
    fun nonNumericTextInNumericFieldBlocksSave() {
        val draft = GroupDraft(scope = RuleGroupScope.App, key = "0", name = "组", matchTime = "十秒")

        val validation = RuleDraftValidator.validateGroup(draft, originalKey = 0)

        assertTrue(validation.hasBlockingIssue, "数值字段写入非数字会丢值，必须阻断保存")
        assertNotNull(
            validation.firstBlockingFor(GroupField.MATCH_TIME),
            "问题应定位到匹配时限字段",
        )
    }

    @Test
    fun duplicateRuleKeyBlocksSave() {
        val group = GroupDraft(
            scope = RuleGroupScope.App,
            key = "0",
            name = "组",
            rules = listOf(
                RuleDraft(scope = RuleGroupScope.App, key = "1", matches = listOf("[text=\"a\"]")),
                RuleDraft(scope = RuleGroupScope.App, key = "1", matches = listOf("[text=\"b\"]")),
            ),
        )

        val groupValidation = RuleDraftValidator.validateGroup(group, originalKey = 0)
        val ruleValidation = RuleDraftValidator.validateRule(
            draft = group.rules[1],
            group = group,
            originalKey = null,
        )

        assertTrue(
            groupValidation.issues.any { it.messageResId == RuleRes.string.rule_editor_issue_rule_key_repeated },
            "组级校验应发现跨规则的重复键",
        )
        assertTrue(
            ruleValidation.issues.any { it.messageResId == RuleRes.string.rule_editor_issue_rule_key_duplicate },
            "规则表单自身也应拦截与其他规则重名",
        )
    }

    @Test
    fun duplicateGroupKeyBlocksSave() {
        val draft = GroupDraft(scope = RuleGroupScope.App, key = "7", name = "组")

        val validation = RuleDraftValidator.validateGroup(
            draft = draft,
            siblingGroupKeys = setOf(7),
            originalKey = null,
        )

        assertTrue(
            validation.issues.any { it.messageResId == RuleRes.string.rule_editor_issue_group_key_duplicate },
            "同作用域重复的规则组键必须被拦截",
        )
    }

    @Test
    fun sameGroupKeyIsNotDuplicateWhenEditingItself() {
        val draft = GroupDraft(scope = RuleGroupScope.App, key = "7", name = "组")

        val validation = RuleDraftValidator.validateGroup(
            draft = draft,
            siblingGroupKeys = setOf(7),
            originalKey = 7,
        )

        assertFalse(validation.hasBlockingIssue, "编辑自身时不应把自己算作重复键")
    }

    @Test
    fun invalidSelectorIsWarningNotBlocking() {
        val group = GroupDraft(scope = RuleGroupScope.App, key = "0", name = "组")
        val draft = RuleDraft(
            scope = RuleGroupScope.App,
            key = "1",
            matches = listOf("[text=\"未闭合\""),
        )

        val validation = RuleDraftValidator.validateRule(draft, group)

        assertFalse(validation.hasBlockingIssue, "选择器非法不改变落盘内容，不应阻断保存")
        val issue = assertNotNull(validation.firstFor(RuleField.MATCHES, 0), "非法选择器应带下标定位")
        assertEquals(RuleRes.string.rule_editor_issue_selector_invalid, issue.messageResId)
        assertNotNull(issue.range, "非法选择器应带字符区间用于高亮")
    }

    @Test
    fun missingPreKeyIsWarning() {
        val group = GroupDraft(scope = RuleGroupScope.App, key = "0", name = "组")
        val draft = RuleDraft(
            scope = RuleGroupScope.App,
            key = "1",
            matches = listOf("[text=\"a\"]"),
            preKeys = listOf("99"),
        )

        val validation = RuleDraftValidator.validateRule(draft, group)

        assertFalse(validation.hasBlockingIssue)
        val issue = validation.issues.firstOrNull {
            it.messageResId == RuleRes.string.rule_editor_issue_prekey_missing
        }
        assertNotNull(issue, "应提示前置 key 不存在")
        assertEquals(listOf<Any>(99), issue.formatArgs, "提示应带上缺失的前置键")
    }

    @Test
    fun nonNumericPreKeyBlocksSave() {
        val group = GroupDraft(scope = RuleGroupScope.App, key = "0", name = "组")
        val draft = RuleDraft(
            scope = RuleGroupScope.App,
            key = "1",
            matches = listOf("[text=\"a\"]"),
            preKeys = listOf("abc"),
        )

        val validation = RuleDraftValidator.validateRule(draft, group)

        assertTrue(validation.hasBlockingIssue, "前置 key 非整数会被静默丢弃，必须阻断保存")
        assertTrue(
            validation.issues.any { it.messageResId == RuleRes.string.rule_editor_issue_integer },
            "应提示必须是整数",
        )
    }

    @Test
    fun renamingRuleKeyWarnsAboutStaleReferences() {
        val group = GroupDraft(
            scope = RuleGroupScope.App,
            key = "0",
            name = "组",
            rules = listOf(
                RuleDraft(scope = RuleGroupScope.App, key = "1", matches = listOf("[text=\"a\"]")),
                RuleDraft(
                    scope = RuleGroupScope.App,
                    key = "2",
                    preKeys = listOf("1"),
                    matches = listOf("[text=\"b\"]"),
                ),
            ),
        )

        val validation = RuleDraftValidator.validateRule(
            draft = group.rules[0].copy(key = "9"),
            group = group,
            originalKey = 1,
        )

        assertTrue(
            validation.issues.any { it.messageResId == RuleRes.string.rule_editor_issue_rule_key_renamed },
            "规则键改名后应提示仍有规则引用旧键",
        )
    }

    @Test
    fun swipeActionWithoutArgumentIsWarning() {
        val group = GroupDraft(scope = RuleGroupScope.App, key = "0", name = "组")

        val validation = RuleDraftValidator.validateRule(
            draft = RuleDraft(
                scope = RuleGroupScope.App,
                key = "1",
                action = "swipe",
                matches = listOf("[text=\"a\"]"),
            ),
            group = group,
        )

        assertFalse(validation.hasBlockingIssue)
        assertNotNull(validation.firstFor(RuleField.SWIPE_ARG), "滑动动作缺少参数应被提示")
    }

    @Test
    fun invalidPositionExpressionIsWarning() {
        val group = GroupDraft(scope = RuleGroupScope.App, key = "0", name = "组")

        val validation = RuleDraftValidator.validateRule(
            draft = RuleDraft(
                scope = RuleGroupScope.App,
                key = "1",
                action = "clickCenter",
                matches = listOf("[text=\"a\"]"),
                position = PositionDraft(left = "宽度 * 0.5", top = "height * 0.1"),
            ),
            group = group,
        )

        assertFalse(validation.hasBlockingIssue, "坐标表达式非法不改变落盘内容")
        assertNotNull(validation.firstFor(RuleField.POSITION), "非法坐标表达式应被提示")
    }

    @Test
    fun validPositionExpressionPasses() {
        val group = GroupDraft(scope = RuleGroupScope.App, key = "0", name = "组")

        val validation = RuleDraftValidator.validateRule(
            draft = RuleDraft(
                scope = RuleGroupScope.App,
                key = "1",
                action = "clickCenter",
                matches = listOf("[text=\"a\"]"),
                position = PositionDraft(left = "width * 0.9269", top = "height * 0.113"),
            ),
            group = group,
        )

        assertNull(validation.firstFor(RuleField.POSITION), "合法坐标表达式不应产生问题")
    }

    @Test
    fun duplicateCategoryKeyBlocksSave() {
        val draft = SubscriptionDraft(
            name = "订阅",
            version = "1",
            categories = listOf(
                CategoryDraft(key = "0", name = "开屏广告"),
                CategoryDraft(key = "0", name = "局部广告"),
            ),
        )

        val validation = RuleDraftValidator.validateSubscription(draft)

        assertTrue(validation.hasBlockingIssue, "类别 key 重复会被去重丢弃")
    }

    @Test
    fun blankNamesAreWarnings() {
        val validation = RuleDraftValidator.validateSubscription(
            SubscriptionDraft(name = "  ", version = "1"),
        )

        assertFalse(validation.hasBlockingIssue, "名称留空可回退原值，不应阻断保存")
        assertNotNull(validation.firstFor(SubscriptionInfoField.NAME))
    }

    @Test
    fun subscriptionFieldErrorsFollowPageOrderAndSkipHiddenFields() {
        val draft = SubscriptionDraft(
            name = "  ",
            version = "十秒",
            categories = listOf(
                CategoryDraft(key = "0", name = "开屏广告"),
                CategoryDraft(key = "0", name = "开屏广告"),
            ),
        )

        val errors = RuleDraftValidator.validateSubscriptionFieldErrors(draft)
        assertEquals(
            listOf(SubscriptionEditorField.VERSION, SubscriptionEditorField.CATEGORIES),
            errors.keys.toList(),
            "字段错误应按页面展示顺序返回，名称留空仅产生警告",
        )
        assertEquals(
            RuleRes.string.rule_editor_issue_category_key_duplicate,
            errors[SubscriptionEditorField.CATEGORIES]?.messageResId,
            "同一字段只保留首个错误",
        )
        assertFalse(errors.containsKey(SubscriptionEditorField.GLOBAL_GROUPS), "全局规则组不参与订阅字段校验")
        assertFalse(errors.containsKey(SubscriptionEditorField.APPS), "应用规则组不参与订阅字段校验")

        val warnings = RuleDraftValidator.subscriptionFieldIssues(
            RuleDraftValidator.validateSubscription(draft),
            com.joker.defthand.feature.rule.api.model.RuleEditorIssueLevel.Warning,
        )
        assertEquals(
            listOf(SubscriptionEditorField.NAME, SubscriptionEditorField.CATEGORIES),
            warnings.keys.toList(),
            "字段警告应按页面展示顺序返回",
        )
    }

    @Test
    fun subscriptionFieldTabsFollowEnumOrder() {
        assertEquals(
            listOf(
                SubscriptionEditorField.NAME,
                SubscriptionEditorField.VERSION,
                SubscriptionEditorField.CATEGORIES,
                SubscriptionEditorField.GLOBAL_GROUPS,
                SubscriptionEditorField.APPS,
            ),
            SubscriptionEditorField.entries.toList(),
        )
        assertEquals(RuleEditorTab.Info, SubscriptionEditorField.NAME.tab)
        assertEquals(RuleEditorTab.Info, SubscriptionEditorField.VERSION.tab)
        assertEquals(RuleEditorTab.Category, SubscriptionEditorField.CATEGORIES.tab)
        assertEquals(RuleEditorTab.Global, SubscriptionEditorField.GLOBAL_GROUPS.tab)
        assertEquals(RuleEditorTab.App, SubscriptionEditorField.APPS.tab)
    }

    @Test
    fun fieldErrorsFollowDisplayOrder() {
        val group = GroupDraft(
            scope = RuleGroupScope.App,
            key = "0",
            name = "组",
            rules = listOf(
                RuleDraft(scope = RuleGroupScope.App, key = "1", matches = listOf("[text=\"a\"]")),
            ),
        )
        val draft = RuleDraft(
            scope = RuleGroupScope.App,
            key = "1",
            action = "swipe",
            matches = listOf("[text=\"a\"]"),
            preKeys = listOf("abc"),
            matchTime = "十秒",
            swipeArg = com.joker.defthand.feature.rule.api.model.SwipeDraft(duration = "abc"),
        )

        val errors = RuleDraftValidator.validateRuleFieldErrors(draft, group)

        assertEquals(
            listOf(RuleField.KEY, RuleField.SWIPE_ARG, RuleField.PRE_KEYS, RuleField.MATCH_TIME),
            errors.keys.toList(),
            "字段错误应按 RuleField 展示顺序返回",
        )
    }

    @Test
    fun hiddenFieldsAreNotValidated() {
        val group = GroupDraft(scope = RuleGroupScope.App, key = "0", name = "组")
        val draft = RuleDraft(
            scope = RuleGroupScope.App,
            key = "1",
            action = "swipe",
            matches = listOf("[text=\"a\"]"),
            position = PositionDraft(left = "宽度 * 0.5", top = "height * 0.1"),
            swipeArg = com.joker.defthand.feature.rule.api.model.SwipeDraft(
                start = PositionDraft(x = "宽度 * 0.5", y = "height * 0.8"),
                end = PositionDraft(x = "width * 0.5", y = "height * 0.2"),
                duration = "300",
            ),
        )

        val validation = RuleDraftValidator.validateRule(draft, group)

        assertNull(
            validation.firstFor(RuleField.POSITION),
            "滑动动作不展示坐标字段，坐标表达式不应参与校验",
        )
        val clickDraft = draft.copy(action = "clickCenter", position = null)
        val clickValidation = RuleDraftValidator.validateRule(clickDraft, group)
        assertNull(
            clickValidation.firstFor(RuleField.SWIPE_ARG),
            "非滑动动作不展示滑动字段，滑动参数不应参与校验",
        )
    }

    @Test
    fun swipeArgumentIsConditionallyRequired() {
        assertTrue(
            RuleField.SWIPE_ARG.isRequired(RuleDraft(scope = RuleGroupScope.App, action = "swipe")),
            "滑动动作下滑动参数为必填",
        )
        assertFalse(
            RuleField.SWIPE_ARG.isRequired(RuleDraft(scope = RuleGroupScope.App, action = "clickNode")),
            "非滑动动作下滑动参数不是必填",
        )
        assertFalse(
            RuleField.MATCHES.isRequired(RuleDraft(scope = RuleGroupScope.App, action = "swipe")),
            "选择器字段始终不标记为条件必填",
        )
    }

    @Test
    fun firstErrorMappingKeepsOnlyFirstIssuePerField() {
        val group = GroupDraft(scope = RuleGroupScope.App, key = "0", name = "组")
        val draft = RuleDraft(
            scope = RuleGroupScope.App,
            key = "1",
            matches = listOf("[text=\"a\"]"),
            preKeys = listOf("abc", "def"),
        )

        val errors = RuleDraftValidator.validateRuleFieldErrors(draft, group)

        assertEquals(RuleRes.string.rule_editor_issue_integer, errors[RuleField.PRE_KEYS]?.messageResId)
        assertEquals(0, errors[RuleField.PRE_KEYS]?.target?.selectorIndex, "同一字段只保留首个错误")
    }

    @Test
    fun globalAppExceptionsAreValidatedOnlyWhenOverridden() {
        val group = GroupDraft(scope = RuleGroupScope.Global, key = "0", name = "全局组")
        val draft = RuleDraft(
            scope = RuleGroupScope.Global,
            key = "1",
            matches = listOf("[text=\"a\"]"),
            apps = listOf(
                com.joker.defthand.feature.rule.api.model.GlobalAppDraft(id = ""),
                com.joker.defthand.feature.rule.api.model.GlobalAppDraft(id = "com.example.a"),
                com.joker.defthand.feature.rule.api.model.GlobalAppDraft(id = "com.example.a"),
            ),
        )

        val errors = RuleDraftValidator.validateRuleFieldErrors(draft, group)
        assertEquals(
            RuleRes.string.rule_editor_issue_app_exception_empty,
            errors[RuleField.APP_EXCEPTIONS]?.messageResId,
        )
        val duplicateErrors = RuleDraftValidator.validateRule(
            draft = draft.copy(apps = draft.apps?.drop(1)),
            group = group,
        ).issues.filter { it.messageResId == RuleRes.string.rule_editor_issue_app_exception_duplicate }
        assertTrue(duplicateErrors.isNotEmpty(), "重复应用例外应被拦截")
        val noOverride = RuleDraftValidator.validateRuleFieldErrors(draft.copy(apps = null), group)
        assertNull(noOverride[RuleField.APP_EXCEPTIONS], "未开启应用覆盖时不校验应用例外")
    }

    @Test
    fun groupFieldErrorsFollowDisplayOrder() {
        val draft = GroupDraft(
            scope = RuleGroupScope.App,
            appId = "com.example.app",
            key = "abc",
            name = "组",
            matchTime = "十秒",
            versionCode = IntMatcherDraft(include = listOf("x")),
            rules = listOf(
                RuleDraft(
                    scope = RuleGroupScope.App,
                    key = "1",
                    matches = listOf("[text=\"a\"]"),
                    preKeys = listOf("abc"),
                ),
            ),
        )

        val errors = RuleDraftValidator.validateGroupFieldErrors(draft)

        assertEquals(
            listOf(GroupField.RULES, GroupField.KEY, GroupField.MATCH_TIME, GroupField.VERSION_CODE),
            errors.keys.toList(),
            "字段错误应按 GroupField 展示顺序返回",
        )
        assertEquals(RuleRes.string.rule_editor_issue_integer, errors[GroupField.KEY]?.messageResId)
        assertEquals(RuleRes.string.rule_editor_issue_integer, errors[GroupField.MATCH_TIME]?.messageResId)
        assertEquals(RuleRes.string.rule_editor_issue_matcher_integer, errors[GroupField.VERSION_CODE]?.messageResId)
    }

    @Test
    fun groupHiddenScopeFieldsAreNotValidated() {
        val appDraft = GroupDraft(
            scope = RuleGroupScope.App,
            appId = "com.example.app",
            key = "0",
            name = "应用组",
            apps = listOf(GlobalAppDraft(id = "")),
        )
        val appErrors = RuleDraftValidator.validateGroupFieldErrors(appDraft)
        assertNull(appErrors[GroupField.APPS], "应用规则组不展示应用例外，空包名不应参与校验")

        val globalDraft = GroupDraft(
            scope = RuleGroupScope.Global,
            key = "0",
            name = "全局组",
            activityIds = listOf("非法界面"),
            versionCode = IntMatcherDraft(include = listOf("x")),
            versionName = StringMatcherDraft(pattern = "["),
        )
        val globalValidation = RuleDraftValidator.validateGroup(globalDraft)
        assertFalse(globalValidation.hasBlockingIssue, "全局规则组不展示版本匹配器，非法版本号不应阻断")
        assertNull(globalValidation.firstFor(GroupField.VERSION_CODE), "全局规则组不校验版本号匹配器")
        assertNull(globalValidation.firstFor(GroupField.ACTIVITY_IDS), "全局规则组不校验生效界面")
    }

    @Test
    fun groupFieldFirstErrorMappingKeepsFirstIssuePerField() {
        val draft = GroupDraft(
            scope = RuleGroupScope.Global,
            key = "0",
            name = "全局组",
            apps = listOf(
                GlobalAppDraft(id = ""),
                GlobalAppDraft(id = "com.example.a"),
                GlobalAppDraft(id = "com.example.a"),
            ),
        )

        val errors = RuleDraftValidator.validateGroupFieldErrors(draft)

        assertEquals(RuleRes.string.rule_editor_issue_app_exception_empty, errors[GroupField.APPS]?.messageResId)
        assertEquals(0, errors[GroupField.APPS]?.target?.selectorIndex, "同一字段只保留首个错误")
    }

    @Test
    fun onlyGroupNameIsRequired() {
        val appDraft = GroupDraft(scope = RuleGroupScope.App, appId = "com.example.app")
        val globalDraft = GroupDraft(scope = RuleGroupScope.Global)

        GroupField.entries.forEach { field ->
            val expected = field == GroupField.NAME
            assertEquals(expected, field.isRequired(appDraft), "${field.name} 在应用规则组的必填标记不正确")
            assertEquals(expected, field.isRequired(globalDraft), "${field.name} 在全局规则组的必填标记不正确")
        }
    }

    @Test
    fun blankGroupNameBlocksSavingAsFirstError() {
        val draft = GroupDraft(
            scope = RuleGroupScope.App,
            appId = "com.example.app",
            key = "abc",
            name = "  ",
            matchTime = "十秒",
        )

        val validation = RuleDraftValidator.validateGroup(draft)
        assertTrue(validation.hasBlockingIssue, "规则组名称留空应阻断保存")

        val errors = RuleDraftValidator.validateGroupFieldErrors(draft)
        assertEquals(GroupField.NAME, errors.keys.first(), "名称错误应排在最前")
        assertEquals(
            RuleRes.string.rule_editor_issue_group_name,
            errors[GroupField.NAME]?.messageResId,
        )
    }

    /**
     * 读取真实订阅。
     *
     * @return 订阅数据
     * @author Joker.X
     */
    private fun realSubscription(): RawSubscription {
        val stream = checkNotNull(RuleDraftValidatorTest::class.java.getResourceAsStream("/mrlc-v152.json5")) {
            "缺少测试资源 mrlc-v152.json5"
        }
        return SubscriptionJson5.decode(stream.bufferedReader().use { it.readText() })
    }
}
