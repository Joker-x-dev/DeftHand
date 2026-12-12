package com.joker.defthand.feature.rule.api.selector.property

import com.joker.defthand.feature.rule.api.selector.LogicalOperator
import com.joker.defthand.feature.rule.api.selector.MatchContext
import com.joker.defthand.feature.rule.api.selector.NodeAdapter

sealed class PropertyExpression

sealed class ComparisonExpression(
    val left: ValueExpression,
    val operator: CompareOperator,
    val right: ValueExpression,
) : PropertyExpression() {
    abstract fun <T : Any> match(
        context: MatchContext<T>,
        adapter: NodeAdapter<T>,
    ): Boolean

    class ValueComparison(
        left: ValueExpression,
        private val valueOperator: CompareOperator.ValueOperator,
        right: ValueExpression,
    ) : ComparisonExpression(left, valueOperator, right) {
        override fun <T : Any> match(
            context: MatchContext<T>,
            adapter: NodeAdapter<T>,
        ): Boolean = valueOperator.compareValue(
            left = left.evaluate(context, adapter),
            right = right.evaluate(context, adapter),
        )
    }

    class RegexComparison(
        left: ValueExpression,
        private val regexOperator: CompareOperator.RegexOperator,
        right: ValueExpression.StringLiteral,
        private val matches: (CharSequence) -> Boolean,
    ) : ComparisonExpression(
        left = left,
        operator = regexOperator,
        right = right,
    ) {
        override fun <T : Any> match(
            context: MatchContext<T>,
            adapter: NodeAdapter<T>,
        ): Boolean {
            val value = left.evaluate(context, adapter)
            return value is CharSequence && matches(value) == regexOperator.expectedMatch
        }
    }
}

class LogicalExpression(
    val left: PropertyExpression,
    val operator: LogicalOperator,
    val right: PropertyExpression,
) : PropertyExpression()

class NotExpression(
    val expression: PropertyExpression,
) : PropertyExpression()
