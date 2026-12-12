package com.joker.defthand.feature.rule.impl.editor.state

import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope
import com.joker.defthand.feature.rule.api.model.GroupDraft
import com.joker.defthand.feature.rule.api.model.RuleEditorValidation

/**
 * 规则组编辑页中的规则条目。
 *
 * 规则字段在规则编辑页维护，本页只展示定位信息与选择器摘要，便于快速判断组内规则的构成。
 *
 * @param index 规则在组内的下标，规则允许没有键，因此定位使用下标
 * @param ruleKey 规则键，未声明时为空
 * @param name 规则名称，未命名时为空
 * @param action 动作名称，未声明时按节点点击处理
 * @param selectorPreview 首条选择器摘要，未填写时为空
 * @param valid 选择器是否全部合法
 * @author Joker.X
 */
data class RuleEditorRuleRow(
    val index: Int,
    val ruleKey: Int?,
    val name: String?,
    val action: String,
    val selectorPreview: String?,
    val valid: Boolean,
    /** 该规则无法触发时的原因文案资源 ID；为空表示没有问题 */
    val problemResId: Int? = null,
)

/**
 * 规则组编辑页状态。
 *
 * @param loaded 草稿是否已加载完成
 * @param missing 目标规则组是否已不存在
 * @param isNew 是否为新建规则组
 * @param scope 作用域
 * @param appId 所属应用包名，全局规则组为空
 * @param appName 所属应用名称，未安装或全局规则组时为空
 * @param originalKey 编辑前的规则组键，新建时为空
 * @param draft 规则组草稿
 * @param validation 草稿校验结果
 * @param appExceptionCount 规则组级应用例外数量，仅全局规则组使用
 * @param rules 组内规则条目
 * @param installedApps 设备上已安装的应用，按名称排序，供应用例外选择使用
 * @author Joker.X
 */
data class RuleEditorGroupUiState(
    val loaded: Boolean = false,
    val missing: Boolean = false,
    val isNew: Boolean = false,
    val scope: RuleGroupScope = RuleGroupScope.App,
    val appId: String? = null,
    val appName: String? = null,
    val originalKey: Int? = null,
    val draft: GroupDraft = GroupDraft(scope = RuleGroupScope.App),
    val validation: RuleEditorValidation = RuleEditorValidation(),
    val appExceptionCount: Int = 0,
    val rules: List<RuleEditorRuleRow> = emptyList(),
    val installedApps: List<InstalledAppRow> = emptyList(),
) {
    /** 是否为全局规则组。 */
    val isGlobal: Boolean
        get() = scope == RuleGroupScope.Global

    /** 是否存在阻断保存的校验问题。 */
    val hasBlockingIssue: Boolean
        get() = validation.hasBlockingIssue

    /** 阻断类问题数量，用于底部提示。 */
    val blockingIssueCount: Int
        get() = validation.issues.count { it.isBlocking }

    /** 是否允许保存。 */
}
