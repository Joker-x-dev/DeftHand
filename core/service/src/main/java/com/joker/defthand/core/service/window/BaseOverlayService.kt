package com.joker.defthand.core.service.window

import android.os.Build
import android.content.Context
import android.content.res.Configuration
import android.hardware.input.InputManager
import android.view.WindowManager
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.doOnLayout
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.service.BaseService
import com.joker.defthand.core.service.startForegroundServiceNotification
import com.joker.defthand.core.service.useStopReceiver
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch

/**
 * 无交互绘制浮层服务基类。
 *
 * 承载「只绘制、不接收触摸」的浮层公共能力：前台通知与停止广播、绘制层窗口托管
 * （窗口参数、首次布局后的窗口原点校正、屏幕尺寸与方向变化重算）、截图时临时隐藏内容、
 * 销毁时统一移除图层。
 *
 * 单窗浮层直接继承本类并创建一个 [OverlayLayer]；逐点独立成窗的浮层由子类继承
 * [OverlayLayer] 实现各自的尺寸与位置换算。
 *
 * @author Joker.X
 */
abstract class BaseOverlayService : BaseService() {

    private val lifecycleOwner = WindowLifecycleOwner()

    /** 屏幕尺寸或方向变化广播，各图层据此重新换算位置。 */
    private val resizeFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** 已创建的绘制层，销毁时统一移除。 */
    private val layers = mutableListOf<OverlayLayer>()

    private val _overlayOrigin = mutableStateOf(Offset.Zero)

    /**
     * 绘制层窗口原点相对屏幕原点的偏移。
     *
     * 供按屏幕坐标绘制内容的浮层把屏幕坐标换算为窗口内坐标。
     */
    protected val overlayOrigin: State<Offset>
        get() = _overlayOrigin

    /** 前台通知渠道标识。 */
    protected abstract fun notificationChannelId(): String

    /** 前台通知标识。 */
    protected abstract fun notificationId(): Int

    /** 前台通知标题，同时作为通知渠道名称。 */
    protected abstract fun notificationTitle(): String

    /** 前台通知内容，为空时不展示。 */
    protected open fun notificationText(): String? = null

    /**
     * 屏幕尺寸或方向变化后广播给各图层。
     *
     * @param newConfig 新配置
     * @author Joker.X
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        resizeFlow.tryEmit(Unit)
    }

    init {
        useStopReceiver()
        onCreated {
            lifecycleOwner.onCreate()
            startForegroundServiceNotification(
                channelId = notificationChannelId(),
                title = notificationTitle(),
                text = notificationText(),
                notificationId = notificationId(),
            )
        }
        onDestroyed {
            layers.toList().forEach { it.removeView() }
            layers.clear()
            lifecycleOwner.onDestroy()
        }
    }

    /**
     * 单个绘制层。
     *
     * 对应一个覆盖屏幕的透明窗口，只绘制内容、不接收触摸；首次 [updateViewLayout] 时挂载窗口，
     * 挂载后测量窗口参数原点与屏幕原点的固定偏移并校正位置，屏幕尺寸或方向变化时回调
     * [onScreenChanged]。图层在构造时自动登记，服务销毁时由基类统一移除。
     *
     * @author Joker.X
     */
    protected abstract inner class OverlayLayer {

        private val view = ComposeView(this@BaseOverlayService).apply {
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setViewTreeLifecycleOwner(lifecycleOwner)
            setContent {
                AppTheme {
                    // 截图等场景需要临时隐藏全部浮层内容
                    val hidden by WindowRuntime.contentHiddenFlow.collectAsState()
                    Box(
                        modifier = Modifier.drawWithContent {
                            if (!hidden) drawContent()
                        },
                    ) {
                        ComposeContent()
                    }
                }
            }
        }

        private val layoutParams = OverlayWindowParams.wrapContent().apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // Android 12+ 需控制不透明触摸层不遮挡下方交互
                alpha = maxTouchAlpha()
            }
        }

        private val locationOnScreen = IntArray(2)

        /** 窗口参数原点到屏幕原点的偏移，首次布局后测量得出并用于校正绘制位置。 */
        private var originOffsetX = 0

        private var originOffsetY = 0

        protected var connected = false

        protected var removed = false

        /** 窗口原点是否已测量完成。 */
        private var originMeasured = false

        /** 屏幕变化订阅任务，随图层移除取消，避免订阅列表长期持有已移除的图层。 */
        private var resizeJob: Job? = null

        init {
            layers += this
        }

        /** 绘制图层内容。 */
        @Composable
        protected abstract fun ComposeContent()

        /** 屏幕尺寸或方向变化后重新换算图层位置。 */
        protected open fun onScreenChanged() = Unit

        /** 图层被移除时的清理回调，用于取消动画等资源。 */
        protected open fun onRemoved() = Unit

        /**
         * 是否把窗口移动到 [updateViewLayout] 请求的屏幕位置。
         *
         * 逐点定位的浮层需要（窗口参数与屏幕坐标存在固定偏差，必须校正到请求位置）；
         * 铺满屏幕的浮层应返回 false，此时只发布实测原点、不移动窗口，避免对全屏窗口
         * 重复补偿导致内容整体偏移。
         *
         * @return 需要把窗口校正到请求位置时返回 true
         * @author Joker.X
         */
        protected open fun alignsWindowToRequest(): Boolean = true

        /**
         * 移除窗口。
         *
         * @author Joker.X
         */
        fun removeView() {
            if (removed) return
            removed = true
            // 取消屏幕变化订阅；否则已移除的图层会被 resizeFlow 的订阅列表长期持有。
            resizeJob?.cancel()
            resizeJob = null
            onRemoved()
            runCatching { windowManager().removeView(view) }
        }

        /**
         * 更新窗口位置与尺寸。
         *
         * 首次调用会挂载窗口并测量窗口参数与屏幕坐标的偏移。
         *
         * @param x 横坐标
         * @param y 纵坐标
         * @param width 宽度
         * @param height 高度
         * @author Joker.X
         */
        fun updateViewLayout(
            x: Number,
            y: Number,
            width: Number = layoutParams.width,
            height: Number = layoutParams.height,
        ) {
            if (removed) return
            // 悬浮窗参数以内容区原点为基准，先按已测得的偏移换算，保证绘制落在目标屏幕坐标
            layoutParams.x = x.toInt() - originOffsetX
            layoutParams.y = y.toInt() - originOffsetY
            layoutParams.width = width.toInt()
            layoutParams.height = height.toInt()
            if (!connected) {
                try {
                    windowManager().addView(view, layoutParams)
                } catch (error: RuntimeException) {
                    handleStartupFailure(error)
                    return
                }
                connected = true
                // 首次添加后测量窗口实际屏幕位置，得到窗口参数与屏幕坐标的固定偏移并立即校正
                if (alignsWindowToRequest()) {
                    view.post {
                        if (removed) return@post
                        runCatching { view.getLocationOnScreen(locationOnScreen) }
                        val dx = locationOnScreen[0] - layoutParams.x
                        val dy = locationOnScreen[1] - layoutParams.y
                        if (dx != 0 || dy != 0) {
                            originOffsetX = dx
                            originOffsetY = dy
                            layoutParams.x -= dx
                            layoutParams.y -= dy
                            runCatching { windowManager().updateViewLayout(view, layoutParams) }
                        }
                    }
                } else {
                    // 全屏浮层的原点必须在布局完成后测量，否则读到未布局的坐标
                    view.doOnLayout { measureFullScreenOrigin() }
                }
                serviceScope.launch { resizeFlow.collect { onScreenChanged() } }.also { resizeJob = it }
            } else {
                runCatching { windowManager().updateViewLayout(view, layoutParams) }
            }
        }

        /**
         * 测量全屏浮层窗口在屏幕上的原点。
         *
         * 由 [doOnLayout] 在布局完成后调用一次，并把窗口原点交给内容换算屏幕坐标；
         * 不移动窗口，避免与实测原点重复补偿。
         *
         * @author Joker.X
         */
        private fun measureFullScreenOrigin() {
            if (originMeasured || removed) return
            runCatching { view.getLocationOnScreen(locationOnScreen) }
            _overlayOrigin.value =
                Offset(locationOnScreen[0].toFloat(), locationOnScreen[1].toFloat())
            originMeasured = true
        }

        /**
         * 获取窗口管理器。
         *
         * @return 窗口管理器
         * @author Joker.X
         */
        protected fun windowManager(): WindowManager =
            getSystemService(Context.WINDOW_SERVICE) as WindowManager

        /**
         * 读取系统允许的最大遮挡触摸不透明度。
         *
         * @return 不透明度
         * @author Joker.X
         */
        private fun maxTouchAlpha(): Float {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return 1f
            return runCatching {
                val manager = getSystemService(InputManager::class.java)
                manager.maximumObscuringOpacityForTouch
            }.getOrDefault(1f)
        }
    }
}
