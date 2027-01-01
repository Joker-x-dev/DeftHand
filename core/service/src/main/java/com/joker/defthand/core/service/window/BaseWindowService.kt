package com.joker.defthand.core.service.window

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.joker.defthand.core.service.R
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.ShapeXSmall
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXSmall
import com.joker.defthand.core.ui.component.floating.FloatingDock
import com.joker.defthand.core.ui.component.floating.LocalFloatingWindowMotion
import com.joker.defthand.core.ui.component.floating.destination
import com.joker.defthand.core.ui.component.floating.tuckedWindowX
import com.joker.defthand.core.service.BaseService
import com.joker.defthand.core.service.startForegroundServiceNotification
import com.joker.defthand.core.service.useStopReceiver
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.designsystem.util.screen.ScreenMetrics
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import io.github.suqi8.coui.kmp.basic.Text
import com.joker.defthand.core.resource.R as CoreRes

/** 悬浮窗窗口与屏幕边缘的最小间距，单位 dp；可见内容边距由窗口内舞台统一留白。 */
private const val OVERLAY_MIN_MARGIN_DP = 0f

/** 悬浮窗位置持久化的去抖时长。 */
private const val POSITION_PERSIST_DEBOUNCE_MILLIS = 300L

/** 尺寸变化后位置收敛的去抖时长。 */
private const val RESIZE_DEBOUNCE_MILLIS = 100L

/** 默认位置的纵向槽位间距，多个悬浮窗首次出现时错开摆放。 */
private const val DEFAULT_POSITION_SLOT_STEP_DP = 56f

/** 悬浮窗进入动画时长。 */
private const val WINDOW_ENTER_DURATION_MILLIS = 260L

/** 悬浮窗退出动画时长，比进入略快，避免收起时拖沓。 */
private const val WINDOW_EXIT_DURATION_MILLIS = 180L

/** 非停靠悬浮窗进入动画的起始缩放比例。 */
private const val ENTER_SCALE = 0.78f

/** 停靠悬浮窗进入动画的起始纵向缩放比例。 */
private const val ENTER_SCALE_Y = 0.62f

/** 退出动画的结束缩放比例。 */
private const val EXIT_SCALE = 0.86f

/** 非停靠悬浮窗进入时的回弹强度，数值越大回弹越明显。 */
private const val ENTER_OVERSHOOT = 1.6f

/** 退场动画的兜底摘除延时余量，确保动画被中断时窗口仍会被移除。 */
private const val DETACH_TIMEOUT_SLACK_MILLIS = 120L

/**
 * 悬浮窗手势修饰符。
 *
 * 由 [BaseWindowService] 在内容组合前注入，内容可用它把某一区域声明为拖动把手；
 * 未注入时（如预览）为空修饰符，不响应手势。
 *
 * @author Joker.X
 */
val LocalWindowGesture = staticCompositionLocalOf<Modifier> { Modifier }

/**
 * 悬浮窗服务基类。
 *
 * 统一承载可拖动悬浮窗的公共能力：窗口参数与位置持久化、拖动/点击/长按触摸判定、
 * 屏幕尺寸变化后的位置收敛、内容临时隐藏与关闭标题栏；本应用在前台时自动隐藏，避免遮挡自身界面。
 *
 * 触摸统一由 `setOnTouchListener` 处理：按下记录起点并启动长按计时，移动超过触摸阈值进入拖动，
 * 抬起时未拖动且未超时则视为点击，避免 Compose 手势与拖动互相抢占。
 *
 * @param positionKey 悬浮窗位置持久化标识
 * @author Joker.X
 */
abstract class BaseWindowService(
    private val positionKey: String,
) : BaseService() {

    protected val lifecycleOwner = WindowLifecycleOwner()

    private val resizeFlow = MutableSharedFlow<Unit>()

    // Service 构造期尚未附加 Context，位置初始化必须推迟到 onCreate
    private lateinit var positionFlow: MutableStateFlow<List<Int>>

    private var rootView: ComposeView? = null

    /** 同一窗口同一时刻只允许一个位置动画。 */
    private var positionAnimator: ValueAnimator? = null

    /**
     * 窗口目标可见性。
     *
     * 为 null 表示尚未同步过，首次同步需要播放入场动画；非空后只在目标状态真正变化时切换，
     * 避免重复在前台状态流每次发射时重启动画。
     */
    private var windowVisible by mutableStateOf<Boolean?>(null)

    /** 当前舞台收起态声明的停靠策略。 */
    private var dockPolicy = FloatingDock.Free

    /** 面板展开前的完整停靠坐标，面板避让屏幕边界时不覆盖悬浮球位置。 */
    private var compactAnchor: Offset? = null

    /** 半隐藏前的坐标，避免把屏幕外的绘制位置写入偏好。 */
    private var tuckedOrigin: Int? = null

    /** 使用屏幕绝对坐标，消除窗口跟手移动造成的局部坐标变化。 */
    private val dragVelocity = VelocityTracker()

    /** 拖动时不应用尚未结束的静置动画。 */
    private var dragging = false

    /** 是否已进入销毁流程；为 true 时不再响应前台状态变化。 */
    private var detaching = false

    private var layoutParams: WindowManager.LayoutParams? = null

    /** 当前悬浮窗是否允许响应点击。 */
    open fun isViewClickEnabled(): Boolean = true

    /** 点击悬浮窗内容。 */
    open fun onClickView() = Unit

    /** 长按悬浮窗内容。 */
    open fun onLongClickView() = Unit

    /**
     * 悬浮窗是否需要获取输入焦点。
     *
     * 默认不获取焦点，避免遮挡下层交互；需要弹出输入法（如命名、搜索）的悬浮窗覆写为 true，
     * 此时窗口不再携带 `FLAG_NOT_FOCUSABLE`，可正常接收键盘输入。
     *
     * @return 需要焦点时为 true
     * @author Joker.X
     */
    open fun isWindowFocusable(): Boolean = false

    /**
     * 默认位置纵向槽位。
     *
     * 多个悬浮窗首次出现时若共用同一默认坐标会相互遮挡，子类通过不同槽位把默认位置纵向错开；
     * 用户拖动后的位置优先于默认值。
     *
     * @return 槽位序号，0 为最上方
     * @author Joker.X
     */
    open fun defaultPositionSlot(): Int = 0

    /**
     * 悬浮窗显示区域变化回调。
     *
     * 由基类在窗口尺寸或位置变化后调用，业务方可在此基础上追加自己的处理
     * （例如同步内容布局或联动其他窗口）。
     *
     * @param bounds 悬浮窗在屏幕上的显示区域
     * @author Joker.X
     */
    open fun onWindowBoundsChanged(bounds: Rect) = Unit

    /**
     * 是否由基类按窗口视图区域自动登记自家显示区域。
     *
     * 内容尺寸与窗口尺寸不一致（例如悬浮球与面板互为切换）时可返回 false，
     * 由子类按内容布局自行调用 [WindowBoundsRegistry.update]。
     *
     * @return 由基类自动登记时返回 true
     * @author Joker.X
     */
    protected open fun usesWindowBoundsReport(): Boolean = true

    /**
     * 是否停靠在屏幕底部。
     *
     * 底部停靠的悬浮窗铺满屏幕宽度、只占内容高度并固定在底部；位置不持久化、不响应拖动，
     * 且不覆盖屏幕其余区域，用于底部操作条这类固定位置的窗口。
     *
     * @return 底部停靠时返回 true
     * @author Joker.X
     */
    protected open fun isBottomDocked(): Boolean = false

    /**
     * 是否由子类自行管理窗口位置。
     *
     * 返回 true 时基类不参与拖动与越界收敛，位置完全由子类决定
     * （例如以「屏幕水平居中 + 用户偏移」定位的灵动岛）。
     *
     * @return 自行管理时为 true
     * @author Joker.X
     */
    protected open fun managesOwnPosition(): Boolean = false

    /**
     * 本应用在前台时是否隐藏窗口。
     *
     * 默认隐藏以避免遮挡本应用界面；需要在应用前台仍展示的窗口可覆盖
     * （例如存在待确认动作时的灵动岛）。
     *
     * @return 隐藏时为 true
     * @author Joker.X
     */
    protected open fun shouldHideWhenForeground(): Boolean = true

    /**
     * 显隐切换是否播放动画。
     *
     * 默认开启：非停靠窗口淡入并弹性回弹，底部停靠窗口淡入并纵向展开；退出时反向收起。
     * 动画只作用于内容视图的透明度与缩放，不改动窗口布局参数，因此不影响拖动、定位
     * 与越界收敛。需要瞬时显隐（例如截图前的隐藏）的子类可覆盖为 false。
     *
     * @return 播放动画时为 true
     * @author Joker.X
     */
    protected open fun isWindowTransitionAnimated(): Boolean = true

    /**
     * 非底部停靠悬浮窗的窗口重力。
     *
     * @return 重力标志
     * @author Joker.X
     */
    protected open fun windowGravity(): Int = Gravity.START or Gravity.TOP

    /**
     * 覆盖初始位置。
     *
     * @return 位置坐标（[x, y]），为空时使用持久化位置或默认位置
     * @author Joker.X
     */
    protected open fun overrideInitialPosition(): List<Int>? = null

    /**
     * 移动窗口到指定位置（像素）。
     *
     * @param x 横坐标
     * @param y 纵坐标
     * @author Joker.X
     */
    protected fun moveWindowTo(x: Int, y: Int) {
        val view = rootView ?: return
        val params = layoutParams ?: return
        params.x = x
        params.y = y
        runCatching { windowManager().updateViewLayout(view, params) }
        publishWindowBounds()
    }

    /** 前台通知渠道标识。 */
    protected abstract fun notificationChannelId(): String

    /** 前台通知标识。 */
    protected abstract fun notificationId(): Int

    /** 前台通知标题，同时作为通知渠道名称。 */
    protected abstract fun notificationTitle(): String

    /** 前台通知内容，为空时不展示。 */
    protected open fun notificationText(): String? = null

    /**
     * 创建通知渠道并以该通知挂载前台。
     *
     * 渠道名称与通知标题取同一文案，渠道说明与通知内容一致，子类只需提供渠道标识、
     * 通知标识与文案。
     *
     * @author Joker.X
     */
    private fun startForegroundNotification() {
        startForegroundServiceNotification(
            channelId = notificationChannelId(),
            title = notificationTitle(),
            text = notificationText(),
            notificationId = notificationId(),
        )
    }

    /**
     * 上报当前窗口显示区域。
     *
     * 窗口被隐藏时不登记，避免把不可见的旧区域继续当作自家界面。
     *
     * @author Joker.X
     */
    private fun publishWindowBounds() {
        val view = rootView ?: return
        if (view.visibility != View.VISIBLE) return
        if (view.width <= 0 || view.height <= 0) return
        val location = IntArray(2)
        runCatching { view.getLocationOnScreen(location) }
        val bounds = Rect(
            location[0],
            location[1],
            location[0] + view.width,
            location[1] + view.height,
        )
        if (usesWindowBoundsReport()) {
            WindowBoundsRegistry.update(positionKey, bounds)
        }
        onWindowBoundsChanged(bounds)
    }

    /** 窗口暂时隐藏时保留业务期望的蒙版强度。 */
    private var requestedDim = 0f

    /** 当前面板的最小化操作。 */
    private var dismissScrim: (() -> Unit)? = null

    /** 输入框是否需要与输入法交互。 */
    private var editing = false

    /**
     * 同步面板蒙版与收起操作。
     * @param amount 调暗比例
     * @param dismiss 蒙版点击回调
     */
    private fun setWindowDim(amount: Float, dismiss: (() -> Unit)?) {
        requestedDim = amount
        dismissScrim = dismiss
        updateWindowInteraction()
    }

    /** 仅在蒙版可见时启用触摸模态，收起时恢复下层应用交互。 */
    private fun updateWindowInteraction() {
        val view = rootView ?: return
        val params = layoutParams ?: return
        val dim = if (windowVisible == true && !detaching && !WindowRuntime.contentHiddenFlow.value) requestedDim else 0f
        val dimFlag = WindowManager.LayoutParams.FLAG_DIM_BEHIND
        val noFocus = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        val passThrough = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        val aboveIme = WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
        // 不可获焦的窗口会隐式穿透外部触摸。展开时独立控制输入法层级。
        var flags = params.flags and (dimFlag or noFocus or passThrough or aboveIme).inv()
        if (dim > 0f) {
            flags = flags or dimFlag
            if (!editing) flags = flags or aboveIme
        } else {
            flags = flags or passThrough
            if (!editing) flags = flags or noFocus
        }
        if (params.flags == flags && (dim == 0f || params.dimAmount == dim)) return
        params.flags = flags
        params.dimAmount = dim
        runCatching { windowManager().updateViewLayout(view, params) }
            .onFailure { AppLogger.d("更新悬浮窗交互状态失败", it) }
    }

    /**
     * 识别窗口外的单击，忽略滑动、多指和取消事件。
     * @param view 管理面板的根视图
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun bindScrimTouch(view: View) {
        val slop = ViewConfiguration.get(view.context).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var tracking = false
        var moved = false
        view.setOnTouchListener { _, event ->
            if (dockPolicy != FloatingDock.Free) {
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    positionAnimator?.cancel()
                    dragVelocity.resetTracking()
                }
                dragVelocity.addPosition(event.eventTime, Offset(event.rawX, event.rawY))
            }
            val outside = event.x < 0 || event.y < 0 || event.x >= view.width || event.y >= view.height
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                tracking = outside && dismissScrim != null && windowVisible == true && !WindowRuntime.contentHiddenFlow.value
                downX = event.rawX
                downY = event.rawY
                moved = false
            }
            if (!tracking) return@setOnTouchListener false
            if (event.pointerCount > 1 || kotlin.math.hypot(event.rawX - downX, event.rawY - downY) > slop) moved = true
            when (event.actionMasked) {
                MotionEvent.ACTION_CANCEL -> tracking = false
                MotionEvent.ACTION_UP -> {
                    tracking = false
                    if (outside && !moved && windowVisible == true && !WindowRuntime.contentHiddenFlow.value) {
                        dismissScrim?.invoke()
                    }
                }
            }
            true
        }
    }

    /**
     * 切换输入法交互状态。
     * @param focusable 是否正在编辑
     */
    protected fun setWindowFocusable(focusable: Boolean) {
        editing = focusable
        updateWindowInteraction()
    }

    /** 悬浮窗内容。 */
    @Composable
    abstract fun ComposeContent()

    /**
     * 悬浮窗关闭标题栏。
     *
     * @param title 标题文本
     * @param onMinimizeRequest 最小化回调，为空时不展示最小化按钮
     * @author Joker.X
     */
    @Composable
    protected fun ClosableTitle(
        title: String,
        onMinimizeRequest: (() -> Unit)? = null,
    ) {
        // 标题行作为拖动把手，最小化与关闭按钮仍优先响应各自点击。
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(LocalWindowGesture.current),
        ) {
            CommonIcon(
                painter = painterResource(R.drawable.service_ic_tabler_arrows_move),
                contentDescription = null,
                size = 16.dp,
                tint = AppColors.onSurfaceSecondary,
            )
            Text(
                text = title,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = SpaceHorizontalXSmall),
                style = AppTextStyles.footnote2,
                color = AppColors.onSurface,
            )
            if (onMinimizeRequest != null) {
                CommonIcon(
                    painter = painterResource(CoreRes.drawable.ic_tabler_chevron_down),
                    contentDescription = stringResource(R.string.service_rule_overlay_minimize),
                    modifier = Modifier
                        .clip(ShapeXSmall)
                        .clickable(onClick = onMinimizeRequest)
                        .size(18.dp),
                    tint = AppColors.onSurfaceSecondary,
                )
            }
            CommonIcon(
                painter = painterResource(CoreRes.drawable.ic_tabler_x),
                contentDescription = stringResource(R.string.service_rule_overlay_close),
                modifier = Modifier
                    .clip(ShapeXSmall)
                    .clickable { stopSelf() }
                    .size(18.dp),
                tint = AppColors.onSurfaceSecondary,
            )
        }
    }

    init {
        useStopReceiver()
        onCreated {
            positionFlow = MutableStateFlow(loadPosition())
            WindowRuntime.onAlive()
            onDestroyed {
                detachView()
                layoutParams = null
                lifecycleOwner.onDestroy()
                WindowBoundsRegistry.clear(positionKey)
                WindowRuntime.onDead()
            }
            startForegroundNotification()
            // 前台状态由进程级状态统一维护，后台创建的服务也能立即读到正确值
            serviceScope.launch {
                WindowRuntime.appForegroundFlow.collect {
                    applyForegroundVisibility()
                }
            }
            serviceScope.launch {
                positionFlow.drop(1).debounce(POSITION_PERSIST_DEBOUNCE_MILLIS).collect { position ->
                    WindowPositionStore.write(positionKey, position[0], position[1])
                }
            }
            serviceScope.launch {
                WindowRuntime.contentHiddenFlow.collect { updateWindowInteraction() }
            }
            serviceScope.launch {
                resizeFlow.debounce(RESIZE_DEBOUNCE_MILLIS).collect { clampIntoScreen() }
            }
            attachView()
        }
    }

    /**
     * 服务被系统回收后按后台常驻开关决定是否重启。
     *
     * @param intent 启动意图
     * @param flags 启动标志
     * @param startId 启动标识
     * @return 粘性或非粘性启动结果
     * @author Joker.X
     */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // 系统每次以 startForegroundService 拉起都要求在时限内进入前台，重复挂载是幂等的，
        // 补一次可覆盖「服务已存在、仅回调 onStartCommand」的场景。
        if (startupFailed) return START_NOT_STICKY
        try {
            startForegroundNotification()
        } catch (error: RuntimeException) {
            if (!handleStartupFailure(error)) throw error
            return START_NOT_STICKY
        }
        return serviceRestartMode()
    }

    /**
     * 屏幕方向或尺寸变化后触发位置收敛。
     *
     * @param newConfig 新配置
     * @author Joker.X
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        restoreDockPosition()
        serviceScope.launch { resizeFlow.emit(Unit) }
    }

    /**
     * 读取持久化位置，未记录时使用左上角默认位置。
     *
     * @return 位置坐标
     * @author Joker.X
     */
    private fun loadPosition(): List<Int> =
        overrideInitialPosition() ?: WindowPositionStore.read(positionKey) ?: defaultPosition()

    /**
     * 计算默认位置。
     *
     * @return 位置坐标
     * @author Joker.X
     */
    private fun defaultPosition(): List<Int> {
        val slot = defaultPositionSlot().coerceAtLeast(0)
        val step = (DEFAULT_POSITION_SLOT_STEP_DP * resources.displayMetrics.density).toInt()
        return listOf(minMargin(), minMargin() + statusBarHeight() + slot * step)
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
     * 悬浮窗与屏幕边缘的最小间距。
     *
     * @return 间距像素值
     * @author Joker.X
     */
    private fun minMargin(): Int =
        (OVERLAY_MIN_MARGIN_DP * resources.displayMetrics.density).toInt()

    /**
     * 读取状态栏高度。
     *
     * @return 状态栏高度像素值，读取失败时返回 0
     * @author Joker.X
     */
    @SuppressLint("DiscouragedApi", "InternalInsetResource")
    private fun statusBarHeight(): Int {
        val resId = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resId > 0) resources.getDimensionPixelSize(resId) else 0
    }

    /**
     * 添加悬浮窗视图并注入 Compose 手势。
     *
     * @author Joker.X
     */
    private fun attachView() {
        // 需要输入法的悬浮窗不携带不可获焦标志，否则键盘无法弹出
        editing = isWindowFocusable()
        val focusFlag = if (editing) 0 else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        val docked = isBottomDocked()
        val params = WindowManager.LayoutParams(
            if (docked) WindowManager.LayoutParams.MATCH_PARENT else WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            focusFlag or
                // 非模态：窗口范围之外的触摸（含无障碍注入的手势）继续交给下层应用，
                // 避免窗口把用户点击与 AI 点击一并吞掉。
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            // 不设置 windowAnimations：进入/退出动画由内容视图的 alpha 与缩放承担，
            // 再叠加系统对话框动画会变成双重动画。
            // 底部停靠窗口只占内容高度并贴底，内容自行水平居中；
            // 窗口不覆盖屏幕其余区域，下层应用可正常接收触摸与注入手势。
            gravity = if (docked) {
                Gravity.BOTTOM or Gravity.START
            } else {
                windowGravity()
            }
            x = if (docked) 0 else positionFlow.value[0]
            y = if (docked) 0 else positionFlow.value[1]
            // 浮层不受系统栏与刘海安全区约束，否则内容到不了屏幕边缘、居中也会偏移。
            allowBeyondSafeArea()
        }
        layoutParams = params

        lifecycleOwner.onCreate()
        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setContent {
                // 拖动、点击与长按统一在 Compose 内处理，避免视图层触摸监听吞掉内容自身的点击。
                val gestureModifier = Modifier
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = {
                                positionAnimator?.cancel()
                                restoreDockPosition()
                                compactAnchor = null
                                dragging = true
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                moveWindowBy(dragAmount.x, dragAmount.y)
                            },
                            onDragEnd = { settleWindow() },
                            onDragCancel = { settleWindow(cancelled = true) },
                        )
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { if (isViewClickEnabled()) onClickView() },
                            onLongPress = { onLongClickView() },
                        )
                    }
                val dimWindow = androidx.compose.runtime.remember { ::setWindowDim }
                val motion = androidx.compose.runtime.remember { ::applyWindowMotion }
                CompositionLocalProvider(
                    LocalFloatingWindowMotion provides motion.takeIf { windowVisible == true },
                    LocalWindowGesture provides gestureModifier,
                    LocalWindowDim provides dimWindow,
                ) {
                    AppTheme {
                        val contentHidden by WindowRuntime.contentHiddenFlow.collectAsState()
                        Box(
                            modifier = Modifier.drawWithContent {
                                if (!contentHidden) drawContent()
                            },
                        ) {
                            ComposeContent()
                        }
                    }
                }
            }
        }
        bindScrimTouch(view)
        view.viewTreeObserver.addOnGlobalLayoutListener {
            serviceScope.launch { resizeFlow.emit(Unit) }
            publishWindowBounds()
        }

        // 挂载前先按当前前台状态定初值：窗口默认是可见的，若只靠前台状态流回调去隐藏，
        // 本应用在前台启动服务时窗口会先被绘制一帧以上再隐藏，表现为「闪一下」。
        // 需要展示时同时预置进入动画的起始帧，避免窗口先以终态出现一帧。
        val initialVisible = !shouldHideNow()
        view.visibility = if (initialVisible) View.VISIBLE else View.GONE
        if (initialVisible && isWindowTransitionAnimated()) {
            prepareEnterFrame(view)
        }
        runCatching {
            windowManager().addView(view, params)
        }.onFailure {
            AppLogger.d("添加悬浮窗失败", it)
            if (it !is RuntimeException || !handleStartupFailure(it)) stopSelf()
            return
        }
        rootView = view
        // 前台状态流的收集与挂载是两条独立时序，收集可能早于 rootView 赋值而落空，
        // 挂载后再按最新状态校准一次，避免窗口停留在错误可见性上。
        applyForegroundVisibility()
    }

    /**
     * 移除窗口；开启显隐动画时先播完退出动画再摘除。
     *
     * 退场动画期间必须保证窗口最终被移除：动画结束回调可能因视图被系统先行摘除而不再触发，
     * 因此同时挂一个主线程兜底任务，两处共用同一个幂等移除逻辑，避免残留不可交互的悬浮窗。
     *
     * @author Joker.X
     */
    private fun detachView() {
        setWindowDim(0f, null)
        positionAnimator?.cancel()
        positionAnimator = null
        val view = rootView ?: return
        // 立即置空：销毁流程中后续的前台状态回调与尺寸变化不再操作这个窗口。
        rootView = null
        detaching = true
        var removed = false
        val finish = {
            if (!removed) {
                removed = true
                runCatching { windowManager().removeView(view) }
            }
        }
        // 已不可见或未挂载时没有可播的退场动画，直接摘除。
        if (!isWindowTransitionAnimated() ||
            !view.isAttachedToWindow ||
            view.visibility != View.VISIBLE
        ) {
            view.animate().cancel()
            finish()
            return
        }
        // 退场动画期间窗口仍在屏幕上，先置为不接收触摸，避免正在收起的窗口吞掉这段时间内的点击。
        layoutParams?.let { params ->
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            runCatching { windowManager().updateViewLayout(view, params) }
        }
        view.animate()
            .alpha(0f)
            .scaleX(if (isBottomDocked()) 1f else EXIT_SCALE)
            .scaleY(EXIT_SCALE)
            .setDuration(WINDOW_EXIT_DURATION_MILLIS)
            .setInterpolator(AccelerateInterpolator())
            .withEndAction(finish)
            .start()
        mainHandler.postDelayed(finish, WINDOW_EXIT_DURATION_MILLIS + DETACH_TIMEOUT_SLACK_MILLIS)
    }

    /** 主线程 Handler，用于退场动画超时兜底。 */
    private val mainHandler = Handler(Looper.getMainLooper())

    /**
     * 按当前前台状态应用窗口显隐（带进入/退出动画）。
     *
     * 建窗前与挂载后各调用一次，保证窗口从挂载的第一帧起就是正确的可见性。
     * 状态未变化时直接返回，不会重复播放动画。
     *
     * @author Joker.X
     */
    protected fun applyForegroundVisibility() {
        if (detaching) return
        val view = rootView ?: return
        val visible = !shouldHideNow()
        if (windowVisible == visible) return
        val firstSync = windowVisible == null
        windowVisible = visible
        if (!visible) restoreDockPosition()
        updateWindowInteraction()
        view.animate().cancel()
        // 首次同步且应隐藏时不必播动画，直接以隐藏态挂载。
        if (!isWindowTransitionAnimated() || (firstSync && !visible)) {
            settleWindowVisibility(view, visible)
            return
        }
        if (visible) {
            view.visibility = View.VISIBLE
            // 起始帧在挂载前已设过，这里再兜底一次，保证动画从同一帧开始。
            prepareEnterFrame(view)
            view.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(WINDOW_ENTER_DURATION_MILLIS)
                .setInterpolator(
                    if (isBottomDocked()) {
                        DecelerateInterpolator()
                    } else {
                        // 弹性回弹，让悬浮球/按键有「冒出来」的手感。
                        OvershootInterpolator(ENTER_OVERSHOOT)
                    },
                )
                .start()
        } else {
            view.animate()
                .alpha(0f)
                .scaleX(if (isBottomDocked()) 1f else EXIT_SCALE)
                .scaleY(EXIT_SCALE)
                .setDuration(WINDOW_EXIT_DURATION_MILLIS)
                .setInterpolator(AccelerateInterpolator())
                .withEndAction { settleWindowVisibility(view, false) }
                .start()
        }
    }

    /**
     * 结束显隐切换：落到终态并同步自家区域登记。
     *
     * @param view 窗口内容视图
     * @param visible 是否可见
     * @author Joker.X
     */
    private fun settleWindowVisibility(view: View, visible: Boolean) {
        resetWindowVisual(view)
        if (visible) {
            view.visibility = View.VISIBLE
            publishWindowBounds()
        } else {
            view.visibility = View.GONE
            // 窗口被隐藏，其区域不再计入自家界面
            WindowBoundsRegistry.clear(positionKey)
        }
    }

    /**
     * 把窗口内容置为进入动画的起始帧。
     *
     * 挂载前调用可避免窗口先以终态绘制一帧；停靠窗口只纵向展开，非停靠窗口等比缩放。
     *
     * @param view 窗口内容视图
     * @author Joker.X
     */
    private fun prepareEnterFrame(view: View) {
        view.alpha = 0f
        if (isBottomDocked()) {
            view.scaleX = 1f
            view.scaleY = ENTER_SCALE_Y
        } else {
            view.scaleX = ENTER_SCALE
            view.scaleY = ENTER_SCALE
        }
        // 不显式设置缩放锚点：View 默认以自身中心为锚点，挂载前尺寸尚为 0，
        // 此时若按当前尺寸算锚点会把缩放钉在左上角，出现「从角落长出来」的观感。
    }

    /**
     * 复位窗口视觉属性，供下次显隐使用。
     *
     * @param view 窗口内容视图
     * @author Joker.X
     */
    private fun resetWindowVisual(view: View) {
        view.alpha = 1f
        view.scaleX = 1f
        view.scaleY = 1f
    }

    /**
     * 按当前前台状态判断窗口是否应隐藏。
     *
     * 前台隐藏可由子类覆盖（如存在待确认时仍需展示灵动岛）。
     *
     * @return 应隐藏时为 true
     * @author Joker.X
     */
    private fun shouldHideNow(): Boolean =
        WindowRuntime.appForegroundFlow.value && shouldHideWhenForeground()

    /**
     * 按手势位移移动悬浮窗。
     *
     * 位置变化写入 [positionFlow]，由订阅方去抖后持久化；坐标始终收敛在屏幕可视区域内。
     *
     * @param dx 横向位移
     * @param dy 纵向位移
     * @author Joker.X
     */
    private fun moveWindowBy(dx: Float, dy: Float) {
        // 底部停靠或自行管理位置的窗口不响应拖动。
        if (isBottomDocked() || managesOwnPosition()) return
        val view = rootView ?: return
        val params = layoutParams ?: return
        val margin = minMargin()
        val screenWidth = ScreenMetrics.getScreenWidth()
        val screenHeight = ScreenMetrics.getScreenHeight()
        params.x = (params.x + dx.toInt()).coerceIn(
            margin,
            (screenWidth - view.width - margin).coerceAtLeast(margin),
        )
        params.y = (params.y + dy.toInt()).coerceIn(
            margin,
            (screenHeight - view.height - margin).coerceAtLeast(margin),
        )
        positionFlow.value = listOf(params.x, params.y)
        runCatching { windowManager().updateViewLayout(view, params) }
        publishWindowBounds()
    }

    /**
     * 同步舞台动作。半隐藏只改变系统窗口的实际位置，触摸区随可见内容移动。
     * @param dock 当前形态的停靠模式
     * @param progress 半隐藏动画进度
     */
    private fun applyWindowMotion(dock: FloatingDock, progress: Float) {
        if (dockPolicy != dock) {
            if (dock == FloatingDock.Free) {
                // 面板扩大前记录锚点，半隐藏状态取完全可见时的位置。
                layoutParams?.let { params ->
                    compactAnchor = Offset((tuckedOrigin ?: params.x).toFloat(), params.y.toFloat())
                }
            } else {
                // 收起后的系统窗口宽高由下一轮布局确定。
                serviceScope.launch { resizeFlow.emit(Unit) }
            }
            dockPolicy = dock
        }
        if (dragging || detaching || windowVisible != true) return
        if (progress == 0f || dock == FloatingDock.Free) {
            restoreDockPosition()
            return
        }
        val view = rootView ?: return
        val params = layoutParams ?: return
        val origin = tuckedOrigin ?: params.x
        val x = tuckedWindowX(origin, view.width, ScreenMetrics.getScreenWidth(), minMargin(), progress)
        if (x != params.x) {
            tuckedOrigin = origin
            moveWindowTo(x, params.y)
        }
    }

    /** 拖动、展开或屏幕变化时清除半隐藏偏移。 */
    private fun restoreDockPosition() {
        val origin = tuckedOrigin ?: return
        tuckedOrigin = null
        layoutParams?.let { moveWindowTo(origin, it.y) }
    }

    /**
     * 按松手速度计算停靠位置，手势取消时忽略惯性。
     * @param cancelled 是否由手势中断触发
     */
    private fun settleWindow(cancelled: Boolean = false) {
        dragging = false
        val velocity = if (cancelled || dockPolicy != FloatingDock.Inertia) Offset.Zero else {
            val release = dragVelocity.calculateVelocity()
            Offset(release.x, release.y)
        }
        clampIntoScreen(dockPolicy, velocity)
    }

    /**
     * 在扣除屏幕边距的区域内计算落点，窗口尺寸变化时仅修正越界。
     * @param dock 停靠策略
     * @param velocity 松手速度，单位为像素每秒
     */
    private fun clampIntoScreen(dock: FloatingDock = FloatingDock.Free, velocity: Offset = Offset.Zero) {
        if (isBottomDocked() || managesOwnPosition() || dragging || tuckedOrigin != null) return
        val view = rootView ?: return
        val params = layoutParams ?: return
        if (view.width <= 0 || view.height <= 0) return
        val margin = minMargin()
        val limit = Offset(
            (ScreenMetrics.getScreenWidth() - view.width - 2 * margin).coerceAtLeast(0).toFloat(),
            (ScreenMetrics.getScreenHeight() - view.height - 2 * margin).coerceAtLeast(0).toFloat(),
        )
        val anchor = compactAnchor.takeIf { dockPolicy != FloatingDock.Free }
        if (anchor != null) compactAnchor = null
        val origin = if (anchor != null) anchor - Offset(margin.toFloat(), margin.toFloat())
        else Offset((params.x - margin).toFloat(), (params.y - margin).toFloat())
        val target = dock.destination(origin, velocity, limit)
        val x = margin + target.x.toInt()
        val y = margin + target.y.toInt()
        if (x == params.x && y == params.y) return
        positionAnimator?.cancel()
        val startX = params.x
        val startY = params.y
        positionAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 260L
            interpolator = android.view.animation.DecelerateInterpolator(1.6f)
            addUpdateListener { animator ->
                val fraction = animator.animatedValue as Float
                params.x = (startX + (x - startX) * fraction).toInt()
                params.y = (startY + (y - startY) * fraction).toInt()
                runCatching { windowManager().updateViewLayout(view, params) }
                publishWindowBounds()
                if (fraction == 1f && compactAnchor == null) positionFlow.value = listOf(x, y)
            }
            start()
        }
    }
}
