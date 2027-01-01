package com.joker.defthand.feature.rule.impl.service

import android.app.Service
import androidx.annotation.StringRes
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.feature.rule.api.model.RuleRuntimeOptions
import com.joker.defthand.feature.rule.api.model.RuleSettings
import com.joker.defthand.feature.rule.api.model.runtimeOptions

/**
 * 规则窗口与其独立开关的对应关系。
 * @param service 窗口服务
 * @param title 用户可见的服务名称
 */
internal enum class RuleWindow(
    val service: Class<out Service>,
    @param:StringRes val title: Int,
) {
    /** 快照悬浮按钮。 */
    SNAPSHOT(SnapshotButtonWindowService::class.java, R.string.rule_snapshot_button_channel),

    /** 当前界面信息窗口。 */
    ACTIVITY(ActivityOverlayWindowService::class.java, R.string.rule_activity_service_channel),

    /** 事件调试窗口。 */
    EVENT(EventOverlayWindowService::class.java, R.string.rule_event_service_channel),

    /** 规则操作轨迹。 */
    TRACK(TrackOverlayService::class.java, R.string.rule_track_overlay_channel);

    /**
     * 判断当前窗口是否应运行。
     * @param options 已合并规则总开关的运行选项
     * @return 对应的窗口状态
     */
    fun requested(options: RuleRuntimeOptions): Boolean = when (this) {
        SNAPSHOT -> options.enableSnapshotButton
        ACTIVITY -> options.enableActivityService
        EVENT -> options.enableEventService
        TRACK -> options.enableTrackService
    }

    /**
     * 回退启动失败的单个开关，撤权、后台受限或总开关关闭时保留偏好。
     * @param settings 失败处理时的最新设置
     * @param foreground 应用是否位于前台
     * @param granted 是否仍具备悬浮窗权限
     * @return 仅关闭失败窗口的设置，等待恢复时保留原设置
     */
    fun rollback(settings: RuleSettings, foreground: Boolean, granted: Boolean): RuleSettings {
        if (!foreground || !granted || !requested(settings.runtimeOptions)) return settings
        return when (this) {
            SNAPSHOT -> settings.copy(enableSnapshotButton = false)
            ACTIVITY -> settings.copy(enableActivityService = false)
            EVENT -> settings.copy(enableEventService = false)
            TRACK -> settings.copy(enableTrackService = false)
        }
    }
}
