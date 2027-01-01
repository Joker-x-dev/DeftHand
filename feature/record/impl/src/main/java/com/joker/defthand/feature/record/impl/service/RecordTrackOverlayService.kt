package com.joker.defthand.feature.record.impl.service

import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.feature.record.api.R
import com.joker.defthand.core.service.usePresence
import com.joker.defthand.core.service.window.BaseOverlayService
import com.joker.defthand.core.service.window.windowAccent
import com.joker.defthand.core.designsystem.util.screen.ScreenMetrics
import com.joker.defthand.feature.record.api.model.RecordStep
import com.joker.defthand.core.service.window.feedback.ruleFeedbackPalette
import com.joker.defthand.core.service.window.feedback.ActionFeedbackMarkView
import com.joker.defthand.core.service.window.feedback.ActionFeedbackMark
import com.joker.defthand.core.service.window.feedback.ActionFeedbackKind
import com.joker.defthand.feature.record.api.model.RecordStepType
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import com.joker.defthand.feature.record.api.R as RecordRes
import com.joker.defthand.core.designsystem.theme.AppTextStyles

/** 轨迹标记停留时长，松手后很快消失。 */
private const val MARK_LINGER_MILLIS = 400L

/** 轨迹标记淡出时长。 */
private const val MARK_FADE_MILLIS = 200

/**
 * 操作轨迹标记。
 *
 * @param id 唯一标识
 * @param index 该操作的序号
 * @param points 轨迹点（屏幕坐标），单点表示点击或长按
 * @author Joker.X
 */
/** 单击判定阈值（dp）：手势位移小于该值视为单击。 */
private const val TAP_SLOP_DP = 16f

private data class TrackMark(
    val id: Long,
    val index: Int,
    val points: List<Offset>,
    val kind: ActionFeedbackKind,
    val durationMillis: Long,
)

/**
 * 录制操作轨迹悬浮层。
 *
 * 录制与回放时把每次操作以编号圆点与细线画在屏幕上层：点击与长按画编号圆点，
 * 滑动画出完整路径并在起点编号；标记在手指松开后短暂停留即淡出，不长期占用屏幕。
 *
 * 窗口不接收触摸，不影响录制与回放本身的操作。
 *
 * @author Joker.X
 */
class RecordTrackOverlayService : BaseOverlayService() {
    /**
     * 回收启动失败的服务并同步对应录制状态。
     * @param error 前台启动或挂载异常
     * @return 是否已处理异常
     */
    override fun onStartupFailure(error: RuntimeException): Boolean =
        handleRecordWindowFailure(RecordWindowFailure.TRACK, error)


    private val marks = mutableStateListOf<TrackMark>()

    private val autoId = java.util.concurrent.atomic.AtomicLong(0L)

    private val mainHandler = Handler(Looper.getMainLooper())

    /** 进行中手势的实时路径，手指抬起后转为短暂残留的标记。 */
    private var liveIndex by mutableStateOf(0)

    private var livePoints by mutableStateOf<List<Offset>>(emptyList())

    /**
     * 添加一个操作轨迹标记。
     *
     * @param index 操作序号
     * @param points 屏幕坐标下的轨迹点
     * @author Joker.X
     */
    fun addMark(
        index: Int,
        points: List<Offset>,
        kind: ActionFeedbackKind,
        durationMillis: Long = 0L,
    ) {
        if (points.isEmpty()) return
        marks.add(
            TrackMark(
                id = autoId.incrementAndGet(),
                index = index,
                points = points,
                kind = kind,
                durationMillis = durationMillis,
            ),
        )
    }

    /**
     * 移除已播放完成的标记。
     *
     * 标记的停留与淡出由统一的操作反馈组件安排，播放结束回调到这里移除。
     *
     * @param id 标记标识
     * @author Joker.X
     */
    private fun removeMark(id: Long) {
        marks.removeAll { it.id == id }
    }

    /**
     * 更新进行中手势的实时路径。
     *
     * @param index 操作序号
     * @param points 屏幕坐标下的实时路径点
     * @author Joker.X
     */
    fun setLivePath(index: Int, points: List<Offset>) {
        liveIndex = index
        livePoints = points
    }

    /**
     * 结束实时路径并转为短暂残留的标记。
     *
     * @param index 操作序号
     * @param points 屏幕坐标下的完整路径点
     * @author Joker.X
     */
    fun commitLivePath(index: Int, points: List<Offset>) {
        livePoints = emptyList()
        addMark(index = index, points = points, kind = points.toGestureKind())
    }

    /**
     * 按手势位移判定此次操作是单击还是滑动。
     *
     * 录制侧的手势统一采集为采样点，单击的采样点几乎重合、位移极小；
     * 若一律按滑动处理，单击会被画成「起点 + 终点」两个点并带上终点光晕，
     * 与回放时按步骤类型渲染的单击反馈不一致。
     *
     * @return 位移小于阈值时返回单击，否则返回滑动
     * @author Joker.X
     */
    private fun List<Offset>.toGestureKind(): ActionFeedbackKind {
        if (size < 2) return ActionFeedbackKind.CLICK
        val extentX = maxOf { it.x } - minOf { it.x }
        val extentY = maxOf { it.y } - minOf { it.y }
        val slopPx = TAP_SLOP_DP * resources.displayMetrics.density
        return if (maxOf(extentX, extentY) < slopPx) {
            ActionFeedbackKind.CLICK
        } else {
            ActionFeedbackKind.SWIPE
        }
    }

    /**
     * 清空全部轨迹标记与进行中的实时路径。
     *
     * @author Joker.X
     */
    fun clearMarks() {
        marks.clear()
        livePoints = emptyList()
    }

    /**
     * 全屏绘制层。
     *
     * 窗口铺满屏幕，内容按屏幕坐标绘制；窗口原点由基类测量后通过 [overlayOrigin] 发布。
     *
     * @author Joker.X
     */
    private inner class TrackLayer : OverlayLayer() {

        /** 绘制全部残留标记与进行中的实时路径。 */
        @Composable
        override fun ComposeContent() {
            // 窗口原点与屏幕原点的偏移，用于把屏幕坐标换算为窗口内坐标
            val origin = overlayOrigin.value
            Box(modifier = Modifier.fillMaxSize()) {
                marks.toList().forEach { mark ->
                    // 必须按标识建立稳定身份：标记淡出被移除后，其后的元素下标会整体左移，
                    // 若按位置复用槽位会把动画状态错配给另一个标记，表现为「动画重新播放」。
                    key(mark.id) {
                        TrackMarkView(mark = mark, origin = origin)
                    }
                }
                // 进行中的手势按实时路径绘制，跟手显示当前位置
                LiveTrackView(origin = origin)
            }
        }

        /**
         * 全屏铺满，不把窗口移动到请求位置。
         *
         * 全屏窗口无法再向上平移，移动会与实测原点重复补偿，导致绘制整体偏移。
         *
         * @return 始终为 false
         * @author Joker.X
         */
        override fun alignsWindowToRequest(): Boolean = false

        init {
            updateViewLayout(0, 0, WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        }
    }

    /**
     * 绘制单个轨迹标记。
     *
     * @param mark 轨迹标记
     * @author Joker.X
     */
    @Composable
    private fun TrackMarkView(mark: TrackMark, origin: Offset) {
        ActionFeedbackMarkView(
            mark = ActionFeedbackMark(
                kind = mark.kind,
                points = mark.points,
                // 录制显示步骤编号：对应原有的「编号圆点」
                label = mark.index.toString(),
                durationMillis = mark.durationMillis,
                // 录制时手势已经跟手完整画过一次，标记不再播放推进动画，避免重复播放
                animatePathReveal = false,
            ),
            palette = ruleFeedbackPalette(),
            origin = origin,
            onFinished = { removeMark(mark.id) },
            // 显式铺满：与原始实现一致，保证画布原点与屏幕原点对齐
            modifier = Modifier.fillMaxSize(),
        )
    }

    /**
     * 绘制进行中手势的实时轨迹。
     *
     * 起点画编号圆点，当前位置画跟随手指的圆点，中间用细线连接，实现跟手反馈。
     *
     * @author Joker.X
     */
    @Composable
    private fun LiveTrackView(origin: Offset) {
        val raw = livePoints
        if (raw.isEmpty()) return
        val accent = com.joker.defthand.core.service.window.windowAccent()
        val density = LocalDensity.current
        val dotSize = 18.dp
        val headSize = 22.dp
        val dotRadiusPx = with(density) { (dotSize / 2).toPx() }
        val headRadiusPx = with(density) { (headSize / 2).toPx() }
        val points = raw.map { it - origin }
        val start = points.first()
        val head = points.last()
        Box(modifier = Modifier.fillMaxSize()) {
            if (points.size > 1) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val path = Path().apply {
                        moveTo(points.first().x, points.first().y)
                        points.drop(1).forEach { lineTo(it.x, it.y) }
                    }
                    drawPath(
                        path = path,
                        color = accent.copy(alpha = 0.85f),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }
            // 起点编号圆点
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (start.x - dotRadiusPx).roundToInt(),
                            (start.y - dotRadiusPx).roundToInt(),
                        )
                    }
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center,
            ) {
                AppText(
                    text = liveIndex.toString(),
                    color = Color.White,
                    style = AppTextStyles.body1.copy(fontSize = 10.sp),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            // 跟随手指的当前位置圆点
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (head.x - headRadiusPx).roundToInt(),
                            (head.y - headRadiusPx).roundToInt(),
                        )
                    }
                    .size(headSize)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.55f)),
            )
        }
    }

    override fun notificationChannelId(): String = CHANNEL_ID

    override fun notificationId(): Int = NOTIFICATION_ID

    override fun notificationTitle(): String = getString(RecordRes.string.record_track_channel)

    override fun notificationText(): String? = getString(RecordRes.string.record_track_channel_desc)

    init {
        usePresence(isRunning)
        onCreated {
            instance = this
            TrackLayer()
        }
        onDestroyed {
            mainHandler.removeCallbacksAndMessages(null)
            marks.clear()
            if (instance === this) instance = null
        }
    }

    companion object {
        private const val CHANNEL_ID = "record_track_overlay"
        private const val NOTIFICATION_ID = 1023

        private val runningFlow = MutableStateFlow(false)

        /** 操作轨迹层是否正在运行。 */
        val isRunning: MutableStateFlow<Boolean>
            get() = runningFlow

        @Volatile
        private var instance: RecordTrackOverlayService? = null

        /**
         * 按真实采样路径展示一个操作轨迹。
         *
         * @param points 屏幕坐标下的完整路径点
         * @param index 操作序号
         * @author Joker.X
         */
        fun showPath(points: List<Offset>, index: Int) {
            instance?.addMark(index = index, points = points, kind = ActionFeedbackKind.SWIPE)
        }

        /**
         * 更新进行中手势的实时路径。
         *
         * @param points 屏幕坐标下的实时路径点
         * @param index 操作序号
         * @author Joker.X
         */
        fun showLivePath(points: List<Offset>, index: Int) {
            instance?.setLivePath(index = index, points = points)
        }

        /**
         * 结束实时路径并转为短暂残留的标记。
         *
         * @param points 屏幕坐标下的完整路径点
         * @param index 操作序号
         * @author Joker.X
         */
        fun commitLivePath(points: List<Offset>, index: Int) {
            instance?.commitLivePath(index = index, points = points)
        }

        /**
         * 清空全部轨迹标记与进行中的实时路径。
         *
         * @author Joker.X
         */
        fun clear() {
            instance?.clearMarks()
        }

        /**
         * 展示一个操作轨迹（回放时按起终点还原）。
         *
         * @param step 操作步骤
         * @param index 操作序号
         * @author Joker.X
         */
        fun show(step: RecordStep, index: Int) {
            val service = instance ?: return
            val size = ScreenMetrics.getScreenSize()
            if (size.width <= 0 || size.height <= 0) return
            val start = Offset(step.startX * size.width, step.startY * size.height)
            val end = Offset(step.endX * size.width, step.endY * size.height)
            val points = when {
                step.type == RecordStepType.SWIPE && step.path.size >= 4 -> {
                    // 按录制时的完整路径绘制
                    step.path.chunked(2).map { pair ->
                        Offset((pair.getOrNull(0) ?: 0f) * size.width, (pair.getOrNull(1) ?: 0f) * size.height)
                    }
                }

                step.type == RecordStepType.SWIPE && end != Offset.Zero -> listOf(start, end)
                else -> listOf(start)
            }
            service.addMark(
                index = index,
                points = points,
                kind = step.type.toFeedbackKind(),
                // 透传真实手势时长：滑动拖尾的推进速度需要与回放注入的手势一致
                durationMillis = step.durationMs,
            )
        }

    }
}

/**
 * 把录制步骤类型映射为统一的操作反馈类型。
 *
 * @return 操作反馈类型
 * @author Joker.X
 */
private fun RecordStepType.toFeedbackKind(): ActionFeedbackKind = when (this) {
    RecordStepType.CLICK -> ActionFeedbackKind.CLICK
    RecordStepType.LONG_PRESS -> ActionFeedbackKind.LONG_PRESS
    RecordStepType.SWIPE -> ActionFeedbackKind.SWIPE
    RecordStepType.INPUT -> ActionFeedbackKind.INPUT
    // 返回键在视觉上与单击一致
    RecordStepType.BACK -> ActionFeedbackKind.CLICK
}
