package com.joker.defthand.feature.ai.impl.component

import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.theme.SizeIconAction
import com.joker.defthand.feature.ai.impl.model.AiThinkingEntry
import com.joker.defthand.feature.ai.impl.model.AiToolActivity
import com.joker.defthand.feature.ai.impl.model.AiToolState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 时间线绘制参数测试。
 *
 * 覆盖节点上下线段、节点三态几何与配色、失败行文本配色、汇总数字与耗时回落。
 *
 * @author Joker.X
 */
class ChatTraceTimelineTest {

    @Test
    fun onlyLastNodeSkipsBottomLine() {
        val first = traceLineFlags(index = 0, count = 3)
        val middle = traceLineFlags(index = 1, count = 3)
        val last = traceLineFlags(index = 2, count = 3)

        assertTrue(first.hasTop)
        assertTrue(first.hasBottom)
        assertTrue(middle.hasTop)
        assertTrue(middle.hasBottom)
        assertTrue(last.hasTop)
        assertFalse(last.hasBottom)
    }

    @Test
    fun nodeStateFollowsRunningAndFailure() {
        assertEquals(TraceNodeState.RUNNING, traceNodeState(running = true, failed = false))
        assertEquals(TraceNodeState.FAILED, traceNodeState(running = true, failed = true))
        assertEquals(TraceNodeState.DONE, traceNodeState(running = false, failed = false))
    }

    @Test
    fun nodeMetricsMatchEtaGeometry() {
        assertEquals(TraceNodeGlowSize, traceNodeMetrics(TraceNodeState.RUNNING).size)
        assertEquals(2.5.dp, traceNodeMetrics(TraceNodeState.RUNNING).lineGap)
        assertEquals(TraceNodeIconSize, traceNodeMetrics(TraceNodeState.DONE).size)
        assertEquals(3.5.dp, traceNodeMetrics(TraceNodeState.DONE).lineGap)
        assertEquals(TraceNodeIconSize, traceNodeMetrics(TraceNodeState.FAILED).size)
        assertEquals(3.5.dp, traceNodeMetrics(TraceNodeState.FAILED).lineGap)
    }

    @Test
    fun nodeToneMatchesState() {
        assertEquals(TraceNodeTone.PRIMARY, traceNodeTone(TraceNodeState.RUNNING))
        assertEquals(TraceNodeTone.MUTED, traceNodeTone(TraceNodeState.DONE))
        assertEquals(TraceNodeTone.ERROR, traceNodeTone(TraceNodeState.FAILED))
    }

    @Test
    fun failureRowUsesErrorTextTone() {
        assertEquals(TraceTextTone.ERROR, traceTextTone(TraceNodeState.FAILED))
        assertEquals(TraceTextTone.NORMAL, traceTextTone(TraceNodeState.DONE))
        assertEquals(TraceTextTone.NORMAL, traceTextTone(TraceNodeState.RUNNING))
    }

    @Test
    fun headerMatchesMessageActionIconSize() {
        // 消息操作行 ChatMessageActions 使用 SizeIconAction，汇总头与其同档。
        assertEquals(SizeIconAction, TraceHeaderIconSize)
        assertEquals(18.dp, TraceHeaderIconSize)
    }

    @Test
    fun nodeIconIsOneStepSmallerThanHeader() {
        assertEquals(TraceHeaderIconSize - 2.dp, TraceNodeIconSize)
        assertEquals(16.dp, TraceNodeIconSize)
    }

    @Test
    fun glowIsOneStepLargerThanNode() {
        assertEquals(TraceNodeIconSize + 2.dp, TraceNodeGlowSize)
        assertEquals(18.dp, TraceNodeGlowSize)
    }

    @Test
    fun contentIndentDerivesFromGutterGeometry() {
        assertEquals(18.dp, TraceGutterWidth)
        assertEquals(8.dp, TraceGutterGap)
        // 正文缩进与标题起点同基准：图标列宽 + 列间距。
        assertEquals(TraceGutterWidth + TraceGutterGap, TraceContentIndent)
        assertEquals(26.dp, TraceContentIndent)
    }

    @Test
    fun summaryOmitsEmptyParagraphs() {
        val withoutTools = TraceSummaryCounts(
            thoughts = 2,
            tools = 0,
            failures = 0,
            durationMs = null,
        )
        assertEquals(
            listOf(TraceSummarySegment.THOUGHTS),
            traceSummarySegments(withoutTools),
        )

        val full = TraceSummaryCounts(thoughts = 3, tools = 2, failures = 1, durationMs = 174_000L)
        assertEquals(
            listOf(
                TraceSummarySegment.THOUGHTS,
                TraceSummarySegment.TOOLS,
                TraceSummarySegment.FAILURES,
                TraceSummarySegment.DURATION,
            ),
            traceSummarySegments(full),
        )

        val toolsOnly = TraceSummaryCounts(thoughts = 0, tools = 4, failures = 0, durationMs = 5_000L)
        assertEquals(
            listOf(TraceSummarySegment.TOOLS, TraceSummarySegment.DURATION),
            traceSummarySegments(toolsOnly),
        )
    }

    @Test
    fun emptyStateHasNoExpandContent() {
        assertFalse(traceHasContent(entries = emptyList(), tools = emptyList()))
        assertTrue(traceHasContent(entries = listOf(thinking(1_000L)), tools = emptyList()))
        assertTrue(traceHasContent(entries = emptyList(), tools = listOf(tool(AiToolState.SUCCEEDED, 10L))))
    }

    @Test
    fun summaryCountsIncludeFailuresAndDuration() {
        val counts = traceSummaryCounts(
            entries = listOf(thinking(1_200L), thinking(800L), thinking(null)),
            tools = listOf(tool(AiToolState.SUCCEEDED, 500L), tool(AiToolState.FAILED, 300L)),
            totalMs = 174_000L,
        )

        assertEquals(3, counts.thoughts)
        assertEquals(2, counts.tools)
        assertEquals(1, counts.failures)
        assertEquals(174_000L, counts.durationMs)
    }

    @Test
    fun summaryDurationFallsBackToSteps() {
        val counts = traceSummaryCounts(
            entries = listOf(thinking(1_200L)),
            tools = listOf(tool(AiToolState.SUCCEEDED, 500L)),
            totalMs = null,
        )
        assertEquals(1_700L, counts.durationMs)

        val empty = traceSummaryCounts(entries = emptyList(), tools = emptyList(), totalMs = null)
        assertNull(empty.durationMs)
    }

    /**
     * 构造思考条目。
     *
     * @param elapsedMs 耗时
     * @return 思考条目
     * @author Joker.X
     */
    private fun thinking(elapsedMs: Long?): AiThinkingEntry = AiThinkingEntry(
        key = "thinking:" + elapsedMs,
        index = 0,
        text = "思考",
        streaming = false,
        elapsedMs = elapsedMs,
    )

    /**
     * 构造工具活动。
     *
     * @param state 工具状态
     * @param elapsedMs 耗时
     * @return 工具活动
     * @author Joker.X
     */
    private fun tool(state: AiToolState, elapsedMs: Long): AiToolActivity = AiToolActivity(
        key = "tool:" + state + ":" + elapsedMs,
        toolName = "tap",
        summary = "",
        state = state,
        elapsedMs = elapsedMs,
    )
}
