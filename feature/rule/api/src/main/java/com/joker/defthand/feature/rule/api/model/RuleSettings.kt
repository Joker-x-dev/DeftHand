package com.joker.defthand.feature.rule.api.model

import kotlinx.serialization.Serializable
import com.joker.defthand.core.accessibility.A11yChannel

/**
 * 规则运行时设置。
 *
 * 数值与布尔项都持久化到本地存储，规则引擎与服务启停都以本对象为唯一事实源。
 *
 * @param enableMatch 是否启用规则匹配
 * @param enableAutomator 是否启用规则服务
 * @param automatorMode 当前执行通道，取值见 [A11yChannel]
 * @param enableStatusService 是否启用常驻状态通知
 * @param enableActivityLog 是否记录界面切换日志，用于最近使用排序与界面日志页面
 * @param enableA11yEventLog 是否记录无障碍事件日志，事件量较大，默认关闭
 * @param enableSubsAutoUpdate 是否在启动时自动检查订阅更新
 * @param enableSnapshotButton 是否展示快照按钮悬浮窗
 * @param captureVolumeChange 是否在音量变化时采集快照
 * @param captureScreenshot 是否在命中特征事件选择器时采集快照
 * @param hideSnapshotStatusBar 是否在快照截图中裁掉状态栏
 * @param snapshotToast 是否在采集快照时展示提示
 * @param autoExportSnapshot 是否在采集后把快照导出为压缩包到系统下载目录
 * @param screenshotTargetAppId 截屏快照监听的目标应用包名
 * @param screenshotEventSelector 截屏快照的特征事件选择器表达式
 * @param enableActivityService 是否展示界面服务悬浮窗
 * @param enableEventService 是否展示事件服务悬浮窗
 * @param enableTrackService 是否展示悬浮窗追踪
 * @param overlayPositionMap 各悬浮窗的持久化位置，键为悬浮窗标识
 * @param statusNotifTitle 常驻通知标题，为空时使用应用名称
 * @param statusNotifText 常驻通知内容，为空时展示运行状态
 * @param enableBlockA11yAppList 是否启用按应用屏蔽
 * @param blockA11yAppListFollowMatch 屏蔽列表是否与匹配屏蔽列表共用
 * @param rootConfirmRequired 使用 Root 启动特权服务前是否二次确认
 * @param actionToastEnabled 触发规则后是否展示提示
 * @param actionToastText 触发提示文案模板，支持 $${1} 规则组名、$${2} 规则名、$${3} 触发次数
 * @author Joker.X
 */
@Serializable
data class RuleSettings(
    val enableMatch: Boolean = true,
    val enableAutomator: Boolean = false,
    val automatorMode: Int = A11yChannel.A11yMode.value,
    val enableStatusService: Boolean = false,
    val enableActivityLog: Boolean = true,
    val enableA11yEventLog: Boolean = false,
    val enableSubsAutoUpdate: Boolean = false,
    val enableSnapshotButton: Boolean = false,
    val captureVolumeChange: Boolean = false,
    val captureScreenshot: Boolean = false,
    val hideSnapshotStatusBar: Boolean = false,
    val snapshotToast: Boolean = true,
    val autoExportSnapshot: Boolean = false,
    val screenshotTargetAppId: String = "",
    val screenshotEventSelector: String = "",
    val enableActivityService: Boolean = false,
    val enableEventService: Boolean = false,
    val enableTrackService: Boolean = false,
    val overlayPositionMap: Map<String, List<Int>> = emptyMap(),
    val statusNotifTitle: String = "",
    val statusNotifText: String = "",
    val enableBlockA11yAppList: Boolean = false,
    val blockA11yAppListFollowMatch: Boolean = true,
    val rootConfirmRequired: Boolean = true,
    val actionToastEnabled: Boolean = true,
    val actionToastText: String = $$"${1}:${2}",
) {
    /**
     * 同步规则运行意图与匹配状态，保留订阅和辅助功能选项。
     *
     * @param enabled 是否运行规则模式
     * @return 切换运行状态后的设置
     */
    fun withAutomatorEnabled(enabled: Boolean): RuleSettings =
        copy(enableAutomator = enabled, enableMatch = enabled)

    /** 当前是否使用无障碍通道。 */
    val useA11y: Boolean
        get() = automatorMode == A11yChannel.A11yMode.value

    /** 当前是否使用自动化通道。 */
    val useAutomation: Boolean
        get() = automatorMode == A11yChannel.AutomationMode.value
}
