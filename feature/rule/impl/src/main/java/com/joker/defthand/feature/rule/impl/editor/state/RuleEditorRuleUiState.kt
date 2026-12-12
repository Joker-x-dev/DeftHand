package com.joker.defthand.feature.rule.impl.editor.state

import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope
import com.joker.defthand.feature.rule.api.model.GroupDraft
import com.joker.defthand.feature.rule.api.model.RuleDraft
import com.joker.defthand.feature.rule.api.model.RuleEditorValidation

/**
 * 规则编辑页状态。
 *
 * [group] 是所属规则组草稿，页面用它展示「跟随规则组」时的实际取值；规则允许没有 `key`，
 * 因此定位使用组内下标，[originalKey] 只用于判断下标是否仍指向同一条规则。
 *
 * @param loaded 草稿是否已加载完成
 * @param missing 目标规则是否已不存在
 * @param isNew 是否为新建规则
 * @param scope 作用域
 * @param appId 所属应用包名，全局规则组为空
 * @param groupKey 所属规则组键
 * @param groupName 所属规则组名称
 * @param originalIndex 编辑前的规则下标，新建时为空
 * @param originalKey 编辑前的规则键，用于保存时校验下标
 * @param draft 规则草稿
 * @param group 所属规则组草稿
 * @param validation 草稿校验结果
 * @param availablePreKeys 同组其它规则的键，作为前置键候选
 * @param installedApps 设备上已安装的应用，按名称排序，供规则级应用例外选择使用
 * @author Joker.X
 */
data class RuleEditorRuleUiState(
    val loaded: Boolean = false,
    val missing: Boolean = false,
    val isNew: Boolean = false,
    val scope: RuleGroupScope = RuleGroupScope.App,
    val appId: String? = null,
    val groupKey: Int = 0,
    val groupName: String = "",
    val originalIndex: Int? = null,
    val originalKey: Int? = null,
    val draft: RuleDraft = RuleDraft(scope = RuleGroupScope.App),
    val group: GroupDraft? = null,
    val validation: RuleEditorValidation = RuleEditorValidation(),
    val availablePreKeys: List<Int> = emptyList(),
    val installedApps: List<InstalledAppRow> = emptyList(),
    /** AI 写选择器状态 */
    val authoring: RuleEditorAuthoringUiState = RuleEditorAuthoringUiState(),
) {
    /** 是否为全局规则。 */
    val isGlobal: Boolean
        get() = scope == RuleGroupScope.Global

    /** 是否存在阻断保存的校验问题。 */
    val hasBlockingIssue: Boolean
        get() = validation.hasBlockingIssue

    /** 是否允许保存。 */
}
