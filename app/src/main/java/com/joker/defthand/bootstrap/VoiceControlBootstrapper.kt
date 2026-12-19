package com.joker.defthand.bootstrap

import android.app.Application
import com.joker.defthand.feature.main.api.workspace.WorkspaceContent
import com.joker.defthand.feature.voicecontrol.impl.view.VoiceControlRoute
import javax.inject.Inject

/**
 * 语音操控模块引导器。
 *
 * 语音操控拥有独立工作区页面，只在首页装配阶段注册页面入口；
 * 媒体原生库、QuickJS 与建屏能力在用户进入工作区并开始会话后才初始化。
 *
 * @author Joker.X
 */
class VoiceControlBootstrapper @Inject constructor() : AppBootstrapper {

    /**
     * 注册语音操控工作区页面。
     *
     * @param application 应用实例
     * @author Joker.X
     */
    override fun boot(application: Application) {
        WorkspaceContent.voiceControl = { topInset ->
            VoiceControlRoute(topInset = topInset)
        }
    }
}
