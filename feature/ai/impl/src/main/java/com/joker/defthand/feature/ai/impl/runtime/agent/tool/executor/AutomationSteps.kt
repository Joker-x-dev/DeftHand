package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.record.api.model.RecordStep
import com.joker.defthand.feature.record.api.model.RecordStepBounds
import com.joker.defthand.feature.record.api.model.RecordStepType
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.RawSubscription.RawAppRule

/** 对原生步骤进行不可变编辑，序号从一开始。 */
internal object AutomationSteps {
    /**
     * @param args 编辑参数
     * @return 时间字段是否处于播放器支持范围
     */
    fun validTiming(args: ManageAutomationArguments): Boolean =
        (args.delayMs == null || args.delayMs in 0..RecordStepBounds.MAX_STEP_DELAY_MILLIS) &&
            (args.durationMs == null || args.durationMs in 1..RecordStepBounds.MAX_GESTURE_DURATION_MILLIS)

    /**
     * @param items 原始步骤
     * @param order 全部步骤的新顺序
     * @return 不丢失、不重复的排列
     */
    private fun <T> reorder(items: List<T>, order: List<Int>): List<T>? {
        if (items.isEmpty() || order.sorted() != (1..items.size).toList()) return null
        return order.map { items[it - 1] }
    }

    /**
     * @param source 原始录制
     * @param args 编辑参数
     * @param point 快照定位后的步骤
     * @return 完整录制步骤
     */
    fun macro(source: List<RecordStep>, args: ManageAutomationArguments, point: RecordStep?): List<RecordStep>? {
        if (!validTiming(args)) return null
        if (args.op == "macro.reorder") return reorder(source, args.order)
        val index = if (args.op == "macro.create") 0 else args.step - 1
        val insert = args.op in setOf("macro.create", "macro.insert")
        if (index !in 0..source.size || (insert && point == null)) return null
        val step = point ?: source.getOrNull(index) ?: return null
        val duration = args.durationMs
        if (duration != null) {
            val minimum = when (step.type) {
                RecordStepType.BACK -> return null
                RecordStepType.LONG_PRESS -> 500L
                RecordStepType.SWIPE -> 200L
                else -> 1L
            }
            if (duration < minimum) return null
        }
        val updated = step.copy(delayMs = args.delayMs ?: step.delayMs, durationMs = duration ?: step.durationMs)
        return source.toMutableList().apply {
            if (insert) add(index, updated) else set(index, updated)
        }
    }

    /**
     * @param rule 原规则
     * @param args 执行前延迟与按压或滑动时长
     * @return 原生规则。单点按压使用无终点的 swipeArg。
     */
    fun timed(rule: RawAppRule, args: ManageAutomationArguments): RawAppRule? {
        if (!validTiming(args)) return null
        val delayed = rule.copy(actionDelay = args.delayMs ?: rule.actionDelay)
        val duration = args.durationMs ?: return delayed
        val gesture = when {
            rule.swipeArg != null && rule.action in listOf(null, "swipe") -> rule.swipeArg!!.copy(duration = duration)
            rule.action in listOf(null, "click", "longClick", "clickCenter", "longClickCenter") ->
                RawSubscription.SwipeArg(
                    start = rule.position ?: RawSubscription.Position(left = "width / 2", top = "height / 2"),
                    duration = duration,
                )
            else -> return null
        }
        return delayed.copy(action = "swipe", position = null, swipeArg = gesture)
    }

    /**
     * @param group 原规则组
     * @param args 操作范围
     * @param selector 插入时验证过的选择器
     * @return 保留原键值和作用域的步骤，拒绝自动改写分支依赖
     */
    fun rules(group: RawSubscription.RawAppGroup, args: ManageAutomationArguments, selector: String?): List<RawAppRule>? {
        val source = group.rules
        val index = args.step - 1
        if (args.op == "rule.timing") {
            val updated = timed(source.getOrNull(index) ?: return null, args) ?: return null
            return source.toMutableList().apply { set(index, updated) }
        }
        val independent = source.all { it.preKeys.isNullOrEmpty() }
        val linear = source.map { it.key }.distinct().size == source.size && source.withIndex().all { (i, rule) ->
            rule.key != null && rule.preKeys.orEmpty() == listOfNotNull(source.getOrNull(i - 1)?.key)
        }
        if (!independent && !linear) return null
        val result = when (args.op) {
            "rule.reorder" -> reorder(source, args.order) ?: return null
            "rule.insert" -> {
                if (index !in 0..source.size || selector == null) return null
                val key = (0..source.size).first { candidate -> source.none { it.key == candidate } }
                val step = RawAppRule(key = key, matches = listOf(selector), actionMaximum = 1, action = args.gesture)
                val inserted = timed(step, args) ?: return null
                source.toMutableList().apply { add(index, inserted) }
            }
            else -> return null
        }
        if (!linear) return result
        return result.mapIndexed { i, step -> step.copy(preKeys = result.getOrNull(i - 1)?.key?.let { listOf(it) }) }
    }
}
