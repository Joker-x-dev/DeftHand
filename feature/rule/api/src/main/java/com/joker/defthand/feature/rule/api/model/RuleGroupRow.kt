package com.joker.defthand.feature.rule.api.model

import com.joker.defthand.feature.rule.api.model.RuleGroupPolicy

/**
 * 规则组列表中的单个规则组。
 *
 * @param subscriptionId 所属订阅 ID
 * @param appId 所属应用包名，全局规则组为 null
 * @param groupKey 规则组键
 * @param name 规则组名称
 * @param desc 规则组说明
 * @param ruleCount 规则条数
 * @param checked 当前是否启用
 * @param global 是否为全局规则组
 * @param canEnable 是否允许用户开启，内置禁用等情况下为 false
 * @param restriction 不可用原因，为空表示正常
 * @param customSetting 是否存在用户自定义配置
 * @author Joker.X
 */
data class RuleGroupRow(
    val subscriptionId: Long = 0L,
    val appId: String?,
    val groupKey: Int,
    val name: String,
    val desc: String?,
    val ruleCount: Int,
    val checked: Boolean,
    val global: Boolean,
    val canEnable: Boolean = true,
    val restriction: RuleGroupPolicy.RuleRestriction? = null,
    val customSetting: Boolean = false,
)
