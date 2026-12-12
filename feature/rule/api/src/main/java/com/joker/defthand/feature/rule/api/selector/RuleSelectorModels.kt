package com.joker.defthand.feature.rule.api.selector

/**
 * 规则引擎共用的选择器类型模型。
 *
 * 类型模型用于校验选择器语法的属性与关系是否合法，构建成本较高，进程内只创建一次。
 *
 * @author Joker.X
 */
val ruleSelectorTypeModel: SelectorTypeModel by lazy { createDefaultSelectorTypeModel() }
