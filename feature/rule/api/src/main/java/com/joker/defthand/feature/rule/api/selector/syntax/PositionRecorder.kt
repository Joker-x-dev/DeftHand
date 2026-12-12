package com.joker.defthand.feature.rule.api.selector.syntax

import com.joker.defthand.feature.rule.api.selector.SelectorPosition
import com.joker.defthand.feature.rule.api.selector.SelectorPositionKind
import com.joker.defthand.feature.rule.api.selector.SelectorSourceMap
import com.joker.defthand.feature.rule.api.selector.SourceRange

class RecordedPositions(
    val positions: Array<out SelectorPosition>,
    val sourceMap: SelectorSourceMap,
)

class PositionRecorder {
    private val positions = mutableListOf<SelectorPosition>()
    private val ranges = mutableMapOf<Any, SourceRange>()

    fun recordPosition(
        kind: SelectorPositionKind,
        start: Int,
        end: Int,
    ) {
        positions.add(SelectorPosition(kind, start, end))
    }

    fun record(
        value: Any,
        kind: SelectorPositionKind,
        start: Int,
        end: Int,
    ) {
        recordPosition(kind, start, end)
        ranges[value] = SourceRange(start, end)
    }

    fun freeze(): RecordedPositions = RecordedPositions(
        positions = freezePositions(),
        sourceMap = SelectorSourceMap(ranges),
    )

    fun freezePositions(): Array<out SelectorPosition> = positions.toTypedArray()
}
