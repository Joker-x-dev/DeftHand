package com.joker.defthand.feature.ai.impl.runtime.convert

import com.joker.defthand.feature.ai.impl.runtime.action.AiAction
import com.joker.defthand.feature.ai.impl.runtime.action.ActionParser
import com.joker.defthand.feature.ai.api.model.AiStepEvent
import com.joker.defthand.feature.record.api.model.RecordAppearance
import com.joker.defthand.feature.record.api.model.RecordMacro
import com.joker.defthand.feature.record.api.model.RecordPlayback
import com.joker.defthand.feature.record.api.model.RecordStep
import com.joker.defthand.feature.record.api.model.RecordStepType
import java.util.UUID
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * AI 操作序列转录制宏（机械转换，不依赖大模型）。
 *
 * 逐条把 AI 步骤映射为 [RecordStep]：
 * - `tap_element` / `tap_point` → `CLICK`
 * - `input_text` → `INPUT`
 * - `swipe` → `SWIPE`
 * - `back` → `BACK`
 * - `launch_app` 及其他非界面动作 → **跳过**（宏从第一个真实操作开始，使用前用户自行打开目标应用）
 *
 * `delayMs` 一律**重算**（用步骤的界面稳定时间），**不照搬 AI 时间轴**（避免继承推理等待）。
 *
 * @author Joker.X
 */
object AiStepToMacroConverter {

    /** 单击/输入的基础手势时长。 */
    private const val CLICK_DURATION_MILLIS = 100L

    /** 每步等待时长的下限与上限（毫秒）。 */
    private const val MIN_DELAY_MILLIS = 150L
    private const val MAX_DELAY_MILLIS = 3000L

    /** 滑动时长下限。 */
    private const val MIN_SWIPE_MILLIS = 200L

    /**
     * 转换结果。
     *
     * @param macro 生成的宏，无可转换步骤时为 null
     * @param hasNonNodeStep 是否含非节点来源（OCR/坐标）步骤；为 true 时不能转规则
     * @author Joker.X
     */
    data class Result(val macro: RecordMacro?, val hasNonNodeStep: Boolean)

    /**
     * 把一次 AI 运行的步骤转换为录制宏。
     *
     * `drop`/`delays` 的序号均**以 AI 步骤为基准（1 起）**，在转换过程中直接应用，
     * 避免转换器跳过的步骤（launch_app/ask_explorer 等）导致序号错位。
     *
     * @param task 任务描述（用于默认命名）
     * @param steps 该次运行的步骤记录（按顺序）
     * @param delays 步骤序号 → 覆盖等待时长（毫秒）
     * @param drop 需删除的步骤序号
     * @return 转换结果
     * @author Joker.X
     */
    fun convert(
        task: String,
        steps: List<AiStepEvent>,
        delays: Map<Int, Long> = emptyMap(),
        drop: Set<Int> = emptySet(),
    ): Result {
        val recordSteps = ArrayList<RecordStep>(steps.size)
        var hasNonNode = false
        var first = true
        steps.forEachIndexed { index, step ->
            // 按 AI 步骤序号剔除被删除的步骤。
            if (index + 1 in drop) return@forEachIndexed
            val action = ActionParser.parse(step.modelOutput)
            val mapped = toRecordStep(action, step, first, delays[index + 1]) ?: return@forEachIndexed
            if (action !is AiAction.Back && step.source != "NODE") hasNonNode = true
            recordSteps.add(mapped)
            first = false
        }
        if (recordSteps.isEmpty()) return Result(null, hasNonNode)
        val macro = RecordMacro(
            id = UUID.randomUUID().toString(),
            name = task.take(20).ifBlank { "AI 录制" },
            categoryId = "all",
            enabled = false,
            steps = recordSteps,
            playback = RecordPlayback(),
            appearance = RecordAppearance(),
        )
        return Result(macro, hasNonNode)
    }

    /**
     * 单步转换。
     *
     * @param action 解析出的动作
     * @param step 步骤记录
     * @param first 是否为首步（首步无等待）
     * @param overrideDelay 覆盖等待时长（毫秒），为空时用步骤的界面稳定时间
     * @return 录制步骤，无需转换或坐标非法时为 null
     * @author Joker.X
     */
    private fun toRecordStep(
        action: AiAction,
        step: AiStepEvent,
        first: Boolean,
        overrideDelay: Long?,
    ): RecordStep? {
        val delay = if (first) {
            0L
        } else {
            (overrideDelay ?: step.settleMs).coerceIn(MIN_DELAY_MILLIS, MAX_DELAY_MILLIS)
        }
        return when (action) {
            is AiAction.TapElement, is AiAction.TapPoint -> {
                if (!validPoint(step.startX, step.startY)) return null
                RecordStep(
                    type = RecordStepType.CLICK,
                    startX = step.startX,
                    startY = step.startY,
                    durationMs = CLICK_DURATION_MILLIS,
                    delayMs = delay,
                )
            }

            is AiAction.InputText -> {
                if (!validPoint(step.startX, step.startY)) return null
                RecordStep(
                    type = RecordStepType.INPUT,
                    startX = step.startX,
                    startY = step.startY,
                    durationMs = CLICK_DURATION_MILLIS,
                    delayMs = delay,
                    text = step.inputText,
                )
            }

            is AiAction.Swipe -> {
                if (!validPoint(step.startX, step.startY) || !validPoint(step.endX, step.endY)) return null
                RecordStep(
                    type = RecordStepType.SWIPE,
                    startX = step.startX,
                    startY = step.startY,
                    endX = step.endX,
                    endY = step.endY,
                    durationMs = action.durationMs.coerceIn(MIN_SWIPE_MILLIS, MAX_DELAY_MILLIS),
                    delayMs = delay,
                )
            }

            AiAction.Back -> RecordStep(
                type = RecordStepType.BACK,
                startX = 0f,
                startY = 0f,
                delayMs = delay,
            )

            // launch_app / home / click_sequence / ask_explorer / wait / done / failed / invalid 均跳过。
            else -> null
        }
    }

    /**
     * 校验归一化坐标是否合法（在 [0,1] 内且非退化到原点）。
     *
     * @param x 横坐标
     * @param y 纵坐标
     * @return 合法时为 true
     * @author Joker.X
     */
    private fun validPoint(x: Float, y: Float): Boolean =
        x in 0f..1f && y in 0f..1f && !(x == 0f && y == 0f)
}
