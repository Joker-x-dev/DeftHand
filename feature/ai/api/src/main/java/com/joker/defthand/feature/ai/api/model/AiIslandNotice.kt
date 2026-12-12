package com.joker.defthand.feature.ai.api.model

import com.joker.defthand.core.foundation.scope.appScope
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 灵动岛通知语气。
 *
 * @author Joker.X
 */
enum class AiIslandNoticeTone {
    /** 普通通知（彩色）。 */
    NORMAL,

    /** 成功（绿色）。 */
    SUCCESS,

    /** 失败（红色）。 */
    FAILURE,
}

/**
 * 灵动岛通知。
 *
 * 应用的任意功能都可借用顶部灵动岛展示一条短通知：出现有展开动画、到时自动收起并播放收起动画。
 * 由于灵动岛由无障碍服务承载，不占用系统通知栏、不需要额外权限，比普通通知更美观统一。
 *
 * @param text 通知文案
 * @param tone 语气，决定文字与炫光配色
 * @param durationMillis 展示时长（毫秒），<= 0 表示不自动收起
 * @param showLogo 是否在左侧展示应用 Logo
 * @author Joker.X
 */
data class AiIslandNotice(
    val text: String,
    val tone: AiIslandNoticeTone = AiIslandNoticeTone.NORMAL,
    val durationMillis: Long = DEFAULT_DURATION_MS,
    val showLogo: Boolean = true,
) {
    companion object {
        /** 默认展示时长。 */
        const val DEFAULT_DURATION_MS = 2000L
    }
}

/**
 * 灵动岛通知中心。
 *
 * 进程级单例。任意功能 [post] 一条通知，灵动岛会以其通用胶囊展示并在到时后自动收起；
 * 也可用 [dismiss] 提前收起。展示期间再次 [post] 会替换当前通知并重新计时。
 *
 * 示例：
 * ```
 * AiIslandNoticeCenter.post(AiIslandNotice("已保存 3 条规则", AiIslandNoticeTone.SUCCESS))
 * ```
 *
 * @author Joker.X
 */
object AiIslandNoticeCenter {

    private val _current = MutableStateFlow<AiIslandNotice?>(null)

    /** 当前展示中的通知，无时为 null。 */
    val current: StateFlow<AiIslandNotice?> = _current.asStateFlow()

    private var dismissJob: Job? = null

    /**
     * 展示一条通知，到时自动收起。
     *
     * @param notice 通知
     * @author Joker.X
     */
    fun post(notice: AiIslandNotice) {
        dismissJob?.cancel()
        _current.value = notice
        if (notice.durationMillis > 0) {
            dismissJob = appScope.launch {
                delay(notice.durationMillis.milliseconds)
                _current.value = null
            }
        }
    }

    /**
     * 立即收起当前通知；无通知时忽略。
     *
     * @author Joker.X
     */
    fun dismiss() {
        dismissJob?.cancel()
        dismissJob = null
        _current.value = null
    }
}
