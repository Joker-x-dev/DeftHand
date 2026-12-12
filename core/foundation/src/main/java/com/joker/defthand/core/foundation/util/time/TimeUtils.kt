package com.joker.defthand.core.foundation.util.time

/**
 * 时间工具类
 *
 * @author Joker.X
 */
object TimeUtils {

    /** 日期时间格式。 */
    private val dateTimeFormatter =
        java.time.format.DateTimeFormatter.ofPattern("MM-dd HH:mm:ss")

    /** 时间格式。 */
    private val timeFormatter = java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")

    /**
     * 格式化时间戳为「月-日 时:分:秒」
     *
     * @param millis 时间戳（毫秒）
     * @return 格式化文本
     * @author Joker.X
     */
    fun formatDateTime(millis: Long): String =
        java.time.Instant.ofEpochMilli(millis)
            .atZone(java.time.ZoneId.systemDefault())
            .format(dateTimeFormatter)

    /**
     * 格式化时间戳为「时:分:秒」
     *
     * @param millis 时间戳（毫秒）
     * @return 格式化文本
     * @author Joker.X
     */
    fun formatTime(millis: Long): String =
        java.time.Instant.ofEpochMilli(millis)
            .atZone(java.time.ZoneId.systemDefault())
            .format(timeFormatter)
    /**
     * 计算距离最短展示时长还需等待的毫秒数
     *
     * @param startTime 开始时间戳
     * @param minDurationMillis 最短展示时长
     * @param currentTime 当前时间戳，默认使用系统时间
     * @return 剩余等待时长；若已达到最短展示时长则返回 0
     * @author Joker.X
     */
    fun calculateRemainingDuration(
        startTime: Long,
        minDurationMillis: Long,
        currentTime: Long = System.currentTimeMillis()
    ): Long {
        val elapsedTime = currentTime - startTime
        return (minDurationMillis - elapsedTime).coerceAtLeast(0L)
    }
}
