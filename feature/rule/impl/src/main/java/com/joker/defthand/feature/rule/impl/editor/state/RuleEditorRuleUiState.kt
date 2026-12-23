package com.joker.defthand.feature.rule.impl.editor.state

import com.joker.defthand.feature.rule.api.model.GroupDraft
import com.joker.defthand.feature.rule.api.model.RuleDraft
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope

/**
 * 规则编辑页阶段状态。
 *
 * 页面只承载加载阶段，草稿、校验与保存状态由表单 ViewModel 独立暴露。
 *
 * @author Joker.X
 */
sealed interface RuleEditorRuleUiState {
    /** 正在读取订阅正文与规则草稿。 */
    data object Loading : RuleEditorRuleUiState

    /** 目标订阅、规则组或规则已不存在。 */
    data object Missing : RuleEditorRuleUiState

    /** 草稿已加载，可以编辑。 */
    data object Ready : RuleEditorRuleUiState
}

/**
 * 规则编辑页的静态元信息。
 *
 * 这些信息来自订阅正文与设备应用列表，不随草稿输入变化；[group] 用于展示跟随规则组时的实际取值，
 * 规则允许没有 `key`，因此定位使用组内下标，[originalKey] 只用于判断下标是否仍指向同一条规则。
 *
 * @param isNew 是否为新建规则
 * @param scope 作用域
 * @param appId 所属应用包名，全局规则组为空
 * @param groupKey 所属规则组键
 * @param groupName 所属规则组名称
 * @param originalKey 编辑前的规则键，用于保存时校验下标
 * @param group 所属规则组草稿
 * @param availablePreKeys 同组其它规则的键，作为前置键候选
 * @param installedApps 设备上已安装的应用，按名称排序，供规则级应用例外选择使用
 * @author Joker.X
 */
data class RuleEditorRuleMeta(
    val isNew: Boolean = false,
    val scope: RuleGroupScope = RuleGroupScope.App,
    val appId: String? = null,
    val groupKey: Int = 0,
    val groupName: String = "",
    val originalKey: Int? = null,
    val group: GroupDraft? = null,
    val availablePreKeys: List<Int> = emptyList(),
    val installedApps: List<InstalledAppRow> = emptyList(),
) {
    /** 是否为全局规则。 */
    val isGlobal: Boolean
        get() = scope == RuleGroupScope.Global
}

/**
 * 规则编辑页表单校验的初始值来源。
 *
 * @param scope 规则作用域
 * @author Joker.X
 */
fun initialRuleDraft(scope: RuleGroupScope): RuleDraft = RuleDraft(scope = scope)
