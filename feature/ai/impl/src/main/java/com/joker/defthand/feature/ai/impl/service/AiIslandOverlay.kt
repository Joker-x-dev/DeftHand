package com.joker.defthand.feature.ai.impl.service

import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.Rect
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.joker.defthand.feature.ai.api.R
import com.joker.defthand.feature.ai.impl.state.AiIslandConfigState
import com.joker.defthand.feature.ai.impl.state.AiIslandPreviewMode
import com.joker.defthand.feature.ai.impl.state.AiIslandPreviewState
import com.joker.defthand.feature.ai.api.model.AiIslandNotice
import com.joker.defthand.feature.ai.api.model.AiIslandNoticeCenter
import com.joker.defthand.feature.ai.api.model.AiIslandNoticeTone
import com.joker.defthand.feature.ai.api.model.AiRunSnapshot
import com.joker.defthand.feature.ai.api.runtime.AutomationOverlayGateway
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.foundation.scope.appScope
import com.joker.defthand.core.service.window.WindowBoundsRegistry
import com.joker.defthand.core.service.window.WindowLifecycleOwner
import com.joker.defthand.core.service.window.WindowRuntime
import com.joker.defthand.core.service.window.allowBeyondSafeArea
import com.joker.defthand.feature.ai.impl.component.AiOverlayWindow
import com.joker.defthand.core.ui.component.floating.FLOATING_EDGE_MARGIN_DP
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.joker.defthand.feature.ai.impl.component.AI_ISLAND_MORPH_MS
import com.joker.defthand.feature.ai.impl.component.AiIslandConfirmHeight
import com.joker.defthand.feature.ai.impl.component.aiIslandExpandedHeight
import com.joker.defthand.feature.ai.api.model.AiRunOutcome
import com.joker.defthand.feature.ai.api.model.PendingConfirm
import com.joker.defthand.core.accessibility.A11yWindowHost
import com.joker.defthand.core.accessibility.A11yRuntime
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.markdown.text

/** 灵动岛窗口在自绘区域登记表里的键。 */
private const val OVERLAY_KEY = "ai_overlay"

/**
 * 灵动岛无障碍覆盖层宿主。
 *
 * 灵动岛由无障碍服务直接承载 [WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY] 窗口，因此**不需要前台服务、通知或悬浮窗权限**
 * 即可悬浮于系统状态栏之上。与前台服务（仅负责运行期炫光）彻底解耦：
 *
 * - **预览**：设置页在应用前台时悬浮展示，退到后台即隐藏；不产生任何通知。
 * - **真实任务**：应用退到后台时展示；待确认敏感动作始终展示。
 * - 无障碍未连接时不展示。
 *
 * 以 [appScope] 观察各状态流，是进程级单例；[initialize] 由 [AiOverlayController] 调用。
 *
 * @author Joker.X
 */
object AiIslandOverlay {

    private var initialized = false

    /** 承载窗口的无障碍服务实例。 */
    private var host: A11yWindowHost? = null

    /** 灵动岛窗口生命周期宿主。 */
    private var lifecycleOwner: WindowLifecycleOwner? = null

    /** 灵动岛窗口内容视图。 */
    private var islandView: ComposeView? = null

    /** 灵动岛窗口参数。 */
    private var islandParams: WindowManager.LayoutParams? = null

    /** 灵动岛窗口当前高度（像素）。 */
    private var islandHeightPx = 0

    /** 卡片是否展开（非预览态）。 */
    private var expanded by mutableStateOf(false)

    /** 灵动岛是否可见；由可见切为不可见时先播放收回动画再移除窗口。 */
    private var islandVisible by mutableStateOf(true)

    /**
     * 启动状态观察。
     *
     * @author Joker.X
     */
    internal fun initialize() {
        if (initialized) return
        initialized = true
        // 建/移除窗口与 ComposeView 必须在主线程，否则 LifecycleRegistry 抛「必须在主线程」。
        // 任务结束通知由 AgentRunOverlayBridge 统一发布；这里只在新任务开始的时候收起旧通知。
        appScope.launch(Dispatchers.Main.immediate) {
            AutomationOverlayGateway.state.collectLatest { snapshot ->
                if (snapshot.running) AiIslandNoticeCenter.dismiss()
            }
        }
        // 无障碍连接且（运行中 / 待确认 / 预览 / 有通知）时创建窗口；不需要时先播收回动画再移除。
        appScope.launch(Dispatchers.Main.immediate) {
            combine(
                A11yRuntime.windowRunning,
                AutomationOverlayGateway.state.map { it.running || it.pendingConfirm != null },
                AiIslandPreviewState.active,
                AiIslandNoticeCenter.current.map { it != null },
            ) { connected, active, preview, notice -> connected && (active || preview || notice) }
                .distinctUntilChanged()
                .collect { needed ->
                    if (needed) {
                        islandVisible = true
                        createIsland()
                    } else if (islandView != null) {
                        // 与出现对称的收回动画播完后再移除窗口。
                        islandVisible = false
                        delay(AI_ISLAND_MORPH_MS.milliseconds)
                        destroyIsland()
                    }
                }
        }
        // 配置变化（宽度/偏移）时刷新窗口几何。
        appScope.launch(Dispatchers.Main.immediate) { AiIslandConfigState.config.collect { refresh() } }
        // 运行状态、预览、前后台变化时刷新位置与可见性。
        appScope.launch(Dispatchers.Main.immediate) {
            combine(
                AutomationOverlayGateway.state,
                AiIslandPreviewState.active,
                AiIslandPreviewState.mode,
                WindowRuntime.appForegroundFlow,
            ) { _, _, _, _ -> }.collect { refresh() }
        }
    }

    /**
     * 创建灵动岛窗口。
     *
         * @author Joker.X
     */
    private fun createIsland() {
        if (islandView != null) return
        val service = A11yRuntime.windowHost ?: return
        val owner = WindowLifecycleOwner().apply { onCreate() }
        val view = ComposeView(service.context).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                AppTheme {
                    IslandOverlayContent(
                        cardWidth = cardWidthDp(),
                        visible = { islandVisible },
                        expanded = { expanded },
                        onExpandedChange = { expanded = it },
                        onFrameSize = ::onFrameSize,
                        onOpenApp = ::openApp,
                    )
                }
            }
        }
        val config = AiIslandConfigState.config.value
        islandHeightPx = dpToPx(config.heightDp)
        val params = WindowManager.LayoutParams(
            screenWidthPx() - 2 * dpToPx(HORIZONTAL_INSET_DP),
            islandHeightPx,
            // 无障碍覆盖层：层级高于系统状态栏，可覆盖状态栏并接收触摸。
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            // 不可获焦、非模态，但【不要】加 FLAG_NOT_TOUCHABLE，否则点不了。
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            // 宽度恒定，系统按 CENTER_HORIZONTAL 居中后不再重居中；岛在窗口内部形变，仅高度随形态切换。
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = dpToPx(config.offsetXDp)
            y = dpToPx(config.offsetYDp)
            allowBeyondSafeArea()
        }
        if (service.addWindow(view, params)) {
            host = service
            lifecycleOwner = owner
            islandView = view
            islandParams = params
            refresh()
        } else {
            owner.onDestroy()
        }
    }

    /**
     * 移除灵动岛窗口。
     *
     * @author Joker.X
     */
    private fun destroyIsland() {
        islandView?.let { view -> host?.removeWindow(view) }
        lifecycleOwner?.onDestroy()
        host = null
        lifecycleOwner = null
        islandView = null
        islandParams = null
        islandHeightPx = 0
    }

    /**
     * 内容上报目标高度后刷新窗口。
     *
     * @param heightPx 内容目标高度（像素）
     * @author Joker.X
     */
    private fun onFrameSize(heightPx: Int) {
        if (heightPx == islandHeightPx) return
        islandHeightPx = heightPx
        refresh()
    }

    /**
     * 打开妙手主界面；用于从通用运行状态回到应用内查看或接管。
     *
     * @author Joker.X
     */
    private fun openApp() {
        val context = AppRuntimeContext.application
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        runCatching { context.startActivity(intent) }
    }

    /**
     * 刷新窗口几何与可见性。
     *
     * @author Joker.X
     */
    private fun refresh() {
        val view = islandView ?: return
        val params = islandParams ?: return
        val config = AiIslandConfigState.config.value
        params.width = screenWidthPx() - 2 * dpToPx(HORIZONTAL_INSET_DP)
        params.height = if (islandHeightPx > 0) islandHeightPx else dpToPx(config.heightDp)
        params.x = dpToPx(config.offsetXDp)
        params.y = dpToPx(config.offsetYDp)
        host?.updateWindow(view, params)
        // 关闭动画播放期间（islandVisible 已置 false）保持可见，收回动画播完再移除窗口。
        val visible = !islandVisible || shouldShow()
        view.visibility = if (visible) View.VISIBLE else View.GONE
    }

    /**
     * 按预览/运行状态判断灵动岛是否可见。
     *
     * @return 可见时为 true
     * @author Joker.X
     */
    private fun shouldShow(): Boolean {
        val foreground = WindowRuntime.appForegroundFlow.value
        val snapshot = AutomationOverlayGateway.state.value
        return when {
            // 灵动岛通知：无论前后台都展示，便于用户看到（任务完成/失败或其它通知）。
            AiIslandNoticeCenter.current.value != null -> true
            snapshot.pendingConfirm != null -> true
            AiIslandPreviewState.active.value -> foreground
            snapshot.running -> !foreground
            else -> false
        }
    }

    /** 卡片宽度（dp）：屏幕宽减左右各 [HORIZONTAL_INSET_DP]。 */
    private fun cardWidthDp(): Dp = (screenWidthPx() - 2 * dpToPx(HORIZONTAL_INSET_DP)).toFloat().div(density()).dp

    /** 屏幕宽度（像素）。 */
    private fun screenWidthPx(): Int = AppRuntimeContext.application.resources.displayMetrics.widthPixels

    /** 当前屏幕密度。 */
    private fun density(): Float = AppRuntimeContext.application.resources.displayMetrics.density

    /**
     * dp 转像素。
     *
     * @param dp dp 值
     * @return 像素值
     * @author Joker.X
     */
    private fun dpToPx(dp: Int): Int = (dp * density()).roundToInt()

    /** 卡片左右各留的统一边缘间距（dp）。 */
    private val HORIZONTAL_INSET_DP = FLOATING_EDGE_MARGIN_DP.toInt()
}

/**
 * 灵动岛无障碍覆盖层内容。
 *
 * @param cardWidth 展开/确认态卡片宽度
 * @param visible 当前可见状态读取
 * @param expanded 当前展开状态读取
 * @param onExpandedChange 展开状态变化回调
 * @param onFrameSize 目标高度变化回调（像素）
 * @param bridge 新引擎运行快照桥梁
 * @author Joker.X
 */
@Composable
private fun IslandOverlayContent(
    cardWidth: Dp,
    visible: () -> Boolean,
    expanded: () -> Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onFrameSize: (Int) -> Unit,
    onOpenApp: () -> Unit,
) {
    val runSnapshot by AutomationOverlayGateway.state.collectAsState()
    val previewActive by AiIslandPreviewState.active.collectAsState()
    val previewMode by AiIslandPreviewState.mode.collectAsState()
    val config by AiIslandConfigState.config.collectAsState()
    val notice by AiIslandNoticeCenter.current.collectAsState()
    // 设置页预览只在没有真实任务时启用；真实运行期间仍展示实际任务与步骤。
    val actualRunning = runSnapshot.running || runSnapshot.pendingConfirm != null
    val showPreview = previewActive && !actualRunning
    val snapshot = if (showPreview) previewSnapshot(previewMode) else runSnapshot
    val isExpanded = if (showPreview) previewMode == AiIslandPreviewMode.EXPANDED else expanded()
    val hostView = LocalView.current
    val density = LocalDensity.current
    // 高度随形态切换上报（收起延迟到形变结束）；窗口宽度恒定，仅高度变化，故无水平跳动。
    val expandedLike = snapshot.pendingConfirm != null || isExpanded
    var windowExpanded by remember { mutableStateOf(expandedLike) }
    LaunchedEffect(expandedLike) {
        if (expandedLike) {
            windowExpanded = true
        } else {
            if (windowExpanded) delay(AI_ISLAND_MORPH_MS.milliseconds)
            windowExpanded = false
        }
    }
    // 内容高度：展开态随步骤数自适应，确认态固定；收起动画期间保持展开高度，避免裁切。
    val contentHeight = when {
        snapshot.pendingConfirm != null -> AiIslandConfirmHeight
        isExpanded -> aiIslandExpandedHeight(0)
        else -> config.heightDp.dp
    }
    // 展开/确认态高度的记录值：仅在其展开时更新，收起动画期间保持不变，令窗口不裁切、平滑收起。
    var heldHeight by remember { mutableStateOf(if (expandedLike) contentHeight else config.heightDp.dp) }
    LaunchedEffect(expandedLike, contentHeight) {
        if (expandedLike) heldHeight = contentHeight
    }
    val heightDp = if (windowExpanded) heldHeight else config.heightDp.dp
    LaunchedEffect(heightDp) { onFrameSize(with(density) { heightDp.roundToPx() }) }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(
            modifier = Modifier.onGloballyPositioned { coordinates ->
                // 按灵动岛实际区域上报，供「忽略自家界面」判断。
                val bounds = coordinates.boundsInWindow()
                val location = IntArray(2)
                runCatching { hostView.getLocationOnScreen(location) }
                WindowBoundsRegistry.update(
                    OVERLAY_KEY,
                    Rect(
                        location[0] + bounds.left.toInt(),
                        location[1] + bounds.top.toInt(),
                        location[0] + bounds.right.toInt(),
                        location[1] + bounds.bottom.toInt(),
                    ),
                )
            },
        ) {
            AiOverlayWindow(
                snapshot = snapshot,
                config = config,
                cardWidth = cardWidth,
                notice = notice,
                visible = visible(),
                expanded = isExpanded,
                onToggleExpand = {
                    if (showPreview) {
                        AiIslandPreviewState.setMode(
                            if (it) AiIslandPreviewMode.EXPANDED else AiIslandPreviewMode.COLLAPSED,
                        )
                    } else {
                        onExpandedChange(it)
                    }
                },
                onOpenApp = onOpenApp,
                onResume = { AutomationOverlayGateway.requestResume() },
                onEnd = { AutomationOverlayGateway.requestStop() },
                onApproveConfirm = {
                    if (showPreview) {
                        AiIslandPreviewState.setMode(AiIslandPreviewMode.COLLAPSED)
                    } else {
                        AutomationOverlayGateway.requestApproveConfirm()
                    }
                },
                onRejectConfirm = {
                    if (showPreview) {
                        AiIslandPreviewState.setMode(AiIslandPreviewMode.COLLAPSED)
                    } else {
                        AutomationOverlayGateway.requestRejectConfirm()
                    }
                },
            )
        }
    }
}

/**
 * 预览用运行状态。
 *
 * @param mode 预览形态
 * @return 运行状态
 * @author Joker.X
 */
private fun previewSnapshot(mode: AiIslandPreviewMode): AiRunSnapshot = AiRunSnapshot(
    running = true,
    task = "打开计算器输入 666",
    message = if (mode == AiIslandPreviewMode.CONFIRM) "等待你确认操作" else "正在执行：点击元素",
    currentTool = "tap_element",
    currentToolRunning = mode != AiIslandPreviewMode.CONFIRM,
    recentTools = listOf("observe_screen", "tap_element"),
    pendingConfirm = if (mode == AiIslandPreviewMode.CONFIRM) {
        PendingConfirm(5, "向\u201C张三\u201D发送消息")
    } else {
        null
    },
)
