package com.joker.defthand.feature.rule.impl.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityService.GestureResultCallback
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import com.joker.defthand.feature.rule.api.state.RuleSubscriptionState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.view.Display
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.joker.defthand.core.accessibility.A11yChannelHost
import com.joker.defthand.core.accessibility.A11yGesturePerformer
import com.joker.defthand.core.accessibility.A11yHost
import com.joker.defthand.core.accessibility.A11yPresence
import com.joker.defthand.core.accessibility.A11yRuntime
import com.joker.defthand.core.accessibility.A11yServiceController
import com.joker.defthand.core.accessibility.A11ySnapshotSourceRegistry
import com.joker.defthand.feature.rule.impl.runtime.engine.A11yCommonImpl
import com.joker.defthand.feature.rule.impl.runtime.engine.A11yRuleEngine
import com.joker.defthand.feature.rule.impl.runtime.engine.currentAppUseA11y
import com.joker.defthand.feature.rule.api.snapshot.NodeSnapshot
import com.joker.defthand.feature.rule.api.snapshot.expandNodeSnapshot
import com.joker.defthand.core.accessibility.A11yChannel
import com.joker.defthand.core.foundation.util.log.AppLogger
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import com.joker.defthand.core.accessibility.NodeTreeEntry
import com.joker.defthand.core.accessibility.expandActiveWindowTree
import com.joker.defthand.feature.rule.api.snapshot.NodeSnapshotJson

/**
 * 无障碍规则服务。
 *
 * 作为无障碍通道的入口，把系统事件转发给规则引擎，并提供活跃窗口、窗口列表与截图能力。
 * 规则关闭时保留按需窗口与节点能力，不订阅输入过程中的窗口事件。
 *
 * @author Joker.X
 */
@SuppressLint("AccessibilityPolicy")
class RuleAccessibilityService : AccessibilityService(), A11yCommonImpl, A11yHost {

    override val scope = MainScope()

    override val mode = A11yChannel.A11yMode

    /** 无障碍服务上下文，用于从系统设置返回应用。 */
    override val hostContext: Context
        get() = this

    override val windowNodeInfo: AccessibilityNodeInfo?
        get() = rootInActiveWindow

    override val windowInfos: List<AccessibilityWindowInfo>
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Android 11 起按显示分组读取窗口，部分厂商的旧版 windows 列表会返回空
            val displays = windowsOnAllDisplays
            buildList {
                for (index in 0 until displays.size()) {
                    addAll(displays.valueAt(index))
                }
            }
        } else {
            @Suppress("DEPRECATION")
            windows
        }

    override val ruleEngine by lazy { A11yRuleEngine(this) }

    /** 注册到运行时的系统手势代理，同一连接内复用同一实例。 */
    private val serviceGesturePerformer: A11yGesturePerformer by lazy { GesturePerformer() }

    /** 当前连接的系统事件配置观察任务，重连时替换。 */
    private var eventSubscription: Job? = null

    /** 辅助通道状态观察任务，重连时替换。 */
    private var assistSubscription: Job? = null

    /** 当前通道与手势执行者是否由辅助模式绑定。 */
    private var assistBound = false

    /** 本连接实际需要的事件，用于过滤掩码切换前已在途的回调。 */
    private var requestedEventTypes = 0

    /** 按规则与日志需求更新系统订阅，仅修改事件掩码，保留窗口、截图和手势能力。 */
    private fun observeEventSubscription() {
        eventSubscription?.cancel()
        val hasRules = RuleSubscriptionState.ruleSummaryFlow.map { summary ->
            summary.globalRules.isNotEmpty() || summary.appIdToRules.values.any { it.isNotEmpty() }
        }.distinctUntilChanged()
        // 配对引导期间仅订阅窗口事件，保证窗口列表与节点根刷新，同时避免输入法事件洪泛
        val assistEvents = RuleServiceEventPolicy.WINDOW_EVENTS
        eventSubscription = combine(RuleSettingsState.storeFlow, hasRules, A11yRuntime.assistActive) { settings, rules, assist ->
            if (assist) assistEvents else RuleServiceEventPolicy.eventTypes(settings, rules)
        }.distinctUntilChanged().onEach { eventTypes ->
            requestedEventTypes = eventTypes
            val info = serviceInfo
            if (info != null && info.eventTypes != eventTypes) {
                info.eventTypes = eventTypes
                serviceInfo = info
            }
        }.launchIn(scope)
    }

    override fun onInterrupt() = Unit


    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || instance !== this) return
        // 先向运行时分发事件，配对码读取等辅助能力不依赖规则事件掩码
        A11yRuntime.onAccessibilityEvent(event)
        if (event.eventType and requestedEventTypes == 0) return
        ruleEngine.onA11yEvent(event)
    }


    /** 创建时间用于区分同一进程内的服务实例。 */
    private val startTime = System.currentTimeMillis()

    /** 记录系统创建服务的时刻，区分尚未连接就被解绑的实例。 */
    override fun onCreate() {
        super.onCreate()
        AppLogger.d("无障碍服务已创建", startTime)
    }

    override var justStarted: Boolean = true
        get() {
            if (field) {
                field = System.currentTimeMillis() - startTime < 3_000
            }
            return field
        }

    /**
     * 关闭无障碍服务。
     *
     * 局部关闭仅表示让出执行通道，不注销系统无障碍服务；只有用户主动停用才调用系统停用。
     *
     * @param temp 是否为局部关闭
     * @author Joker.X
     */
    override fun shutdown(temp: Boolean) {
        if (temp) return
        disableSelf()
    }

    override suspend fun screenshot(): Bitmap? = suspendCancellableCoroutine { continuation ->
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                application.mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onFailure(errorCode: Int) {
                        if (continuation.isActive) continuation.resume(null)
                    }

                    override fun onSuccess(screenshot: ScreenshotResult) {
                        try {
                            if (continuation.isActive) {
                                continuation.resume(
                                    Bitmap.wrapHardwareBuffer(
                                        screenshot.hardwareBuffer,
                                        screenshot.colorSpace,
                                    )
                                )
                            }
                        } finally {
                            screenshot.hardwareBuffer.close()
                        }
                    }
                },
            )
        } else {
            continuation.resume(null)
        }
    }

    /** 仅允许存活实例接收系统连接，避免迟到的回调重新注册已销毁的宿主。 */
    override fun onServiceConnected() {
        super.onServiceConnected()
        if (!scope.isActive) return
        // 重叠连接期间，旧实例持有的订阅和通道不能覆盖新连接。
        instance?.takeIf { it !== this }?.releaseConnection()
        observeEventSubscription()
        instance = this
        // 覆盖层窗口只由无障碍服务承载，且与当前应用走哪条执行通道无关，
        // 因此先注册窗口宿主再广播运行态，订阅方收到连接状态时即可直接建窗。
        A11yRuntime.bindWindowHost(this)
        // 向数据层开放节点树能力，快照采集不再直接依赖本服务单例。
        A11ySnapshotSourceRegistry.register(this)
        // 记录用户希望无障碍保持开启，供应用启动时自动恢复。
        A11yServiceController.markUserEnabled(true)
        updateRunning(true)
        AppLogger.d("无障碍服务已连接", startTime)
        // 后台被系统重新绑定时不提示，避免每次拉起都弹 toast。
        if (currentAppUseA11y) activateSystemChannel()
        observeAssistChannel()
    }

    /**
     * 将当前服务注册为生效的系统无障碍通道。
     *
     * 服务已连接时切换执行通道、或在自动化模式下切回无障碍模式，都需要重新绑定运行时通道。
     *
     * @author Joker.X
     */
    fun activateSystemChannel() {
        // 后台恢复请求与系统解绑回调在主线程串行处理，执行时复核宿主身份。
        scope.launch(Dispatchers.Main.immediate) {
            if (instance !== this@RuleAccessibilityService) return@launch
            A11yRuntime.bindSystemChannel(this@RuleAccessibilityService)
            A11yRuntime.bindGesturePerformer(serviceGesturePerformer)
            A11yRuntime.onChannelConnected(this@RuleAccessibilityService)
        }
    }

    /**
     * 观察辅助通道状态。
     *
     * 配对引导期间临时绑定系统通道与手势执行者，不参与通道切换；
     * 结束后若规则未使用无障碍则释放绑定。
     *
     * @author Joker.X
     */
    private fun observeAssistChannel() {
        assistSubscription?.cancel()
        assistSubscription = A11yRuntime.assistActive.onEach { active ->
            if (active) {
                A11yRuntime.bindSystemChannel(this)
                A11yRuntime.bindGesturePerformer(serviceGesturePerformer)
                assistBound = true
            } else if (assistBound) {
                assistBound = false
                if (!currentAppUseA11y) A11yRuntime.releaseSystemChannel(this)
            }
        }.launchIn(scope)
    }

    /**
     * 展开当前活动窗口的节点树。
     *
     * @return 按层级展开的节点条目
     * @author Joker.X
     */
    override fun snapshotNodeTree(): List<NodeTreeEntry> = expandActiveWindowTree()

    override fun snapshotNodeSnapshotJson(): String? {
        val root = rootInActiveWindow ?: return null
        return NodeSnapshotJson.encode(expandNodeSnapshot(root))
    }

    /**
     * 添加无障碍覆盖层窗口。
     *
     * 使用 `TYPE_ACCESSIBILITY_OVERLAY`，层级**高于系统状态栏**，可绘制在状态栏之上并接收触摸；
     * 普通应用浮层（`TYPE_APPLICATION_OVERLAY`）做不到这一点。仅无障碍服务可添加该类型窗口。
     *
     * @param view 窗口内容视图
     * @param params 窗口参数（type 必须为 TYPE_ACCESSIBILITY_OVERLAY）
     * @return 添加成功时为 true
     * @author Joker.X
     */
    override val context: Context get() = this

    override val running: StateFlow<Boolean> get() = isRunning

    override fun addWindow(view: View, params: WindowManager.LayoutParams): Boolean =
        runCatching { overlayWindowManager?.addView(view, params) }.isSuccess

    /**
     * 更新无障碍覆盖层窗口布局。
     *
     * @param view 窗口内容视图
     * @param params 窗口参数
     * @author Joker.X
     */
    override fun updateWindow(view: View, params: WindowManager.LayoutParams) {
        runCatching { overlayWindowManager?.updateViewLayout(view, params) }
    }

    /**
     * 移除无障碍覆盖层窗口。
     *
     * @param view 窗口内容视图
     * @author Joker.X
     */
    override fun removeWindow(view: View) {
        runCatching { overlayWindowManager?.removeView(view) }
    }

    /** 覆盖层窗口管理器。 */
    private val overlayWindowManager: WindowManager?
        get() = getSystemService(Context.WINDOW_SERVICE) as? WindowManager

    /**
     * 系统无障碍手势代理。
     *
     * AccessibilityService 的手势与全局动作方法为 final，无法由本类直接实现接口，
     * 因此以代理对象注册到运行时，并携带宿主身份供解绑时判定归属。
     *
     * @author Joker.X
     */
    private inner class GesturePerformer : A11yGesturePerformer {

        override val host: A11yChannelHost get() = this@RuleAccessibilityService

        override fun performGlobalAction(action: Int): Boolean =
            this@RuleAccessibilityService.performGlobalAction(action)

        override fun dispatchGesture(gesture: GestureDescription): Boolean =
            this@RuleAccessibilityService.dispatchGesture(gesture, null, null)

        override fun dispatchGesture(
            gesture: GestureDescription,
            callback: GestureResultCallback?,
        ): Boolean = this@RuleAccessibilityService.dispatchGesture(gesture, callback, null)
    }

    /** 按实例释放订阅与运行时注册，避免旧实例销毁时清空新连接。 */
    private fun releaseConnection() {
        eventSubscription?.cancel()
        eventSubscription = null
        assistSubscription?.cancel()
        assistSubscription = null
        assistBound = false
        requestedEventTypes = 0
        A11yRuntime.detachHost(this)
        if (instance === this) {
            instance = null
            updateRunning(false)
        }
    }

    /**
     * 系统解绑时释放连接，保留服务作用域供同一实例再次绑定。
     * @param intent 系统绑定请求
     * @return 父类指定的重新绑定策略
     */
    override fun onUnbind(intent: Intent): Boolean {
        AppLogger.d("无障碍服务已解绑", startTime)
        // 系统列表移除组件时清除恢复意图，保留仍登记但连接中断的服务。
        if (instance === this && !A11yServiceController.isServiceEnabled()) {
            A11yServiceController.markUserEnabled(false)
        }
        releaseConnection()
        return super.onUnbind(intent)
    }

    /** 终止服务作用域并清理未收到解绑回调的连接。 */
    override fun onDestroy() {
        scope.cancel()
        releaseConnection()
        AppLogger.d("无障碍服务已销毁", startTime)
        super.onDestroy()
    }

    companion object {
        private val runningFlow = MutableStateFlow(false)

        /** 无障碍服务实例是否已连接。 */
        val isRunning: StateFlow<Boolean>
            get() = runningFlow

        /** 当前服务实例。 */
        @Volatile
        var instance: RuleAccessibilityService? = null
            private set

        /**
         * 更新服务连接状态。
         *
         * @param running 是否已连接
         * @author Joker.X
         */
        private fun updateRunning(running: Boolean) {
            runningFlow.value = running
            // 同步到通用运行态，供不依赖具体服务实现的模块读取
            A11yPresence.update(running)
        }
    }
}
