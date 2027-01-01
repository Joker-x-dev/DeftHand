package com.joker.defthand.core.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Path
import android.os.Build
import android.view.Display
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import kotlinx.atomicfu.atomic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * 无障碍通道运行时。
 *
 * 无障碍服务与特权自动化服务可能短暂共存，本对象负责在两者之间选择当前生效的通道，
 * 并在新通道稳定后关闭旧通道，避免节点读取被两个通道同时占用。
 *
 * @author Joker.X
 */
object A11yRuntime {

    /** 特权自动化通道实例，由特权层在连接成功时写入、断开时置空。 */
    private val automationChannel = MutableStateFlow<A11yChannelHost?>(null)

    /** 系统无障碍服务实例，由服务在连接时注册。 */
    private val systemChannel = MutableStateFlow<A11yChannelHost?>(null)

    /** 手势执行者，由当前生效的通道在连接时注册。 */
    @Volatile
    private var gesturePerformer: A11yGesturePerformer? = null

    /** 无障碍窗口宿主，未连接时为 null。 */
    var windowHost: A11yWindowHost? = null

    /** 无障碍事件流，仅在存在订阅者时复制事件。 */
    private val displayEvents = MutableSharedFlow<A11yDisplayEvent>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** 辅助通道激活状态，系统无障碍服务据此在未启用规则时临时绑定通道。 */
    private val _assistActive = MutableStateFlow(false)

    /** 辅助通道激活状态，供系统无障碍服务订阅。 */
    val assistActive: StateFlow<Boolean> = _assistActive.asStateFlow()

    /** 窗口内容代际，窗口内容变化时递增，用于判断节点快照是否过期。 */
    private val windowContentGenerations = WindowContentGenerations()

    /** 无障碍查询执行器，同一时刻只允许一个查询占用通道。 */
    private val queryExecutor = A11yQueryExecutor()

    /** 通道连接代际，通道每次绑定或解绑时递增，用于作废跨连接的查询结果。 */
    private val channelGeneration = atomic(0L)

    /**
     * 特权返回键执行器。
     *
     * 特权层连接成功后注册，未注册时返回操作回退到无障碍全局返回动作。
     */
    @Volatile
    var privilegeBackDispatcher: (() -> Boolean)? = null

    init {
        // 向通用层注册根节点取值，供无障碍文本输入等能力读取当前窗口
        A11yRootProvider.provider = { getRoot() }
    }

    private val latestServiceChannel = atomic(0)
    private val latestServiceTime = atomic(0L)

    /** 当前生效的通道实例。 */
    val service: A11yChannelHost?
        get() = automationChannel.value?.takeIf(::isEffective) ?: systemChannel.value

    /** 系统无障碍服务上下文，优先使用可启动系统页面的宿主。 */
    val hostContext: Context?
        get() = systemChannel.value?.hostContext ?: automationChannel.value?.hostContext

    /**
     * 注册系统无障碍服务实例。
     *
     * 绑定与解绑都会推进通道代际，使进行中的查询结果失效；
     * 新通道接入时清空窗口内容代际，旧通道的快照代际不会命中新通道。
     *
     * @param host 无障碍服务实例，断开时传 null
     * @author Joker.X
     */
    fun bindSystemChannel(host: A11yChannelHost?) {
        systemChannel.value = host
        channelGeneration.incrementAndGet()
        if (host != null) windowContentGenerations.clear()
    }

    /**
     * 注册手势执行者。
     *
     * 执行者携带所属宿主的身份，通道断开时按身份解绑，避免旧实例清掉新实例的注册。
     *
     * @param performer 手势执行者，通道断开时传 null
     * @author Joker.X
     */
    fun bindGesturePerformer(performer: A11yGesturePerformer?) {
        gesturePerformer = performer
    }

    /**
     * 注册无障碍窗口宿主。
     *
     * @param host 窗口宿主，服务断开时传 null
     * @author Joker.X
     */
    fun bindWindowHost(host: A11yWindowHost?) {
        windowHost = host
    }

    /**
     * 设置辅助通道激活状态。
     *
     * 激活后系统无障碍服务会临时绑定通道与手势执行者，供配对引导使用；
     * 不触发通道切换，避免关闭已连接的特权自动化通道。
     *
     * @param active 是否激活辅助通道
     * @author Joker.X
     */
    fun setAssistActive(active: Boolean) {
        _assistActive.value = active
    }

    /**
     * 等待无障碍通道就绪。
     *
     * 辅助通道激活后系统无障碍服务会在主线程绑定通道，调用方需要先让出调度再读取；
     * 超时仍不可用时返回 null，由调用方决定回退策略。
     *
     * @param timeoutMillis 等待超时毫秒数
     * @return 可用通道实例，超时后为 null
     * @author Joker.X
     */
    suspend fun awaitService(timeoutMillis: Long = 1_000L): A11yChannelHost? {
        service?.let { return it }
        return withTimeoutOrNull(timeoutMillis) {
            while (service == null) delay(50L)
            service
        }
    }

    /**
     * 释放系统无障碍服务为辅助功能绑定的通道。
     *
     * 仅当通道与手势执行者仍属于该宿主时解绑，避免影响其他通道。
     *
     * @param host 无障碍宿主
     * @author Joker.X
     */
    fun releaseSystemChannel(host: A11yChannelHost) {
        if (systemChannel.value === host) bindSystemChannel(null)
        unbindGesturePerformer(host)
    }

    /**
     * 解绑手势执行者。
     *
     * 只有执行者仍属于该宿主时才释放，避免已销毁的旧实例清掉新实例绑定的能力。
     *
     * @param host 通道宿主
     * @author Joker.X
     */
    private fun unbindGesturePerformer(host: A11yChannelHost) {
        if (gesturePerformer?.host === host) gesturePerformer = null
    }

    /**
     * 解绑宿主注册的全部能力。
     *
     * 通道、窗口宿主、手势执行者与快照来源统一在此清理，每项只在仍指向该宿主时释放；
     * 新增能力一并登记到此，销毁的服务不会因遗漏字段被静态持有。
     *
     * @param host 无障碍宿主
     * @author Joker.X
     */
    fun detachHost(host: A11yHost) {
        if (systemChannel.value === host) bindSystemChannel(null)
        if (windowHost === host) bindWindowHost(null)
        unbindGesturePerformer(host)
        A11ySnapshotSourceRegistry.unregister(host)
    }

    /**
     * 无障碍服务运行状态。
     *
     * 宿主已注册时跟随宿主的运行态，未注册时回退到 [A11yPresence.running]。
     * 两条来源都是进程级长生命周期的 StateFlow，订阅早于服务连接时仍能收到后续的状态变化，
     * 不会退化成恒为 false 的固定流。
     */
    val windowRunning: StateFlow<Boolean>
        get() = windowHost?.running ?: A11yPresence.running

    /**
     * 更新特权自动化通道实例。
     *
     * 绑定与解绑都会推进通道代际，使进行中的查询结果失效；
     * 新通道接入时清空窗口内容代际，旧通道的快照代际不会命中新通道。
     *
     * @param host 自动化通道实例
     * @author Joker.X
     */
    fun updateAutomationChannel(host: A11yChannelHost?) {
        val hadAutomation = automationChannel.value != null
        automationChannel.value = host
        channelGeneration.incrementAndGet()
        if (host != null) {
            windowContentGenerations.clear()
        } else if (hadAutomation && latestServiceChannel.value == A11yChannel.AutomationMode.value) {
            // 自动化通道断开后回到仍保持连接的系统无障碍服务，继续承担规则与公共无障碍能力
            systemChannel.value?.let { system ->
                latestServiceChannel.value = A11yChannel.A11yMode.value
                latestServiceTime.value = System.currentTimeMillis()
                system.onConnected()
            }
        }
    }

    /**
     * 判断通道实例是否仍对应最新一次连接。
     *
     * @param host 通道实例
     * @return 仍生效时为 true
     * @author Joker.X
     */
    fun isEffective(host: A11yChannelHost): Boolean =
        latestServiceChannel.value == host.channel.value

    /**
     * 判断是否存在另一个通道的实例。
     *
     * @param host 当前通道实例
     * @return 存在另一通道时为 true
     * @author Joker.X
     */
    fun hasOtherChannel(host: A11yChannelHost): Boolean = when (host.channel) {
        A11yChannel.A11yMode -> automationChannel.value != null
        A11yChannel.AutomationMode -> systemChannel.value != null
    }

    /**
     * 处理新的通道连接。
     *
     * 先让两个通道共存 1000ms，确认新通道稳定后再关闭旧通道。
     *
     * @param host 新连接的通道实例
     * @author Joker.X
     */
    fun onChannelConnected(host: A11yChannelHost) {
        val connectedAt = System.currentTimeMillis()
        latestServiceChannel.value = host.channel.value
        latestServiceTime.value = connectedAt
        host.onConnected()
        MainScope().launch {
            delay(1000L)
            if (latestServiceTime.value == connectedAt) {
                when (host.channel) {
                    A11yChannel.A11yMode -> automationChannel.value?.shutdownChannel(true)
                    // 系统无障碍服务保持常驻，切换自动化通道只通过通道代际停用旧引擎，
                    // 不注销系统服务，避免服务被反复销毁重建并滞留旧实例。
                    A11yChannel.AutomationMode -> Unit
                }
            }
        }
    }

    /**
     * 读取当前活跃窗口根节点。
     *
     * @return 根节点
     * @author Joker.X
     */
    fun getRoot(): AccessibilityNodeInfo? = service?.rootNode

    /**
     * 读取当前全部窗口。
     *
     * @return 窗口列表
     * @author Joker.X
     */
    fun compatWindows(): List<AccessibilityWindowInfo> {
        return try {
            service?.windows
        } catch (_: Throwable) {
            null
        } ?: emptyList()
    }

    /**
     * 读取指定显示上的窗口。
     *
     * 虚拟屏上的窗口同样由无障碍通道上报，按屏号过滤即可把主屏与虚拟屏区分开。
     *
     * @param displayId 显示标识，主屏为 DEFAULT_DISPLAY
     * @return 该显示上的窗口列表
     * @author Joker.X
     */
    fun windowsOn(displayId: Int): List<AccessibilityWindowInfo> {
        // Android 11 以下无法读取窗口所属屏幕，仅允许主屏请求使用默认窗口列表。
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return if (displayId == Display.DEFAULT_DISPLAY) compatWindows() else emptyList()
        }
        return compatWindows().filter { it.displayId == displayId }
    }

    /**
     * 分发无障碍事件到事件流。
     *
     * 仅在存在订阅者时复制事件，避免无订阅时产生额外开销；
     * 显示标识优先取事件字段，低版本按窗口标识反查窗口所在显示。
     *
     * @param event 系统无障碍事件
     * @author Joker.X
     */
    fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (displayEvents.subscriptionCount.value == 0) return
        val displayId = resolveDisplayId(event)
        val copy = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                AccessibilityEvent(event)
            } else {
                @Suppress("DEPRECATION")
                AccessibilityEvent.obtain(event)
            }
        }.getOrNull() ?: return
        displayEvents.tryEmit(A11yDisplayEvent(displayId, copy))
    }

    /**
     * 订阅指定显示上的无障碍事件。
     *
     * @param displayId 显示标识，主屏为 DEFAULT_DISPLAY
     * @return 事件流
     * @author Joker.X
     */
    fun eventsFor(displayId: Int): Flow<AccessibilityEvent> =
        displayEvents.filter { it.displayId == displayId }.map { it.event }

    /**
     * 解析事件所属显示标识。
     *
     * @param event 无障碍事件
     * @return 显示标识
     * @author Joker.X
     */
    private fun resolveDisplayId(event: AccessibilityEvent): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return event.displayId
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return compatWindows().firstOrNull { it.id == event.windowId }?.displayId
                ?: Display.DEFAULT_DISPLAY
        }
        return Display.DEFAULT_DISPLAY
    }

    /**
     * 读取指定显示上的应用窗口根节点。
     *
     * @param displayId 显示标识，主屏为 DEFAULT_DISPLAY
     * @return 应用窗口根节点，读不到时为 null
     * @author Joker.X
     */
    fun rootOn(displayId: Int): AccessibilityNodeInfo? = runCatching {
        windowsOn(displayId)
            .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            .sortedByDescending { it.layer }
            .firstNotNullOfOrNull { it.root }
    }.getOrNull()

    /** 当前线程是否为主线程。 */
    val isMainThread: Boolean
        get() = A11yMainThread.isMainThread

    /**
     * 在后台线程同步执行一次无障碍查询。
     *
     * 主线程调用直接返回 [A11yQueryResult.Busy]，避免在主线程等待系统 Binder；
     * 通道未连接或查询期间通道重建时结果作废，按 [A11yQueryResult.Closed] 通知调用方重新规划。
     *
     * @param T 查询结果类型
     * @param timeoutMillis 超时毫秒数，按执行器的上下界取值
     * @param block 只允许无副作用的节点或窗口读取
     * @return 查询结果
     * @author Joker.X
     */
    fun <T> queryBlocking(
        timeoutMillis: Long = A11yQueryExecutor.DEFAULT_TIMEOUT_MILLIS,
        block: () -> T,
    ): A11yQueryResult<T> {
        if (isMainThread) return A11yQueryResult.Busy
        if (service == null) return A11yQueryResult.Closed
        val generation = channelGeneration.value
        val result = queryExecutor.query(
            timeoutMillis = timeoutMillis,
            isActive = { channelGeneration.value == generation && service != null },
            block = block,
        )
        return if (isChannelStale(generation)) A11yQueryResult.Closed else result
    }

    /**
     * 执行一次无障碍查询。
     *
     * 查询在 IO 线程上执行，超时、并发与通道失效的判定与 [queryBlocking] 一致。
     *
     * @param T 查询结果类型
     * @param timeoutMillis 超时毫秒数，按执行器的上下界取值
     * @param block 只允许无副作用的节点或窗口读取
     * @return 查询结果
     * @author Joker.X
     */
    suspend fun <T> query(
        timeoutMillis: Long = A11yQueryExecutor.DEFAULT_TIMEOUT_MILLIS,
        block: () -> T,
    ): A11yQueryResult<T> = withContext(Dispatchers.IO) { queryBlocking(timeoutMillis, block) }

    /**
     * 读取指定显示上某包名窗口的可见性。
     *
     * 查询未完成时返回 [PackageWindowVisibility.UNKNOWN]，调用方不得把未知当成窗口消失。
     *
     * @param packageName 目标包名
     * @param displayId 显示标识，主屏为 DEFAULT_DISPLAY
     * @return 可见性
     * @author Joker.X
     */
    suspend fun packageWindowVisibility(
        packageName: String,
        displayId: Int = Display.DEFAULT_DISPLAY,
    ): PackageWindowVisibility {
        val result = query {
            val windows = windowsOn(displayId).map { it.toPackageWindowFacts() }
            resolvePackageWindowVisibility(packageName, windows)
        }
        return when (result) {
            is A11yQueryResult.Completed -> result.value
            is A11yQueryResult.Failed,
            A11yQueryResult.Busy,
            A11yQueryResult.TimedOut,
            A11yQueryResult.Closed -> PackageWindowVisibility.UNKNOWN
        }
    }

    /**
     * 标记窗口内容发生变化。
     *
     * 窗口内容代际推进后，持有旧代际的节点快照不再视为仍然有效。
     *
     * @param windowId 窗口标识
     * @author Joker.X
     */
    fun onWindowContentChanged(windowId: Int) {
        if (windowId >= 0) windowContentGenerations.advance(windowId)
    }

    /**
     * 标记窗口已移除。
     *
     * @param windowId 窗口标识
     * @author Joker.X
     */
    fun onWindowRemoved(windowId: Int) {
        if (windowId >= 0) windowContentGenerations.remove(windowId)
    }

    /**
     * 读取窗口当前的内容代际。
     *
     * 代际取自全局单调序列，窗口标识被系统复用时不会沿用旧代际。
     *
     * @param windowId 窗口标识
     * @return 内容代际
     * @author Joker.X
     */
    fun windowContentGeneration(windowId: Int): Long = windowContentGenerations.current(windowId)

    /**
     * 判断通道代际是否已失效。
     *
     * @param generation 查询开始时的通道代际
     * @return 通道已重建或未连接时为 true
     * @author Joker.X
     */
    private fun isChannelStale(generation: Long): Boolean =
        channelGeneration.value != generation || service == null

    /** 亮屏后强制刷新顶层活动。 */
    fun onScreenForcedActive() {
        service?.onScreenForcedActive()
    }

    /**
     * 执行返回操作。
     *
     * @return 执行成功时为 true
     * @author Joker.X
     */
    fun performActionBack(): Boolean {
        if (privilegeBackDispatcher?.invoke() == true) return true
        return performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
    }

    /**
     * 执行系统全局动作。
     *
     * @param action 全局动作标识
     * @return 执行成功时为 true
     * @author Joker.X
     */
    fun performGlobalAction(action: Int): Boolean = gesturePerformer?.performGlobalAction(action) == true

    /**
     * 派发手势。
     *
     * @param gesture 手势描述
     * @return 派发成功时为 true
     * @author Joker.X
     */
    fun dispatchGesture(gesture: GestureDescription): Boolean =
        gesturePerformer?.dispatchGesture(gesture) == true

    /**
     * 在指定显示上连续点按坐标。
     *
     * 通过无障碍手势完成点击并等待系统回调，超时视为已下发，与系统设置自动引导的容错一致。
     *
     * @param displayId 显示标识，主屏为 DEFAULT_DISPLAY
     * @param x 点击横坐标
     * @param y 点击纵坐标
     * @param count 点击次数
     * @param holdMs 每次按压时长
     * @param gapMs 两次点击间隔
     * @return 手势已下发时为 true
     * @author Joker.X
     */
    suspend fun taps(
        displayId: Int,
        x: Float,
        y: Float,
        count: Int = 1,
        holdMs: Long = 50L,
        gapMs: Long = 0L,
    ): Boolean {
        val performer = gesturePerformer ?: return false
        if (count <= 0) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && displayId != Display.DEFAULT_DISPLAY) {
            return false
        }
        val path = Path().apply { moveTo(x, y) }
        val hold = holdMs.coerceAtLeast(1L)
        val gap = gapMs.coerceAtLeast(0L)
        val builder = GestureDescription.Builder()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) builder.setDisplayId(displayId)
        repeat(count) { index ->
            val start = index * (hold + gap)
            builder.addStroke(GestureDescription.StrokeDescription(path, start, hold))
        }
        val gesture = runCatching { builder.build() }.getOrNull() ?: return false
        val timeout = count * (hold + gap) + 500L
        return withContext(Dispatchers.Main.immediate) {
            withTimeoutOrNull(timeout) {
                suspendCancellableCoroutine { continuation ->
                    val callback = object : AccessibilityService.GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            if (continuation.isActive) continuation.resume(true)
                        }

                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            if (continuation.isActive) continuation.resume(false)
                        }
                    }
                    val dispatched = runCatching {
                        performer.dispatchGesture(gesture, callback)
                    }.getOrDefault(false)
                    if (!dispatched && continuation.isActive) continuation.resume(false)
                }
            } ?: true
        }
    }

    /**
     * 截取当前屏幕。
     *
     * @return 屏幕截图
     * @author Joker.X
     */
    suspend fun screenshot(): Bitmap? = withContext(Dispatchers.IO) { service?.capture() }
}

/**
 * 带显示标识的无障碍事件。
 *
 * @param displayId 事件所属显示标识
 * @param event 复制后的无障碍事件
 * @author Joker.X
 */
private data class A11yDisplayEvent(
    val displayId: Int,
    val event: AccessibilityEvent,
)
