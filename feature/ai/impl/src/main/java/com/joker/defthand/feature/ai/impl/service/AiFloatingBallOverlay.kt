package com.joker.defthand.feature.ai.impl.service

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.ComponentCallbacks
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.IntRect
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.joker.defthand.core.accessibility.A11yRuntime
import com.joker.defthand.core.accessibility.A11yWindowHost
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.foundation.scope.appScope
import com.joker.defthand.core.service.window.OverlayWindowParams
import com.joker.defthand.core.service.window.WindowBoundsRegistry
import com.joker.defthand.core.service.window.WindowLifecycleOwner
import com.joker.defthand.core.service.window.WindowRuntime
import com.joker.defthand.core.service.window.allowBeyondSafeArea
import com.joker.defthand.core.ui.component.floating.AppFloatingHost
import com.joker.defthand.core.ui.component.floating.FloatingBallSize
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.api.runtime.AiFloatingBallRuntime
import com.joker.defthand.feature.ai.api.runtime.AutomationOverlayGateway
import com.joker.defthand.feature.ai.impl.component.AiFloatingBallBounds
import com.joker.defthand.feature.ai.impl.component.AiFloatingBallCardActions
import com.joker.defthand.feature.ai.impl.component.AiFloatingBallLayout
import com.joker.defthand.feature.ai.impl.component.AiFloatingBallWindow
import com.joker.defthand.feature.ai.impl.state.AiFloatingBallState
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** 悬浮球在自绘区域登记表里的键。 */
private const val OVERLAY_KEY = "ai_floating_ball"


/** 长按进入说话的阈值（毫秒），避免误触普通点按。 */
private const val HOLD_THRESHOLD_MS = 400L

/** 有效录音最短按压时长（毫秒），过短按误触取消。 */
private const val MIN_RECORDING_MS = 500L

/** 上滑取消距离（dp）。 */
private const val CANCEL_DISTANCE_DP = 64f

/**
 * 悬浮球覆盖层宿主。
 *
 * 复用无障碍覆盖层体系，不申请悬浮窗权限：全屏透明视觉舞台负责绘制球体、语音面板与提示，
 * 球体位置上的小尺寸透明代理窗口负责处理点按、拖动与长按说话。两窗分离避免拖动时重排全屏窗口，
 * 手指移出球体范围后触摸仍持续投递给代理窗口。
 *
 * @author Joker.X
 */
object AiFloatingBallOverlay {

    private var initialized = false
    private var ballState: AiFloatingBallState? = null
    private var runtime: AiFloatingBallRuntime? = null
    private var host: A11yWindowHost? = null
    private var lifecycleOwner: WindowLifecycleOwner? = null
    private var stageView: ComposeView? = null
    private var proxyView: View? = null
    private var stageLayoutParams: WindowManager.LayoutParams? = null
    private var proxyParams: WindowManager.LayoutParams? = null
    private var backCallback: Pair<View, OnBackInvokedCallback>? = null
    private var ballSizePx = 0
    private var density = 3f

    /** 顶部状态栏或挖孔安全区高度（像素）。 */
    private var topInsetPx = 0

    /** 底部导航栏或手势区安全区高度（像素）。 */
    private var bottomInsetPx = 0
    private var touchSlopPx = 16f
    private var cancelDistancePx = 192f

    /** 球的当前屏幕矩形，视觉舞台直接读取。 */
    private val boundsState = mutableStateOf(AiFloatingBallBounds(0, 0, 0))

    /** 手指是否已滑入取消区，视觉舞台直接读取。 */
    private val cancelArmedState = mutableStateOf(false)

    private val handler = Handler(Looper.getMainLooper())
    private var pendingHold: Runnable? = null
    /** 等待语音设置水合的悬浮球识别启动任务。 */
    private var pendingListeningStart: Job? = null

    /** 同步更新球体和触摸代理的停靠动画。 */
    private var settling: ValueAnimator? = null
    private var touchActive by mutableStateOf(false)
    private var dragging = false
    private var holdStarted = false
    private var touchDownRawX = 0f
    private var touchDownRawY = 0f
    private var touchStartLeft = 0
    private var touchStartTop = 0
    private var holdStartedAt = 0L

    /**
     * 启动悬浮球状态观察。
     *
     * @param bridge Agent 运行快照桥梁，用于球体运行态展示
     * @param state 悬浮球开关与位置状态
     * @param runtime 悬浮球语音运行时
     * @author Joker.X
     */
    fun initialize(
        state: AiFloatingBallState,
        runtime: AiFloatingBallRuntime,
    ) {
        if (initialized) return
        initialized = true
        ballState = state
        this.runtime = runtime
        registerConfigurationCallback()
        appScope.launch(Dispatchers.Main.immediate) {
            combine(
                A11yRuntime.windowRunning,
                state.enabled,
                WindowRuntime.appForegroundFlow,
            ) { connected, enabled, foreground ->
                connected && enabled && !foreground
            }
                .distinctUntilChanged()
                .collect { needed ->
                    if (needed) createOverlay() else destroyOverlay()
                }
        }
        appScope.launch(Dispatchers.Main.immediate) {
            state.position.collect { position ->
                if (!dragging) updateBoundsFromPosition(position)
            }
        }
        appScope.launch(Dispatchers.Main.immediate) {
            this@AiFloatingBallOverlay.runtime?.cardState
                ?.map { card -> card.expanded }
                ?.distinctUntilChanged()
                ?.collect { expanded -> applyCardExpanded(expanded) }
        }
    }

    /**
     * 监听屏幕旋转与分辨率变化，按归一化位置重新摆放球体。
     *
     * @author Joker.X
     */
    private fun registerConfigurationCallback() {
        AppRuntimeContext.application.registerComponentCallbacks(
            object : ComponentCallbacks {
                override fun onConfigurationChanged(newConfig: Configuration) {
                    handler.post {
                        val position = ballState?.position?.value ?: return@post
                        if (!dragging && !holdStarted) updateBoundsFromPosition(position)
                    }
                }

                @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
                override fun onLowMemory() = Unit
            },
        )
    }

    /**
     * 主线程创建视觉舞台与触控代理窗口。
     *
     * @author Joker.X
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun createOverlay() {
        if (stageView != null || proxyView != null) return
        val service = A11yRuntime.windowHost ?: return
        val ballRuntime = runtime ?: return

        val metrics = AppRuntimeContext.application.resources.displayMetrics
        density = metrics.density
        readSafeInsets()
        ballSizePx = (FloatingBallSize.value * density).roundToInt()
        cancelDistancePx = CANCEL_DISTANCE_DP * density
        touchSlopPx = ViewConfiguration.get(service.context).scaledTouchSlop.toFloat()

        val owner = WindowLifecycleOwner().apply { onCreate() }
        val stage = ComposeView(service.context).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            // API 33 以下由返回键监听收起卡片；API 33 及以上由 OnBackInvokedCallback 处理。
            setOnKeyListener { _, keyCode, event ->
                if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP &&
                    ballRuntime.cardState.value.expanded
                ) {
                    ballRuntime.collapse()
                    true
                } else {
                    false
                }
            }
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                AppTheme {
                    val uiState by ballRuntime.uiState.collectAsState()
                    val cardState by ballRuntime.cardState.collectAsState()
                    val snapshot by AutomationOverlayGateway.state.collectAsState()
                    val hidden by WindowRuntime.contentHiddenFlow.collectAsState()
                    val actions = AiFloatingBallCardActions(
                        onCollapse = { ballRuntime.collapse() },
                        onSubmit = { text -> ballRuntime.submitInput(text) },
                        onCaptureScreen = { ballRuntime.captureScreen() },
                        onClearImage = { ballRuntime.clearPendingImage() },
                        onOpenApp = {
                            ballRuntime.collapse()
                            openApp()
                        },
                        onHide = { ballState?.updateEnabled(false) },
                        onStop = { ballRuntime.stopTask() },
                        onPause = { ballRuntime.pauseTask() },
                        onResume = { ballRuntime.resumeTask() },
                        onApprove = { ballRuntime.approveConfirm() },
                        onReject = { ballRuntime.rejectConfirm() },
                    )
                    AppFloatingHost {
                        AiFloatingBallWindow(
                            bounds = boundsState.value,
                            uiState = uiState,
                            cancelArmed = cancelArmedState.value,
                            proxyPressed = touchActive,
                            onVoiceVisibilityChanged = ::setVoiceScrim,
                            running = snapshot.running || snapshot.pendingConfirm != null,
                            onCompactBounds = ::syncProxyBounds,
                            cardState = cardState,
                            runSnapshot = snapshot,
                            actions = actions,
                            modifier = Modifier
                                .fillMaxSize()
                                .drawWithContentSafely(hidden),
                        )
                    }
                }
            }
        }
        // 未展开时视觉舞台不可触摸也不可获焦，层级高于系统状态栏且不需要悬浮窗权限。
        val stageLayout = OverlayWindowParams.fullScreen(
            windowType = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        ).apply {
            syncStageFlags(this, expanded = ballRuntime.cardState.value.expanded)
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        }
        if (!service.addWindow(stage, stageLayout)) {
            owner.onDestroy()
            return
        }

        val proxy = View(service.context).apply {
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            contentDescription = service.context.getString(AiRes.string.ai_floating_ball)
            setOnTouchListener { _, event -> handleTouch(event) }
        }
        val proxyLayout = WindowManager.LayoutParams(
            ballSizePx,
            ballSizePx,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            allowBeyondSafeArea()
        }
        if (!service.addWindow(proxy, proxyLayout)) {
            service.removeWindow(stage)
            owner.onDestroy()
            return
        }

        host = service
        lifecycleOwner = owner
        stageView = stage
        proxyView = proxy
        stageLayoutParams = stageLayout
        proxyParams = proxyLayout
        updateBoundsFromPosition(ballState?.position?.value ?: return)
        applyCardExpanded(ballRuntime.cardState.value.expanded)
    }

    /**
     * 移除悬浮球窗口并中止进行中的语音会话。
     *
     * @author Joker.X
     */
    private fun destroyOverlay() {
        settling?.cancel()
        pendingHold?.let(handler::removeCallbacks)
        pendingHold = null
        // 取消等待水合的启动请求；尚未进入收音的请求不应在窗口移除后启动识别。
        pendingListeningStart?.cancel()
        pendingListeningStart = null
        if (holdStarted || dragging) {
            runtime?.cancelListening()
        }
        unregisterBackCallback()
        stageView?.let { view ->
            view.clearFocus()
            hideKeyboard(view)
        }
        if (runtime?.cardState?.value?.expanded == true) {
            runtime?.collapse()
        }
        touchActive = false
        dragging = false
        holdStarted = false
        cancelArmedState.value = false
        proxyView?.let { view -> host?.removeWindow(view) }
        stageView?.let { view -> host?.removeWindow(view) }
        lifecycleOwner?.onDestroy()
        host = null
        lifecycleOwner = null
        stageView = null
        proxyView = null
        voiceScrim = false
        stageLayoutParams = null
        proxyParams = null
        WindowBoundsRegistry.clear(OVERLAY_KEY)
    }

    /**
     * 同步卡片展开状态：展开时舞台可触摸并可获焦，用于卡片点击与输入法；收起时恢复纯绘制舞台。
     *
     * @param expanded 卡片是否展开
     */
    private fun applyCardExpanded(expanded: Boolean) {
        val stage = stageView ?: return
        val stageLayout = stageLayoutParams ?: return
        val service = host ?: return
        syncStageFlags(stageLayout, expanded)
        service.updateWindow(stage, stageLayout)
        proxyView?.let { proxy ->
            val proxyLayout = proxyParams ?: return@let
            proxyLayout.flags = if (expanded) {
                proxyLayout.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            } else {
                proxyLayout.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            }
            service.updateWindow(proxy, proxyLayout)
        }
        registerCurrentBounds()
        if (expanded) {
            registerBackCallback(stage)
            stage.requestFocus()
        } else {
            unregisterBackCallback()
            stage.clearFocus()
            hideKeyboard(stage)
        }
    }

    /** 语音反馈独立于对话卡片，不接管输入焦点。 */
    private var voiceScrim = false

    /**
     * 语音蒙版仅在可见期间接收外部点击，长按收音仍由球体代理处理。
     * @param visible 语音反馈是否展开
     */
    private fun setVoiceScrim(visible: Boolean) {
        if (visible == voiceScrim) return
        voiceScrim = visible
        val stage = stageView ?: return
        val params = stageLayoutParams ?: return
        syncStageFlags(params, runtime?.cardState?.value?.expanded == true)
        host?.updateWindow(stage, params)
    }

    /**
     * 仅对话卡片获取焦点，两种蒙版均接收触摸。
     *
     * @param params 舞台窗口参数
     * @param expanded 卡片是否展开
     */
    private fun syncStageFlags(params: WindowManager.LayoutParams, expanded: Boolean) {
        var flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        if (!expanded) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            if (!voiceScrim) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        params.flags = flags
    }

    /**
     * 注册系统返回回调，按返回先收起悬浮球卡片。
     *
     * @param view 舞台视图
     */
    private fun registerBackCallback(view: View) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || backCallback != null) return
        val dispatcher = view.findOnBackInvokedDispatcher() ?: return
        val callback = OnBackInvokedCallback {
            if (runtime?.cardState?.value?.expanded == true) runtime?.collapse()
        }
        dispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_OVERLAY, callback)
        backCallback = view to callback
    }

    /** 注销系统返回回调。 */
    private fun unregisterBackCallback() {
        val (view, callback) = backCallback ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { view.findOnBackInvokedDispatcher()?.unregisterOnBackInvokedCallback(callback) }
        }
        backCallback = null
    }

    /**
     * 收起输入法并清除视图焦点。
     *
     * @param view 舞台视图
     */
    private fun hideKeyboard(view: View) {
        val manager = AppRuntimeContext.application.getSystemService(InputMethodManager::class.java)
        manager?.hideSoftInputFromWindow(view.windowToken, 0)
    }

    /**
     * 读取系统栏与挖孔安全区，约束球体停靠范围。
     */
    private fun readSafeInsets() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val manager = AppRuntimeContext.application.getSystemService(WindowManager::class.java)
            val insets = manager?.maximumWindowMetrics?.windowInsets?.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
            )
            topInsetPx = insets?.top ?: 0
            bottomInsetPx = insets?.bottom ?: 0
        } else {
            topInsetPx = systemDimensionPx("status_bar_height")
            bottomInsetPx = systemDimensionPx("navigation_bar_height")
        }
    }

    /**
     * 读取系统尺寸资源。
     *
     * @param name 系统资源名称
     * @return 资源像素值，读取失败时为 0
     */
    @SuppressLint("DiscouragedApi", "InternalInsetResource")
    private fun systemDimensionPx(name: String): Int {
        val resources = AppRuntimeContext.application.resources
        val resId = resources.getIdentifier(name, "dimen", "android")
        return if (resId > 0) resources.getDimensionPixelSize(resId) else 0
    }

    /**
     * 按停靠位置刷新球体矩形与代理窗口位置。
     *
     * @param position 停靠位置
     * @author Joker.X
     */
    private fun updateBoundsFromPosition(position: com.joker.defthand.feature.ai.api.model.AiFloatingBallPosition) {
        if (proxyView == null && stageView == null) return
        settling?.cancel()
        val metrics = AppRuntimeContext.application.resources.displayMetrics
        val bounds = AiFloatingBallLayout.bounds(
            position = position,
            screenWidthPx = metrics.widthPixels,
            screenHeightPx = metrics.heightPixels,
            sizePx = ballSizePx,
            density = density,
            topInsetPx = topInsetPx,
            bottomInsetPx = bottomInsetPx,
        )
        applyBounds(bounds)
    }

    /**
     * 应用球的屏幕矩形到视觉状态、代理窗口与自绘区域登记表。
     *
     * @param bounds 新的球体矩形
     * @author Joker.X
     */
    private fun applyBounds(bounds: AiFloatingBallBounds) {
        boundsState.value = bounds
    }

    /**
     * 触摸区域跟随动画中的可见胶囊，拖动基准始终使用逻辑球心。
     * @param area 舞台中可见的收起区域
     */
    private fun syncProxyBounds(area: IntRect) {
        val view = proxyView ?: return
        val params = proxyParams ?: return
        if (area.width <= 0 || area.height <= 0) return
        if (params.x == area.left && params.y == area.top &&
            params.width == area.width && params.height == area.height
        ) return
        params.x = area.left
        params.y = area.top
        params.width = area.width
        params.height = area.height
        host?.updateWindow(view, params)
        registerCurrentBounds()
    }

    /**
     * 按当前可交互区域登记悬浮窗占用的屏幕范围。
     *
     * 收起态只登记球体；展开后全屏舞台接收触摸，登记整屏，供录制与回放排除自家界面触摸。
     */
    private fun registerCurrentBounds() {
        if (runtime?.cardState?.value?.expanded == true) {
            val metrics = AppRuntimeContext.application.resources.displayMetrics
            WindowBoundsRegistry.update(
                OVERLAY_KEY,
                Rect(0, 0, metrics.widthPixels, metrics.heightPixels),
            )
            return
        }
        val bounds = proxyParams ?: return
        WindowBoundsRegistry.update(
            OVERLAY_KEY,
            Rect(bounds.x, bounds.y, bounds.x + bounds.width, bounds.y + bounds.height),
        )
    }

    /**
     * 处理代理窗口触摸：点按打开妙手、拖动移动球体、长按进入按住说话、上滑取消。
     *
     * @param event 触摸事件
     * @return 始终消费事件
     * @author Joker.X
     */
    private fun handleTouch(event: MotionEvent): Boolean {
        val runtime = runtime ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                settling?.cancel()
                touchActive = true
                dragging = false
                holdStarted = false
                cancelArmedState.value = false
                touchDownRawX = event.rawX
                touchDownRawY = event.rawY
                touchStartLeft = boundsState.value.left
                touchStartTop = boundsState.value.top
                val hold = Runnable {
                    if (!touchActive || dragging || holdStarted) return@Runnable
                    // 设置水合不阻塞触摸线程，识别真正开始后才进入按住说话形态。
                    pendingListeningStart = appScope.launch(Dispatchers.Main.immediate) {
                        val started = runtime.startListening()
                        pendingListeningStart = null
                        if (started && touchActive && !dragging && !holdStarted) {
                            holdStarted = true
                            holdStartedAt = SystemClock.elapsedRealtime()
                            cancelArmedState.value = false
                            proxyView?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        } else if (started) {
                            // 启动完成时手势已离开，立即丢弃尚未提交的收音。
                            runtime.cancelListening()
                        }
                    }
                }
                pendingHold = hold
                handler.postDelayed(hold, HOLD_THRESHOLD_MS)
            }

            MotionEvent.ACTION_MOVE -> {
                if (!touchActive) return true
                val dx = event.rawX - touchDownRawX
                val dy = event.rawY - touchDownRawY
                if (holdStarted) {
                    // 按住说话期间向上滑动进入取消区，松手时丢弃本次识别。
                    cancelArmedState.value = dy <= -cancelDistancePx
                } else if (!dragging) {
                    if (hypot(dx, dy) > touchSlopPx) {
                        dragging = true
                        pendingHold?.let(handler::removeCallbacks)
                        pendingHold = null
                        cancelArmedState.value = false
                    }
                }
                if (dragging) {
                    val metrics = AppRuntimeContext.application.resources.displayMetrics
                    val (left, top) = AiFloatingBallLayout.clamp(
                        left = touchStartLeft + dx.roundToInt(),
                        top = touchStartTop + dy.roundToInt(),
                        screenWidthPx = metrics.widthPixels,
                        screenHeightPx = metrics.heightPixels,
                        sizePx = ballSizePx,
                        density = density,
                        topInsetPx = topInsetPx,
                        bottomInsetPx = bottomInsetPx,
                    )
                    applyBounds(AiFloatingBallBounds(left, top, ballSizePx))
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!touchActive) return true
                touchActive = false
                pendingHold?.let(handler::removeCallbacks)
                pendingHold = null
                if (!holdStarted && pendingListeningStart != null) {
                    // 松手发生在识别启动完成前，取消等待中的启动请求。
                    pendingListeningStart?.cancel()
                    pendingListeningStart = null
                }
                if (holdStarted) {
                    val canceled = event.actionMasked == MotionEvent.ACTION_CANCEL ||
                        cancelArmedState.value ||
                        SystemClock.elapsedRealtime() - holdStartedAt < MIN_RECORDING_MS
                    holdStarted = false
                    cancelArmedState.value = false
                    if (canceled) runtime.cancelListening() else runtime.stopListening()
                } else if (dragging) {
                    dragging = false
                    snapToEdge()
                } else if (event.actionMasked == MotionEvent.ACTION_UP) {
                    runtime.toggleExpanded()
                }
            }
        }
        return true
    }

    /**
     * 松手后把球吸附到最近边缘并持久化相对位置。
     *
     * @author Joker.X
     */
    private fun snapToEdge() {
        val state = ballState ?: return
        if (ballSizePx <= 0) return
        val metrics = AppRuntimeContext.application.resources.displayMetrics
        val position = AiFloatingBallLayout.position(
            bounds = boundsState.value,
            screenWidthPx = metrics.widthPixels,
            screenHeightPx = metrics.heightPixels,
            sizePx = ballSizePx,
            density = density,
            topInsetPx = topInsetPx,
            bottomInsetPx = bottomInsetPx,
        )
        val start = boundsState.value
        val target = AiFloatingBallLayout.bounds(
            position = position,
            screenWidthPx = metrics.widthPixels,
            screenHeightPx = metrics.heightPixels,
            sizePx = ballSizePx,
            density = density,
            topInsetPx = topInsetPx,
            bottomInsetPx = bottomInsetPx,
        )
        settling?.cancel()
        settling = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 260L
            interpolator = android.view.animation.DecelerateInterpolator(1.6f)
            addUpdateListener { animator ->
                val fraction = animator.animatedFraction
                applyBounds(
                    AiFloatingBallBounds(
                        start.left + ((target.left - start.left) * fraction).roundToInt(),
                        start.top + ((target.top - start.top) * fraction).roundToInt(),
                        target.size,
                    ),
                )
                // 仅保存实际停靠点，打断拖动时沿用当前可见位置。
                if (fraction == 1f) state.updatePosition(position)
            }
            start()
        }
    }

    /**
     * 点按悬浮球打开妙手主界面查看结果或继续输入。
     *
     * @author Joker.X
     */
    private fun openApp() {
        val context = AppRuntimeContext.application
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        runCatching { context.startActivity(intent) }
    }
}

/**
 * 仅在内容可见时绘制，避免截图采集把悬浮球拍进画面。
 *
 * @param hidden 是否隐藏
 * @author Joker.X
 */
private fun Modifier.drawWithContentSafely(hidden: Boolean): Modifier =
    drawWithContent {
        if (!hidden) drawContent()
    }
