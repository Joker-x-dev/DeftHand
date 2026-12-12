package com.joker.defthand.feature.record.api.model

/**
 * 录制步骤的时长边界。
 *
 * 单次手势时长与步骤间隔都由内核事件时间戳换算而来，一旦时间轴异常就会写入超长数值，
 * 回放时会长时间阻塞在等待上；录制、回放与历史数据因此必须收敛到同一组上限。
 *
 * @author Joker.X
 */
object RecordStepBounds {

    /** 单次手势时长上限。 */
    const val MAX_GESTURE_DURATION_MILLIS = 10_000L

    /** 步骤间隔上限。 */
    const val MAX_STEP_DELAY_MILLIS = 10_000L

    /** 单次手势最短时长，避免下发 0 时长手势。 */
    const val MIN_GESTURE_DURATION_MILLIS = 40L

    /**
     * 收敛手势时长。
     *
     * @param millis 原始时长
     * @param minMillis 该手势类型的最短时长
     * @return 收敛到上下限之内的时长
     * @author Joker.X
     */
    fun gestureDuration(
        millis: Long,
        minMillis: Long = MIN_GESTURE_DURATION_MILLIS,
    ): Long = millis.coerceIn(minMillis, MAX_GESTURE_DURATION_MILLIS)

    /**
     * 收敛步骤间隔。
     *
     * @param millis 原始间隔
     * @return 收敛到 [0, MAX_STEP_DELAY_MILLIS] 的间隔
     * @author Joker.X
     */
    fun stepDelay(millis: Long): Long = millis.coerceIn(0L, MAX_STEP_DELAY_MILLIS)
}
