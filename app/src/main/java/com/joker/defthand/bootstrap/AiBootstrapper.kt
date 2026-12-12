package com.joker.defthand.bootstrap

import android.app.Application
import com.joker.defthand.feature.ai.api.repository.AiIslandStoreRepository
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunOverlayBridge
import com.joker.defthand.feature.ai.impl.state.AiIslandConfigState
import com.joker.defthand.feature.ai.impl.service.AiOverlayController
import javax.inject.Inject
import com.joker.defthand.feature.ai.impl.view.AiRoute
import com.joker.defthand.feature.main.api.workspace.WorkspaceContent

/**
 * AI 模块引导器。
 *
 * 水合灵动岛外观配置后启停 AI 悬浮窗，监听全局运行状态，任务开始即拉起、结束即关闭。
 *
 * @param aiIslandStoreRepository 灵动岛外观仓库
 * @param overlayBridge 新引擎运行快照桥梁
 * @author Joker.X
 */
class AiBootstrapper @Inject constructor(
    private val aiIslandStoreRepository: AiIslandStoreRepository,
    private val overlayBridge: AgentRunOverlayBridge,
) : AppBootstrapper {

    /**
     * 执行 AI 模块初始化。
     *
     * @param application 应用实例
     * @author Joker.X
     */
    override fun boot(application: Application) {
        WorkspaceContent.ai = { topInset, imeEnabled ->
            AiRoute(topInset = topInset, imeEnabled = imeEnabled)
        }
        // 状态层先绑定仓库，水合灵动岛外观后再启停悬浮窗
        AiIslandConfigState.bind(aiIslandStoreRepository)
        AiIslandConfigState.initialize()
        AiOverlayController.initialize(overlayBridge)
    }
}
