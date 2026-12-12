package com.joker.defthand.feature.record.impl.service

import android.graphics.PointF
import com.joker.defthand.feature.record.api.R
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.accessibility.A11yTextInput
import com.joker.defthand.core.automation.privilege.privilegeContextFlow
import com.joker.defthand.core.accessibility.A11yRuntime
import com.joker.defthand.feature.rule.api.base.RuleToast
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.designsystem.util.screen.ScreenMetrics
import com.joker.defthand.feature.record.api.model.RecordMacro
import com.joker.defthand.feature.record.api.model.RecordStep
import com.joker.defthand.feature.record.api.model.RecordStepBounds
import com.joker.defthand.feature.record.api.model.RecordStepType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.joker.defthand.feature.record.api.R as RecordRes

/**
 * 宏回放。
 *
 * 回放不经过无障碍手势，而是由特权服务把每个步骤按录制时的路径与时长逐事件注入系统，
 * 因此弧线、圆圈等自由轨迹可以还原，且不受无障碍整段单指下发的限制；
 * 支持操作轨迹、播放速度、播放次数与播放延迟，一次只允许一个宏在回放，
 * 再次点击正在播放的宏按键即可取消。
 *
 * 文字输入步骤在回放时退化为一次点击，仅用于聚焦目标输入框。
 *
 * @author Joker.X
 */
object RecordPlayer {

    /** 拉起追踪服务后等待其就绪的时长。 */
    private const val TRACK_READY_DELAY_MILLIS = 180L

    /** 单击手势时长。 */
    private const val CLICK_DURATION_MILLIS = 40L

    /** 长按手势最短时长。 */
    private const val LONG_PRESS_MIN_MILLIS = 500L

    /** 滑动轨迹最短展示时长。 */
    private const val SWIPE_MIN_MILLIS = 200L

    /** 文字输入前等待输入框聚焦与键盘就绪的时长。 */
    private const val INPUT_FOCUS_DELAY_MILLIS = 300L

    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

    private val _playingMacroIdFlow = MutableStateFlow<String?>(null)

    /** 正在回放的宏标识，为空表示空闲。 */
    val playingMacroIdFlow: StateFlow<String?> = _playingMacroIdFlow

    private var playJob: Job? = null

    /**
     * 回放一个宏。
     *
     * @param macro 目标宏
     * @author Joker.X
     */
    fun play(macro: RecordMacro) {
        // 再次点击正在播放的宏按键即取消这次播放
        if (_playingMacroIdFlow.value == macro.id) {
            cancel()
            return
        }
        if (playJob?.isActive == true) return
        // 回放依赖特权服务注入触摸，未连接时提示用户先开启
        if (privilegeContextFlow.value == null) {
            RuleToast.show(AppRuntimeContext.application.getString(RecordRes.string.record_need_privilege))
            return
        }
        playJob = scope.launch {
            _playingMacroIdFlow.value = macro.id
            val showTrack = macro.playback.showTrack
            try {
                // 操作轨迹在回放时逐个显示正在执行的操作
                if (showTrack) {
                    RecordTrackOverlay.ensure()
                    delay(TRACK_READY_DELAY_MILLIS)
                }
                val playback = macro.playback
                if (playback.delaySeconds > 0) delay(playback.delaySeconds * 1000L)
                // 执行速度以倍率表示，1 倍为原速
                val speed = playback.speed.coerceIn(1, 10).toFloat()
                repeat(playback.repeatCount.coerceAtLeast(1)) {
                    if (!currentCoroutineContext().isActive) return@repeat
                    playOnce(macro, speed, showTrack)
                }
            } catch (cancelled: CancellationException) {
                // 用户取消回放时正常结束，不当作异常处理
                throw cancelled
            } catch (error: Throwable) {
                AppLogger.d("宏回放异常", error)
            } finally {
                if (showTrack) RecordTrackOverlay.release()
                _playingMacroIdFlow.value = null
            }
        }
    }

    /**
     * 取消当前回放。
     *
     * @author Joker.X
     */
    fun cancel() {
        playJob?.cancel()
        playJob = null
        _playingMacroIdFlow.value = null
    }

    /**
     * 按顺序执行一次全部步骤。
     *
     * @param macro 目标宏
     * @param speed 速度倍率
     * @param showTrack 是否展示操作轨迹
     * @author Joker.X
     */
    private suspend fun playOnce(macro: RecordMacro, speed: Float, showTrack: Boolean) {
        macro.steps.forEachIndexed { index, step ->
            if (!currentCoroutineContext().isActive) return
            // 按录制时的时间轴等待，速度倍率同时作用于等待与手势时长
            if (step.delayMs > 0) {
                delay(RecordStepBounds.stepDelay((step.delayMs / speed).toLong()))
            }
            if (showTrack) RecordTrackOverlay.show(step, index + 1)
            injectStep(step, speed)
        }
    }

    /**
     * 注入单个步骤。
     *
     * 步骤路径与时长按屏幕尺寸与速度倍率换算后交给录制触摸注入通道，
     * 逐事件注入会在 IO 线程按真实时长执行，避免阻塞主线程；
     * 事件注入不可用时降级为特权 shell 的直线滑动。
     *
     * @param step 操作步骤
     * @param speed 速度倍率
     * @author Joker.X
     */
    private suspend fun injectStep(step: RecordStep, speed: Float) {
        // 系统返回不注入触摸，直接下发返回键。
        if (step.type == RecordStepType.BACK) {
            A11yRuntime.performActionBack()
            return
        }
        val size = ScreenMetrics.getScreenSize()
        if (size.width <= 0 || size.height <= 0) return
        val points = buildPathPoints(step, size.width, size.height)
        if (points.isEmpty()) return
        val baseDuration = when (step.type) {
            RecordStepType.CLICK, RecordStepType.INPUT, RecordStepType.BACK -> CLICK_DURATION_MILLIS
            RecordStepType.LONG_PRESS -> step.durationMs.coerceAtLeast(LONG_PRESS_MIN_MILLIS)
            RecordStepType.SWIPE -> step.durationMs.coerceAtLeast(SWIPE_MIN_MILLIS)
        }
        val duration = (baseDuration / speed).toLong()
            .coerceIn(1L, RecordStepBounds.MAX_GESTURE_DURATION_MILLIS)
        val injected = withContext(Dispatchers.IO) { RecordTouchInjector.injectPath(points, duration) }
        if (!injected) {
            val first = points.first()
            val last = points.last()
            val fallback = RecordTouchInjector.swipeLinear(first.x, first.y, last.x, last.y, duration)
            if (!fallback) {
                AppLogger.d("宏回放注入失败 type=${step.type} points=${points.size}")
            }
        }
        // 文字输入：上面的手势负责点击聚焦输入框，随后写入文本。
        if (step.type == RecordStepType.INPUT) {
            delay(INPUT_FOCUS_DELAY_MILLIS)
            A11yTextInput.input(step.text)
        }
    }

    /**
     * 把步骤换算为屏幕像素路径点。
     *
     * 滑动优先使用录制保存的完整采样点，因此弧线与圆圈能原样复现；
     * 采样点缺失时退化为起止点，单击与长按只有起点。
     *
     * @param step 操作步骤
     * @param width 屏幕宽度
     * @param height 屏幕高度
     * @return 屏幕坐标下的路径点
     * @author Joker.X
     */
    private fun buildPathPoints(step: RecordStep, width: Int, height: Int): List<PointF> {
        if (step.type == RecordStepType.SWIPE && step.path.size >= 4) {
            val points = ArrayList<PointF>(step.path.size / 2)
            var index = 0
            while (index + 1 < step.path.size) {
                points += PointF(step.path[index] * width, step.path[index + 1] * height)
                index += 2
            }
            if (points.isNotEmpty()) return points
        }
        val start = PointF(step.startX * width, step.startY * height)
        if (step.type != RecordStepType.SWIPE) return listOf(start)
        return listOf(start, PointF(step.endX * width, step.endY * height))
    }
}
