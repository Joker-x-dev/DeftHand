package com.joker.defthand.feature.rule.impl.editor.state

/**
 * 应用编辑页状态。
 *
 * 应用本身只有包名与名称两个字段，其余内容都在它的规则组里，因此页面状态以规则组列表为主。
 *
 * @param loaded 是否已读取到订阅正文
 * @param appId 应用包名
 * @param appName 应用名称，订阅未声明时为空
 * @param groups 该应用的规则组
 * @author Joker.X
 */
data class RuleEditorAppUiState(
    val loaded: Boolean = false,
    val appId: String = "",
    val appName: String? = null,
    val groups: List<RuleEditorGroupRow> = emptyList(),
) {
    /** 页面标题：有名称用名称，否则退回包名。 */
    val title: String
        get() = appName ?: appId
}
