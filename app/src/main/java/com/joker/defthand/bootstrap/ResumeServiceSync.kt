package com.joker.defthand.bootstrap

import com.joker.defthand.feature.rule.impl.service.RuleOverlayController
import com.joker.defthand.feature.record.impl.service.RecordOverlayController
import com.joker.defthand.feature.rule.impl.service.RuleServiceController

/**
 * 回到前台的服务补偿同步。
 *
 * 前台服务在后台启动会被系统限制，启动阶段的同步可能失败，
 * 回到前台后按当前设置补一次同步。
 *
 * @author Joker.X
 */
object ResumeServiceSync {

    /**
     * 按当前规则设置同步常驻通知、悬浮窗、录制窗口与无障碍服务。
     *
     * @author Joker.X
     */
    fun sync() {
        RuleOverlayController.syncNow()
        // 录制悬浮窗同样受前台服务启动限制
        RecordOverlayController.syncNow()
        // 无障碍由用户意图决定是否常驻，回到前台时按需自动恢复
        RuleServiceController.restoreA11y()
    }
}
