package com.joker.defthand.feature.ai.impl.service

import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.feature.ai.api.model.AiIslandNoticeCenter
import com.joker.defthand.core.foundation.scope.appScope
import com.joker.defthand.core.service.window.OverlayWindowParams
import com.joker.defthand.core.service.window.WindowLifecycleOwner
import com.joker.defthand.core.service.window.WindowRuntime
import com.joker.defthand.feature.ai.impl.component.AiActionTrail
import com.joker.defthand.feature.ai.impl.component.AiEdgeGlow
import com.joker.defthand.feature.ai.impl.component.AiGlowState
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunCompletion
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunCompletionTone
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunOverlayBridge
import com.joker.defthand.feature.ai.impl.runtime.display.AiDisplaySession
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import com.joker.defthand.core.accessibility.A11yWindowHost
import com.joker.defthand.core.accessibility.A11yRuntime
import com.joker.defthand.feature.ai.api.model.AiIslandNotice

/** 炫光淡入时长，与 Eta 的边缘光带出现时长一致。 */
private const val GLOW_FADE_IN_MS = 420L

/** 炫光淡出时长。 */
private const val GLOW_FADE_OUT_MS = 320L

/**
 * 完成光效在通知缺失时的兜底停留时长。
 *
 * 正常情况下光效与灵动岛通知同寿命：通知展示 [AiIslandNotice.DEFAULT_DURATION_MS] 后收起，
 * 光效随之淡出；拿不到通知时按同一默认时长兜底，避免结果一闪而过。
 */
private const val GLOW_NOTICE_FALLBACK_MS = 2000L

/** 通知已消失后的收尾等待余量，避免与收起草稿错位。 */
private const val GLOW_NOTICE_TAIL_MS = 200L

/**
 * AI 运行期炫光无障碍覆盖层宿主。
 *
 * 炫光是**纯展示、不可触摸**的全屏层：只绘制屏幕四周炫光与动作轨迹落点，
 * 不接收任何触摸，也不登记自绘区域（登记会让录制的触摸采集把整屏判成本应用浮窗）。
 *
 * 由无障碍服务直接承载 [WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY] 窗口，因此**不需要前台服务、
 * 通知与悬浮窗权限**；无障碍未连接时不展示。与灵动岛 [AiIslandOverlay] 同为无障碍覆盖层，
 * 炫光不可触摸，不会遮挡灵动岛的交互。
 *
 * 展示时机：
 *
 * - 任务运行中（执行过工具调用）且本应用不在前台时显示彩色流光；
 * - 任务成功结束播放一圈绿色完成光效，失败或取消播放红色光效；光效与灵动岛通知同时出现、
 *   通知收起后一起淡出，前台后台都可见；
 * - 纯问答、纯上下文压缩不点亮光圈。
 *
 * 以 [appScope] 观察各状态流，是进程级单例；[initialize] 由 [AiOverlayController] 调用。
 *
 * @author Joker.X
 */
object AiGlowOverlay {

    private var initialized = false

    /** 承载窗口的无障碍服务实例。 */
    private var host: A11yWindowHost? = null

    /** 炫光窗口生命周期宿主。 */
    private var lifecycleOwner: WindowLifecycleOwner? = null

    /** 炫光窗口内容视图。 */
    private var glowView: ComposeView? = null

    /** 当前炫光配色状态，运行中为彩色，结束时转绿或转红。 */
    private val glowState = MutableStateFlow(AiGlowState.NORMAL)

    /** 已播放过的完成光效标识，避免同一结果重复播放。 */
    private var playedCompletionId = 0L

    /**
     * 启动状态观察。
     *
     * @param bridge 新引擎运行快照桥梁
     * @author Joker.X
     */
    internal fun initialize(bridge: AgentRunOverlayBridge) {
        if (initialized) return
        initialized = true
        // 窗口创建与移除必须在主线程，否则 LifecycleRegistry 抛「必须在主线程」。
        appScope.launch(Dispatchers.Main.immediate) {
            combine(
                A11yRuntime.windowRunning,
                bridge.taskActive,
                bridge.completion,
                WindowRuntime.appForegroundFlow,
                AiDisplaySession.displayId,
            ) { connected, taskActive, completion, foreground, displayId ->
                GlowSignal(
                    connected = connected,
                    taskActive = taskActive,
                    completion = completion,
                    foreground = foreground,
                    // 小窗展示时炫光由小窗自身绘制，整屏不再重复套一圈。
                    pipActive = displayId != AiDisplaySession.INVALID_DISPLAY,
                )
            }
                .distinctUntilChanged()
                .collectLatest { signal -> render(signal) }
        }
    }

    /**
     * 按信号播放或收起炫光。
     *
     * 运行中点亮彩色炫光；任务结束时先切换到绿/红完成光效并停留，再淡出移除窗口；
     * 其余情况直接收起。
     *
     * @param signal 本轮炫光信号
     * @author Joker.X
     */
    private suspend fun render(signal: GlowSignal) {
        if (!signal.connected || signal.pipActive) {
            hide()
            return
        }
        if (signal.taskActive && !signal.foreground) {
            glowState.value = AiGlowState.NORMAL
            createGlow()
            setGlowVisible(true)
            return
        }
        // 结束光效与灵动岛通知一同出现：通知在应用前台也展示，因此这里不受前台状态限制。
        val completion = signal.completion
        if (completion != null && completion.id != playedCompletionId) {
            playedCompletionId = completion.id
            playCompletion(completion)
            return
        }
        hide()
    }

    /**
     * 播放一次完成光效。
     *
     * 光效与灵动岛通知同寿命：通知展示期间保持绿/红光圈，通知收起后同步淡出，
     * 与改造前「通知存在即显示、通知消失即收起」的节奏一致。
     *
     * @param completion 完成光效
     * @author Joker.X
     */
    private suspend fun playCompletion(completion: AgentRunCompletion) {
        glowState.value = when (completion.tone) {
            AgentRunCompletionTone.SUCCESS -> AiGlowState.SUCCESS
            AgentRunCompletionTone.FAILURE -> AiGlowState.FAILURE
        }
        createGlow()
        setGlowVisible(true)
        // 通知已发布时等它自然收起；拿不到通知时按默认展示时长兜底。
        val notice = AiIslandNoticeCenter.current.value
        val holdMs = notice?.durationMillis?.takeIf { it > 0 } ?: GLOW_NOTICE_FALLBACK_MS
        // 等待通知自然收起；超时（例如通知被另一条替换）也只是结束本次光效，不改动通知本身。
        withTimeoutOrNull(holdMs.milliseconds + GLOW_NOTICE_TAIL_MS.milliseconds) {
            AiIslandNoticeCenter.current.first { current -> current == null }
        }
        setGlowVisible(false)
        delay(GLOW_FADE_OUT_MS.milliseconds)
        destroyGlow()
        glowState.value = AiGlowState.NORMAL
    }

    /**
     * 淡出并移除炫光窗口。
     *
     * @author Joker.X
     */
    private suspend fun hide() {
        if (glowView == null) return
        setGlowVisible(false)
        delay(GLOW_FADE_OUT_MS.milliseconds)
        destroyGlow()
    }

    /**
     * 创建全屏炫光窗口。
     *
     * @author Joker.X
     */
    private fun createGlow() {
        if (glowView != null) return
        val service = A11yRuntime.windowHost ?: return
        val owner = WindowLifecycleOwner().apply { onCreate() }
        val view = ComposeView(service.context).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                AppTheme {
                    val hidden by WindowRuntime.contentHiddenFlow.collectAsState()
                    val state by glowState.collectAsState()
                    Box(modifier = Modifier.drawWithContentSafely(hidden)) {
                        // 运行中为彩色流光，结束时整圈过渡到绿/红并停留。
                        AiEdgeGlow(state = state)
                        // 动作轨迹与炫光同层绘制，让用户看清 AI 点击/滑动的落点。
                        AiActionTrail()
                    }
                }
            }
        }
        // 无障碍承载：层级高于系统状态栏，且不需要悬浮窗权限。不可触摸、不登记自绘区域。
        val params = OverlayWindowParams.fullScreen(
            windowType = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        )
        // 挂载前先置透明：窗口默认不透明，若挂载后再设 alpha，会以不透明状态绘制一帧（闪一下）。
        view.alpha = 0f
        if (!service.addWindow(view, params)) {
            owner.onDestroy()
            return
        }
        host = service
        lifecycleOwner = owner
        glowView = view
    }

    /**
     * 移除炫光窗口。
     *
     * @author Joker.X
     */
    private fun destroyGlow() {
        glowView?.let { view -> host?.removeWindow(view) }
        lifecycleOwner?.onDestroy()
        host = null
        lifecycleOwner = null
        glowView = null
    }

    /**
     * 淡入或淡出炫光层。
     *
     * @param visible 是否显示
     * @author Joker.X
     */
    private fun setGlowVisible(visible: Boolean) {
        val view = glowView ?: return
        view.animate().cancel()
        if (visible) {
            view.visibility = View.VISIBLE
            view.alpha = 0f
            view.animate().alpha(1f).setDuration(GLOW_FADE_IN_MS).start()
        } else {
            view.animate()
                .alpha(0f)
                .setDuration(GLOW_FADE_OUT_MS)
                .start()
        }
    }
}

/**
 * 一次状态汇总，用于决定炫光的展示与配色。
 *
 * @param connected 无障碍通道是否已连接
 * @param taskActive 是否正在执行任务
 * @param completion 最近一次任务结束光效，无则为 null
 * @param foreground 本应用是否在前台
 * @param pipActive 小窗是否正在展示
 * @author Joker.X
 */
private data class GlowSignal(
    val connected: Boolean,
    val taskActive: Boolean,
    val completion: AgentRunCompletion?,
    val foreground: Boolean,
    val pipActive: Boolean,
)

/**
 * 仅当内容未隐藏时绘制。
 *
 * 截图前 [WindowRuntime.withContentHidden] 会让全部浮层停绘，避免把浮层拍进截图。
 *
 * @param hidden 是否隐藏
 * @author Joker.X
 */
private fun Modifier.drawWithContentSafely(hidden: Boolean): Modifier =
    drawWithContent {
        if (!hidden) drawContent()
    }