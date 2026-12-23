package com.joker.defthand.feature.rule.impl.editor.state

import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope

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
 * @param problemResId 该规则无法触发时的原因文案资源 ID；为空表示没有问题
 * @author Joker.X
 */
data class RuleEditorRuleRow(
    val index: Int,
    val ruleKey: Int?,
    val name: String?,
    val action: String,
    val selectorPreview: String?,
    val valid: Boolean,
    val problemResId: Int? = null,
)

/**
 * 规则组编辑页阶段状态。
 *
 * 页面只通过阶段决定加载、缺失或表单骨架；草稿、校验与保存状态由表单 ViewModel 独立提供。
 *
 * @author Joker.X
 */
sealed interface RuleEditorGroupUiState {
    /** 正在读取规则组草稿。 */
    data object Loading : RuleEditorGroupUiState

    /** 目标规则组或订阅已不存在。 */
    data object Missing : RuleEditorGroupUiState

    /** 草稿已就绪，可进入表单编辑。 */
    data object Ready : RuleEditorGroupUiState
}

/**
 * 规则组编辑页元信息。
 *
 * 元信息不随草稿输入变化，仅在加载、保存或应用信息更新时变更。
 *
 * @param isNew 是否为尚未落盘的新建规则组
 * @param scope 作用域
 * @param appId 所属应用包名，全局规则组为空
 * @param appName 所属应用名称，未安装或全局规则组时为空
 * @param originalKey 编辑前的规则组键，新建时为空
 * @param installedApps 设备上已安装的应用，按名称排序，供应用例外选择使用
 * @author Joker.X
 */
data class RuleEditorGroupMeta(
    val isNew: Boolean = false,
    val scope: RuleGroupScope = RuleGroupScope.App,
    val appId: String? = null,
    val appName: String? = null,
    val originalKey: Int? = null,
    val installedApps: List<InstalledAppRow> = emptyList(),
) {
    /** 是否为全局规则组。 */
    val isGlobal: Boolean get() = scope == RuleGroupScope.Global
}
