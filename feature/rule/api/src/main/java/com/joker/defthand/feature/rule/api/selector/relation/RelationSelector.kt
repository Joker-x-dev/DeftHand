package com.joker.defthand.feature.rule.api.selector.relation

import com.joker.defthand.feature.rule.api.selector.MatchContext
import com.joker.defthand.feature.rule.api.selector.NodeAdapter
import com.joker.defthand.feature.rule.api.selector.TraversalCandidate
class RelationSelector(
    val operator: RelationOperator = RelationOperator.Ancestor,
    val relationExpression: RelationExpression = PolynomialExpression(),
) {
    fun <T : Any> traversal(
        context: MatchContext<T>,
        adapter: NodeAdapter<T>,
    ): Sequence<TraversalCandidate<T>> {
        return operator.traversal(context, adapter, relationExpression)
    }

    val isMatchAnyAncestor =
        operator == RelationOperator.Ancestor && relationExpression.matchesAllOffsets

    val isMatchAnyDescendant =
        operator == RelationOperator.Descendant && relationExpression.matchesAllOffsets
}
