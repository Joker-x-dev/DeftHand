package com.joker.defthand.feature.rule.impl.service

import android.animation.ValueAnimator
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.designsystem.annotation.ComponentPreview
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.service.usePresence
import com.joker.defthand.core.service.window.BaseOverlayService
import com.joker.defthand.core.designsystem.util.screen.ScreenMetrics
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min
import kotlin.math.roundToInt
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.service.window.windowAccent
import com.joker.defthand.core.service.window.feedback.ruleFeedbackPalette
import com.joker.defthand.core.service.window.feedback.ActionFeedbackMetrics
import com.joker.defthand.core.service.window.feedback.ActionFeedbackMarkView
import com.joker.defthand.core.service.window.feedback.ActionFeedbackMark
import com.joker.defthand.core.service.window.feedback.ActionFeedbackKind
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import com.joker.defthand.feature.rule.api.R as RuleRes

/** 轨迹点位自增标识。 */
private val trackAutoId = AtomicLong(0L)

/**
 * 悬浮窗追踪服务。
 *
 * 在规则执行点击、长按与滑动时，把命中位置以描点与轨迹的形式绘制在屏幕上层，
 * 用于确认规则实际操作的位置是否符合预期；点位在短暂停留后自动消失。
 *
 * 绘制窗口不接收触摸，逐点独立成窗并随屏幕旋转重新换算坐标。
 *
 * @author Joker.X
 */
class TrackOverlayService : BaseOverlayService() {
    /**
     * 处理当前窗口启动失败。
     * @param error 前台启动或挂载异常
     * @return 是否已处理异常并停止服务
     */
    override fun onStartupFailure(error: RuntimeException): Boolean =
        RuleOverlayController.onWindowFailure(RuleWindow.TRACK, error)


    private val strokeWidth = 2f

    private val pointSize = ScreenMetrics.getScreenSize().let { min(it.width, it.height) } * 0.1f

    private val pointRadius = pointSize / 2

    /**
     * 点击反馈窗口边长（像素）。
     *
     * 必须容纳光晕与扩散环，否则动画会被窗口边界裁切；不能沿用原标记的 [pointSize]。
     */
    private val feedbackWindowSize: Int by lazy {
        (ActionFeedbackMetrics.MAX_RADIUS_DP * 2f * resources.displayMetrics.density).roundToInt()
    }

    /** 点击反馈窗口半径（像素），用于把窗口以目标点为中心定位。 */
    private val feedbackHalf: Float get() = feedbackWindowSize / 2f

    /**
     * 点位绘制层。
     *
     * @param point 追踪点
     * @author Joker.X
     */
    private inner class PointFloatLayer(private val point: TrackPoint) : OverlayLayer() {

        /** 绘制单次点击反馈。 */
        @Composable
        override fun ComposeContent() {
            ActionFeedbackMarkView(
                mark = ActionFeedbackMark(
                    kind = ActionFeedbackKind.CLICK,
                    // 图层局部坐标：窗口以目标点为中心，绘制点即窗口中心
                    points = listOf(Offset(feedbackHalf, feedbackHalf)),
                ),
                palette = ruleFeedbackPalette(),
                modifier = Modifier.fillMaxSize(),
            )
        }

        /**
         * 按当前屏幕坐标重新定位追踪点。
         *
         * @author Joker.X
         */
        override fun onScreenChanged() {
            val center = point.curCenter()
            updateViewLayout(center.x - feedbackHalf, center.y - feedbackHalf)
        }

        init {
            updateViewLayout(
                point.x - feedbackHalf,
                point.y - feedbackHalf,
                feedbackWindowSize,
                feedbackWindowSize,
            )
        }
    }

    /**
     * 滑动轨迹绘制层。
     *
     * @param swipePoint 滑动追踪点
     * @author Joker.X
     */
    private inner class SwipePointFloatLayer(private val swipePoint: SwipeTrackPoint) : OverlayLayer() {

        /** 绘制滑动轨迹与两端标记。 */
        @Composable
        override fun ComposeContent() {
            // 与点位图层共用主题强调色，不再使用固定标记配色。
            // 取色必须在 Canvas 之外：windowAccent() 是 @Composable，DrawScope 内不可调用。
            val accent = windowAccent()
            Canvas(modifier = Modifier.fillMaxSize()) {
                val startCenter = swipePoint.start.curCenter()
            val endCenter = swipePoint.end.curCenter()
            val start = Offset(
                if (startCenter.x <= endCenter.x) pointRadius else size.width - pointRadius,
                if (startCenter.y <= endCenter.y) pointRadius else size.height - pointRadius,
            )
            val end = Offset(
                if (startCenter.x <= endCenter.x) size.width - pointRadius else pointRadius,
                if (startCenter.y <= endCenter.y) size.height - pointRadius else pointRadius,
            )
            drawTrackMarker(start, pointRadius, strokeWidth, accent)
            drawTrackMarker(end, pointRadius, strokeWidth, accent)
            drawLine(color = accent, start = start, end = end, strokeWidth = strokeWidth)
        }

        }

        /**
         * 屏幕变化后按当前动画进度重新定位轨迹窗口。
         *
         * @author Joker.X
         */
        override fun onScreenChanged() = updateByProgress()

        /** 图层移除时停止动画，避免动画回调继续持有已移除的图层。 */
        override fun onRemoved() {
            animator.cancel()
        }

        private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = swipePoint.duration
            addUpdateListener { updateByProgress() }
        }

        /**
         * 按动画进度更新轨迹窗口范围。
         *
         * @author Joker.X
         */
        private fun updateByProgress() {
            if (removed) {
                animator.cancel()
                return
            }
            val fraction = (animator.animatedValue as? Float) ?: 0f
            val startCenter = swipePoint.start.curCenter()
            val endCenter = swipePoint.end.curCenter()
            val current = Offset(
                startCenter.x + (endCenter.x - startCenter.x) * fraction,
                startCenter.y + (endCenter.y - startCenter.y) * fraction,
            )
            val minX = minOf(startCenter.x, current.x)
            val minY = minOf(startCenter.y, current.y)
            updateViewLayout(
                minX - pointRadius,
                minY - pointRadius,
                maxOf(startCenter.x, current.x) - minX + pointSize,
                maxOf(startCenter.y, current.y) - minY + pointSize,
            )
        }

        init {
            val startCenter = swipePoint.start.curCenter()
            updateViewLayout(startCenter.x - pointRadius, startCenter.y - pointRadius, pointSize, pointSize)
            animator.start()
        }
    }

    private val layerMap = hashMapOf<Long, OverlayLayer>()

    private val tapDelay = 100L

    private val missDelay = 7500L

    /**
     * 添加一个点位图层并安排在超时后移除。
     *
     * @param point 追踪点
     * @author Joker.X
     */
    private fun addPoint(point: TrackPoint) {
        serviceScope.launch {
            delay(tapDelay)
            if (point.id !in layerMap) {
                layerMap[point.id] = PointFloatLayer(point)
            }
        }
        serviceScope.launch {
            delay(missDelay)
            layerMap.remove(point.id)?.removeView()
        }
    }

    /**
     * 添加一个滑动轨迹图层并安排在超时后移除。
     *
     * @param swipePoint 滑动追踪点
     * @author Joker.X
     */
    private fun addSwipePoint(swipePoint: SwipeTrackPoint) {
        serviceScope.launch {
            delay(tapDelay)
            if (swipePoint.id !in layerMap) {
                layerMap[swipePoint.id] = SwipePointFloatLayer(swipePoint)
            }
        }
        serviceScope.launch {
            delay(missDelay + swipePoint.duration)
            layerMap.remove(swipePoint.id)?.removeView()
        }
    }

    override fun notificationChannelId(): String = CHANNEL_ID

    override fun notificationId(): Int = NOTIFICATION_ID

    override fun notificationTitle(): String = getString(RuleRes.string.rule_track_overlay_channel)

    override fun notificationText(): String? = getString(RuleRes.string.rule_track_overlay_channel_desc)

    init {
        usePresence(isRunning)
        onCreated {
            instance = this
        }
        onDestroyed {
            // 图层是挂到 WindowManager 上的 View，销毁时必须逐个移除，只清空引用会泄漏窗口。
            layerMap.values.forEach { layer ->
                runCatching { layer.removeView() }
            }
            layerMap.clear()
            // 静态引用必须在销毁时断开，否则已销毁的服务实例无法被回收。
            if (instance === this) instance = null
        }
    }

    companion object {
        private const val CHANNEL_ID = "rule_track_overlay"
        private const val NOTIFICATION_ID = 1013

        private val runningFlow = MutableStateFlow(false)

        /** 悬浮窗追踪是否正在运行。 */
        val isRunning: MutableStateFlow<Boolean>
            get() = runningFlow

        @Volatile
        private var instance: TrackOverlayService? = null

        /**
         * 追踪一个无障碍节点的中心位置。
         *
         * @param node 目标节点
         * @author Joker.X
         */
        fun addNodePosition(node: AccessibilityNodeInfo) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            addXyPosition(rect.exactCenterX(), rect.exactCenterY())
        }

        /**
         * 追踪一个屏幕坐标点。
         *
         * @param x 横坐标
         * @param y 纵坐标
         * @author Joker.X
         */
        fun addXyPosition(x: Float, y: Float) {
            instance?.addPoint(TrackPoint(x, y))
        }

        /**
         * 追踪一次滑动轨迹。
         *
         * @param startX 起点横坐标
         * @param startY 起点纵坐标
         * @param endX 终点横坐标
         * @param endY 终点纵坐标
         * @param duration 滑动时长
         * @author Joker.X
         */
        fun addSwipePosition(startX: Float, startY: Float, endX: Float, endY: Float, duration: Long) {
            instance?.addSwipePoint(
                SwipeTrackPoint(
                    start = TrackPoint(startX, startY),
                    end = TrackPoint(endX, endY),
                    duration = duration,
                ),
            )
        }
    }
}

/**
 * 追踪点。
 *
 * 记录绘制时的屏幕尺寸与旋转方向，在旋转后把逻辑坐标重新换算为当前屏幕坐标。
 *
 * @param x 横坐标
 * @param y 纵坐标
 * @author Joker.X
 */
private data class TrackPoint(val x: Float, val y: Float) {

    val id: Long = trackAutoId.incrementAndGet()

    private val screenSize = ScreenMetrics.getScreenSize()

    private val rotation = displayRotation()

    /**
     * 计算当前屏幕坐标系下的中心点。
     *
     * @return 当前中心点
     * @author Joker.X
     */
    fun curCenter(): Offset {
        val currentSize = ScreenMetrics.getScreenSize()
        val currentRotation = displayRotation()
        val (physicalX, physicalY) =
            screenToPhysical(x, y, screenSize.width, screenSize.height, rotation)
        return physicalToScreen(
            physicalX,
            physicalY,
            currentSize.width,
            currentSize.height,
            currentRotation,
        )
    }
}

/**
 * 滑动追踪点。
 *
 * @param start 起点
 * @param end 终点
 * @param duration 滑动时长
 * @author Joker.X
 */
private data class SwipeTrackPoint(
    val start: TrackPoint,
    val end: TrackPoint,
    val duration: Long,
) {
    val id: Long = trackAutoId.incrementAndGet()
}

/**
 * 读取当前屏幕旋转方向。
 *
 * Application 等非可视 Context 不能直接读取 display，统一通过 DisplayManager 获取。
 *
 * @return Surface 旋转常量
 * @author Joker.X
 */
private fun displayRotation(): Int {
    val context = AppRuntimeContext.application
    return runCatching {
        val manager = context.getSystemService(DisplayManager::class.java)
        manager.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
    }.getOrDefault(Surface.ROTATION_0)
}

/**
 * 把逻辑屏幕坐标换算为物理坐标。
 *
 * @param sx 逻辑横坐标
 * @param sy 逻辑纵坐标
 * @param sw 逻辑屏幕宽
 * @param sh 逻辑屏幕高
 * @param rot 旋转方向
 * @return 物理坐标
 * @author Joker.X
 */
private fun screenToPhysical(sx: Float, sy: Float, sw: Int, sh: Int, rot: Int): Offset =
    when (rot) {
        Surface.ROTATION_0 -> Offset(sx, sy)
        Surface.ROTATION_90 -> Offset(sh - sy, sx)
        Surface.ROTATION_180 -> Offset(sw - sx, sh - sy)
        Surface.ROTATION_270 -> Offset(sy, sw - sx)
        else -> Offset(sx, sy)
    }

/**
 * 把物理坐标换算为当前屏幕的逻辑坐标。
 *
 * @param px 物理横坐标
 * @param py 物理纵坐标
 * @param sw 当前屏幕宽
 * @param sh 当前屏幕高
 * @param rot 当前旋转方向
 * @return 逻辑坐标
 * @author Joker.X
 */
private fun physicalToScreen(px: Float, py: Float, sw: Int, sh: Int, rot: Int): Offset =
    when (rot) {
        Surface.ROTATION_0 -> Offset(px, py)
        Surface.ROTATION_90 -> Offset(py, sh - px)
        Surface.ROTATION_180 -> Offset(sw - px, sh - py)
        Surface.ROTATION_270 -> Offset(sw - py, px)
        else -> Offset(px, py)
    }

/**
 * 绘制单个追踪标记。
 *
 * 沿用 gkd 的固定标记配色（黄色十字与红色同心圆环），在任何界面上都能一眼定位命中位置，
 * 因此不复用主题语义色。
 *
 * @param center 标记中心
 * @param pointRadius 标记半径
 * @param strokeWidth 线宽
 * @author Joker.X
 */
private fun DrawScope.drawTrackMarker(
    center: Offset,
    pointRadius: Float,
    strokeWidth: Float,
    color: Color,
) {
    drawLine(
        color = color,
        start = Offset(center.x, center.y - pointRadius),
        end = Offset(center.x, center.y + pointRadius),
        strokeWidth = strokeWidth,
    )
    drawLine(
        color = color,
        start = Offset(center.x - pointRadius, center.y),
        end = Offset(center.x + pointRadius, center.y),
        strokeWidth = strokeWidth,
    )
    val ringSize = 3
    repeat(ringSize) { index ->
        drawCircle(
            color = color,
            radius = pointRadius * 0.8f / ringSize * (index + 1),
            center = center,
            style = Stroke(strokeWidth),
        )
    }
}

/**
 * 追踪标记预览内容。
 *
 * @author Joker.X
 */
@Composable
private fun TrackMarkerSample() {
    Box(
        modifier = Modifier
            .size(120.dp)
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        val markerColor = AppColors.primary
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawTrackMarker(
                center = Offset(size.width / 2f, size.height / 2f),
                pointRadius = size.minDimension * 0.4f,
                strokeWidth = 2f,
                color = markerColor,
            )
        }
    }
}

/**
 * 追踪标记浅色预览。
 *
 * @author Joker.X
 */
@ComponentPreview
@Composable
private fun TrackMarkerPreview() {
    AppTheme {
        TrackMarkerSample()
    }
}

/**
 * 追踪标记深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun TrackMarkerPreviewDark() {
    AppTheme(darkTheme = true) {
        TrackMarkerSample()
    }
}
