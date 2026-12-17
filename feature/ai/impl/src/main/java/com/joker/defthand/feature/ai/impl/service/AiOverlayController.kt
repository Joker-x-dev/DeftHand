package com.joker.defthand.feature.ai.impl.service

import com.joker.defthand.feature.ai.api.runtime.AiFloatingBallRuntime
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunOverlayBridge
import com.joker.defthand.feature.ai.impl.state.AiFloatingBallState

/**
 * AI 覆盖层入口。
 *
 * 三条链路都由无障碍服务承载，因此**不需要前台服务、通知或悬浮窗权限**：
 * - **灵动岛**：由 [AiIslandOverlay] 承载，展示任务进行、待确认与结果通知，预览与运行都可用；
 * - **运行期炫光**：由 [AiGlowOverlay] 承载，真实任务运行中或存在结果通知时展示；
 * - **通用悬浮球**：由 [AiFloatingBallOverlay] 承载，按总开关与无障碍连接态显示，并提供按住语音与任务卡片。
 *
 * 各覆盖层各自观察运行状态并自行决定建窗与显隐，本对象只负责在应用启动时拉起它们，
 * 并将 [AgentRunOverlayBridge] 注入覆盖层供其订阅。
 *
 * @author Joker.X
 */
object AiOverlayController {

    private var initialized = false

    /** 覆盖层用的运行快照桥梁，由 [AiBootstrapper] 在初始化时注入。 */
    internal var bridge: AgentRunOverlayBridge? = null

    /**
     * 启动覆盖层状态观察。
     *
     * @param bridge 新引擎运行快照桥梁
     * @param floatingBallState 悬浮球开关与位置状态
     * @param floatingBallRuntime 悬浮球语音与卡片运行时
     * @author Joker.X
     */
    fun initialize(
        bridge: AgentRunOverlayBridge,
        floatingBallState: AiFloatingBallState,
        floatingBallRuntime: AiFloatingBallRuntime,
    ) {
        if (initialized) return
        initialized = true
        this.bridge = bridge
        AiIslandOverlay.initialize(bridge)
        AiGlowOverlay.initialize(bridge)
        AiFloatingBallOverlay.initialize(bridge, floatingBallState, floatingBallRuntime)
    }
}
