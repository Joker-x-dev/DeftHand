package com.joker.defthand.core.service.window.feedback

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

/**
 * 操作反馈的动作类型。
 *
 * 与录制步骤类型一一对应，
 * 并额外覆盖 AI 的连点与后续可能出现的连点器模式。
 *
 * @author Joker.X
 */
enum class ActionFeedbackKind {

    /** 单击。 */
    CLICK,

    /** 长按。 */
    LONG_PRESS,

    /** 滑动。 */
    SWIPE,

    /** 文字输入。 */
    INPUT,

    /** 连点：同一落点上连续多次点击。 */
    BURST,
}

/**
 * 一次操作反馈的几何与语义。
 *
 * 坐标必须是**绘制层局部坐标**：铺满屏幕的浮层需要先把屏幕坐标减去窗口原点，
 * 逐点独立成窗的浮层直接传窗口内坐标。
 *
 * @param kind 动作类型
 * @param points 绘制点；单点表示点击类动作，多点表示滑动路径
 * @param label 编号徽标文本，为 null 时不绘制徽标（规则与 AI 不显示步数，仅录制显示）
 * @param durationMillis 动作实际时长，用于长按充能弧与滑动推进；非正数时使用默认节奏
 * @param animatePathReveal 滑动是否播放「从起点推进到终点」的动画。录制侧手势结束即已完整
 * 呈现过路径，再次推进会被误读为重复播放，因此录制传 false 让路径一次性出现
 * @author Joker.X
 */
data class ActionFeedbackMark(
    val kind: ActionFeedbackKind,
    val points: List<Offset>,
    val label: String? = null,
    val durationMillis: Long = 0L,
    val animatePathReveal: Boolean = true,
) {
    init {
        require(points.isNotEmpty()) { "操作反馈至少需要一个绘制点" }
    }

    /**
     * 实际用于绘制的动作类型。
     *
     * 滑动路径少于两个端点时按单击呈现：否则路径判定无效会导致整条反馈完全不绘制。
     *
     * @return 有效动作类型
     * @author Joker.X
     */
    val effectiveKind: ActionFeedbackKind
        get() = if (kind == ActionFeedbackKind.SWIPE && points.size < 2) {
            ActionFeedbackKind.CLICK
        } else {
            kind
        }
}

/**
 * 操作反馈的时间与几何常量。
 *
 * 绘制层与逐点独立成窗的浮层共用同一份数值：绘制层据此安排动画节奏，
 * 逐点浮层据 [MAX_RADIUS_DP] 反推窗口边长，避免动画超出窗口被裁切。
 *
 * @author Joker.X
 */
object ActionFeedbackMetrics {

    /** 点击类动作的入场时长。 */
    const val APPEAR_MS = 260L

    /** 点击类动作中心点的停留时长。 */
    const val LINGER_MS = 640L

    /** 点击类动作的淡出时长。 */
    const val FADE_MS = 300L

    /** 长按充能弧走完一圈的时长。 */
    const val LONG_PRESS_CHARGE_MS = 760L

    /** 滑动路径推进到终点的默认时长，调用方未提供真实时长时使用。 */
    const val SWIPE_HEAD_MS = 420L

    /**
     * 滑动路径推进的最小时长。
     *
     * 取值与录制回放注入手势时的下限保持一致：反馈拖尾的推进速度必须贴合真实手势，
     * 否则用户会看到「轨迹已经走完、手指还在滑」或反之。
     */
    const val SWIPE_MIN_REVEAL_MS = 200L

    /** 滑动路径抵达终点后的停留时长。 */
    const val SWIPE_LINGER_MS = 520L

    /** 滑动的淡出时长。 */
    const val SWIPE_FADE_MS = 320L

    /** 输入反馈的开始输入到结束输入的时长。 */
    const val INPUT_MS = 1400L

    /** 输入反馈输入完成后点击点的停留时长。 */
    const val INPUT_LINGER_MS = 420L

    /** 输入反馈的淡出时长。 */
    const val INPUT_FADE_MS = 320L

    /** 连点相邻两次点击的错峰间隔。 */
    const val BURST_STEP_MS = 170L

    /** 连点的点击次数。 */
    const val BURST_COUNT = 3

    /** 光晕基准半径（dp）。 */
    const val GLOW_RADIUS_DP = 26f

    /**
     * 绘制可能触及的最大半径（dp）。
     *
     * 取光晕外扩峰值与扩散环峰值二者的较大值，并留出余量；
     * 逐点独立成窗的浮层以 `2 × 本值` 作为窗口边长即可容纳全部动画。
     */
    const val MAX_RADIUS_DP = 42f

    /**
     * 反馈动画的总时长。
     *
     * @param kind 动作类型
     * @return 总时长（毫秒）
     * @author Joker.X
     */
    fun totalMillis(kind: ActionFeedbackKind): Long = when (kind) {
        ActionFeedbackKind.CLICK -> APPEAR_MS + LINGER_MS + FADE_MS
        ActionFeedbackKind.LONG_PRESS ->
            LONG_PRESS_CHARGE_MS + LINGER_MS + FADE_MS
        ActionFeedbackKind.SWIPE -> SWIPE_HEAD_MS + SWIPE_LINGER_MS + SWIPE_FADE_MS
        ActionFeedbackKind.INPUT -> INPUT_MS + INPUT_LINGER_MS + INPUT_FADE_MS
        ActionFeedbackKind.BURST ->
            BURST_STEP_MS * (BURST_COUNT - 1) + APPEAR_MS + LINGER_MS + FADE_MS
    }

    /**
     * 反馈绘制所需的窗口边长（像素）。
     *
     * 逐点独立成窗的浮层调用本方法设置窗口尺寸，保证扩散环与光晕不被窗口边界裁切。
     *
     * @param density 当前屏幕密度
     * @return 窗口边长（像素）
     * @author Joker.X
     */
    fun requiredWindowSizePx(density: Density): Int =
        with(density) { (MAX_RADIUS_DP * 2f).dp.roundToPx() }

    /**
     * 反馈绘制点相对窗口中心的定位偏移（像素）。
     *
     * 逐点浮层把窗口左上角放在「目标点 - 本偏移」处，绘制点即落在窗口内 [center] 位置。
     *
     * @param density 当前屏幕密度
     * @return 目标点距窗口左上角的偏移（像素）
     * @author Joker.X
     */
    fun windowOffsetPx(density: Density): Float =
        with(density) { MAX_RADIUS_DP.dp.toPx() }
}
