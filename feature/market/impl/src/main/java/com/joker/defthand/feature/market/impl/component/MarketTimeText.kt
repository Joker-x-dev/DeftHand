package com.joker.defthand.feature.market.impl.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.joker.defthand.feature.market.api.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import com.joker.defthand.feature.market.api.R as MarketRes

/**
 * 市场方案时间文案。
 *
 * 服务端以 `yyyy-MM-dd HH:mm:ss` 返回时间，列表展示相对时间、详情展示绝对日期，
 * 解析与展示分离，便于单独验证解析结果。
 *
 * @author Joker.X
 */
object MarketTimeText {

    /** 服务端时间格式。 */
    private const val SERVER_PATTERN = "yyyy-MM-dd HH:mm:ss"

    /** 一天对应的毫秒数。 */
    private const val DAY_MILLIS = 24 * 60 * 60 * 1000L

    /** 服务端时间使用的时区，冷却时间统一按服务端时区解析后再本地化展示。 */
    private val serverZone: TimeZone = TimeZone.getTimeZone("Asia/Shanghai")

    /**
     * 解析服务端时间文本。
     *
     * @param raw 服务端时间文本，如 `2026-10-22 15:01:52`
     * @return 对应的时间戳，格式不符时为空
     * @author Joker.X
     */
    fun parse(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val format = SimpleDateFormat(SERVER_PATTERN, Locale.ROOT).apply {
            timeZone = serverZone
            isLenient = false
        }
        return runCatching { format.parse(raw)?.time }.getOrNull()
    }

    /**
     * 把时间戳格式化为日期文本。
     *
     * @param millis 时间戳
     * @return `yyyy-MM-dd` 日期文本
     * @author Joker.X
     */
    fun formatDate(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(millis))

    /**
     * 计算相对时间展示文案。
     *
     * 一天以内用「刚刚 / N 分钟前 / N 小时前」，一周以内用「N 天前」，更早直接展示日期。
     *
     * @param raw 服务端时间文本
     * @param now 当前时间戳，便于测试注入
     * @return 展示文案，无法解析时为空
     * @author Joker.X
     */
    @Composable
    fun relative(raw: String?, now: Long = System.currentTimeMillis()): String? {
        val millis = parse(raw) ?: return null
        val diff = (now - millis).coerceAtLeast(0L)
        return when {
            diff < MINUTE_MILLIS -> stringResource(MarketRes.string.market_time_just_now)
            diff < HOUR_MILLIS -> stringResource(MarketRes.string.market_time_minutes, (diff / MINUTE_MILLIS).toInt())
            diff < DAY_MILLIS -> stringResource(MarketRes.string.market_time_hours, (diff / HOUR_MILLIS).toInt())
            diff < WEEK_MILLIS -> stringResource(MarketRes.string.market_time_days, (diff / DAY_MILLIS).toInt())
            else -> formatDate(millis)
        }
    }

    /** 一分钟对应的毫秒数。 */
    private const val MINUTE_MILLIS = 60 * 1000L

    /** 一小时对应的毫秒数。 */
    private const val HOUR_MILLIS = 60 * 60 * 1000L

    /** 一周对应的毫秒数。 */
    private const val WEEK_MILLIS = 7 * DAY_MILLIS
}
