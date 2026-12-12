package com.joker.defthand.feature.ai.impl.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.joker.defthand.feature.ai.impl.model.AiThinkingEntry
import com.joker.defthand.feature.ai.impl.model.AiToolActivity
import com.joker.defthand.feature.ai.impl.model.AiToolState

/**
 * 过程时间线上的一步。
 *
 * 思考与工具活动共用同一个序列，按发生顺序混排展示。
 *
 * @author Joker.X
 */
internal sealed interface ChatTraceStep {

    /** 排序序号。 */
    val order: Int

    /**
     * 一次思考。
     *
     * @param entry 思考条目
     * @author Joker.X
     */
    data class Thinking(val entry: AiThinkingEntry) : ChatTraceStep {
        override val order: Int get() = entry.order
    }

    /**
     * 一次工具调用。
     *
     * @param activity 工具活动
     * @author Joker.X
     */
    data class Tool(val activity: AiToolActivity) : ChatTraceStep {
        override val order: Int get() = activity.order
    }
}

/**
 * 汇总头的统计数字。
 *
 * @param thoughts 思考次数
 * @param tools 工具调用数
 * @param failures 失败工具数
 * @param durationMs 本轮耗时，无可用数据时为 null
 * @author Joker.X
 */
internal data class TraceSummaryCounts(
    val thoughts: Int,
    val tools: Int,
    val failures: Int,
    val durationMs: Long?,
)

/**
 * 汇总头的分段类型。
 *
 * @author Joker.X
 */
internal enum class TraceSummarySegment {

    /** 思考次数。 */
    THOUGHTS,

    /** 工具调用数。 */
    TOOLS,

    /** 失败工具数。 */
    FAILURES,

    /** 本轮耗时。 */
    DURATION,
}

/**
 * 计算汇总头需要展示的分段：空分段一律省略。
 *
 * @param counts 汇总数字
 * @return 需要展示的分段
 * @author Joker.X
 */
internal fun traceSummarySegments(counts: TraceSummaryCounts): List<TraceSummarySegment> = buildList {
    if (counts.thoughts > 0) add(TraceSummarySegment.THOUGHTS)
    if (counts.tools > 0) add(TraceSummarySegment.TOOLS)
    if (counts.failures > 0) add(TraceSummarySegment.FAILURES)
    if (counts.durationMs != null) add(TraceSummarySegment.DURATION)
}

/**
 * 是否已经出现思考或工具内容。
 *
 * 没有内容时不展示展开箭头与详情入口，只保留一行状态文案。
 *
 * @param entries 思考条目
 * @param tools 工具活动
 * @return 是否有内容
 * @author Joker.X
 */
internal fun traceHasContent(entries: List<AiThinkingEntry>, tools: List<AiToolActivity>): Boolean =
    entries.isNotEmpty() || tools.isNotEmpty()

/**
 * 合并思考与工具为同一时间线。
 *
 * 按发生顺序稳定排序；序号相同时思考在前、工具在后，保证同一轮次的历史数据也有确定的展示顺序。
 *
 * @param entries 思考条目
 * @param tools 工具活动
 * @return 混排后的步骤列表
 * @author Joker.X
 */
internal fun mergeTraceSteps(
    entries: List<AiThinkingEntry>,
    tools: List<AiToolActivity>,
): List<ChatTraceStep> {
    val steps = buildList<Pair<ChatTraceStep, Int>> {
        entries.forEachIndexed { index, entry ->
            add(ChatTraceStep.Thinking(entry) to index)
        }
        tools.forEachIndexed { index, tool ->
            add(ChatTraceStep.Tool(tool) to entries.size + index)
        }
    }
    return steps.sortedWith(compareBy({ it.first.order }, { it.second })).map { it.first }
}

/**
 * 统计汇总头的数字。
 *
 * 耗时优先使用本轮统计，缺失时回落到思考与工具耗时之和。
 *
 * @param entries 思考条目
 * @param tools 工具活动
 * @param totalMs 本轮统计耗时
 * @return 汇总数字
 * @author Joker.X
 */
internal fun traceSummaryCounts(
    entries: List<AiThinkingEntry>,
    tools: List<AiToolActivity>,
    totalMs: Long?,
): TraceSummaryCounts {
    val fallback = entries.sumOf { entry -> entry.elapsedMs ?: 0L } +
        tools.sumOf { tool -> tool.elapsedMs }
    return TraceSummaryCounts(
        thoughts = entries.size,
        tools = tools.size,
        failures = tools.count { tool -> tool.state == AiToolState.FAILED },
        durationMs = totalMs?.takeIf { it > 0L } ?: fallback.takeIf { it > 0L },
    )
}

/**
 * 包名到应用名的解析。
 *
 * 解析失败或没有安装该应用时返回 null，界面回落到不含包名的通用文案。
 *
 * @return 解析器
 * @author Joker.X
 */
@Composable
internal fun rememberAppLabelResolver(): (String) -> String? {
    val context = LocalContext.current
    val resolver = remember(context) {
        val cache = HashMap<String, String?>()
        fun resolve(packageName: String): String? = cache.getOrPut(packageName) {
            runCatching {
                val info = context.packageManager.getApplicationInfo(packageName, 0)
                context.packageManager.getApplicationLabel(info).toString()
            }.getOrNull()
        }
        ::resolve
    }
    return resolver
}
