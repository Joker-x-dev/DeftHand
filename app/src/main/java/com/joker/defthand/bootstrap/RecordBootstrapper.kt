package com.joker.defthand.bootstrap

import android.app.Application
import com.joker.defthand.feature.ai.api.repository.AiConversationMessageRepository
import com.joker.defthand.feature.ai.api.repository.AiConversationRepository
import com.joker.defthand.feature.ai.api.state.AiConversationState
import com.joker.defthand.feature.record.api.repository.RecordMacroRepository
import com.joker.defthand.feature.record.api.state.RecordMacroState
import com.joker.defthand.feature.record.impl.service.RecordOverlayController
import javax.inject.Inject
import com.joker.defthand.feature.record.impl.view.RecordRoute
import com.joker.defthand.feature.main.api.workspace.WorkspaceContent

/**
 * 录制模块引导器。
 *
 * 水合录制宏与悬浮窗开关后启停录制悬浮窗；录制动作由采集层直接截获真实触摸，
 * 不依赖无障碍事件。
 *
 * @param recordMacroRepository 录制宏仓库
 * @param aiConversationRepository AI 会话元信息仓库
 * @param aiConversationMessageRepository AI 会话消息仓库
 * @author Joker.X
 */
class RecordBootstrapper @Inject constructor(
    private val recordMacroRepository: RecordMacroRepository,
    private val aiConversationRepository: AiConversationRepository,
    private val aiConversationMessageRepository: AiConversationMessageRepository,
) : AppBootstrapper {

    /**
     * 执行录制模块初始化。
     *
     * @param application 应用实例
     * @author Joker.X
     */
    override fun boot(application: Application) {
        WorkspaceContent.record = { topInset ->
            RecordRoute(topInset = topInset)
        }
        // 状态层先绑定仓库，水合宏与开关后再按状态启停悬浮窗
        RecordMacroState.bind(recordMacroRepository)
        // 会话列表由首页侧边抽屉与 AI 页面共用，启动时绑定仓库即可开始观察
        AiConversationState.bind(aiConversationRepository, aiConversationMessageRepository)
        RecordMacroState.initialize()
        RecordOverlayController.initialize()
    }
}
