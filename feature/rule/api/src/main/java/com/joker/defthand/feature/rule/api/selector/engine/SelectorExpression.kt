package com.joker.defthand.feature.rule.api.selector.engine

import com.joker.defthand.feature.rule.api.selector.LogicalOperator
import com.joker.defthand.feature.rule.api.selector.property.PropertySelector
import com.joker.defthand.feature.rule.api.selector.relation.RelationSelector

sealed class SelectorExpression

class UnitSelectorExpression(
    val propertySelectors: List<PropertySelector>,
    val relations: List<RelationSelector>,
) : SelectorExpression()

class LogicalSelectorExpression(
    val left: SelectorExpression,
    val operator: LogicalOperator,
    val right: SelectorExpression,
) : SelectorExpression()

class NotSelectorExpression(
    val expression: SelectorExpression,
) : SelectorExpression()
