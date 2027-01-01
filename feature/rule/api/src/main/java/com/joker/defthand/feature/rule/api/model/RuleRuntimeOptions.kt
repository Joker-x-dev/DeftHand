package com.joker.defthand.feature.rule.api.model

/**
 * 规则子功能的生效状态，不参与设置持久化。
 *
 * @param enableStatusService 是否运行常驻通知
 * @param enableSnapshotButton 是否运行快照按钮
 * @param enableActivityService 是否运行界面浮窗
 * @param enableEventService 是否运行事件浮窗
 * @param enableTrackService 是否运行轨迹浮窗
 * @param captureVolumeChange 是否运行音量快照
 * @param captureScreenshot 是否运行特征事件快照
 */
data class RuleRuntimeOptions(
    val enableStatusService: Boolean = false,
    val enableSnapshotButton: Boolean = false,
    val enableActivityService: Boolean = false,
    val enableEventService: Boolean = false,
    val enableTrackService: Boolean = false,
    val captureVolumeChange: Boolean = false,
    val captureScreenshot: Boolean = false,
)

/** 界面与事件调试窗口独立启停，规则附属服务和快照监听受总开关控制。 */
val RuleSettings.runtimeOptions: RuleRuntimeOptions
    get() = RuleRuntimeOptions(
        enableStatusService = enableAutomator && enableStatusService,
        enableSnapshotButton = enableAutomator && enableSnapshotButton,
        enableActivityService = enableActivityService,
        enableEventService = enableEventService,
        enableTrackService = enableAutomator && enableTrackService,
        captureVolumeChange = enableAutomator && captureVolumeChange,
        captureScreenshot = enableAutomator && captureScreenshot,
    )

/** 任一规则窗口请求运行时才需要持续复检悬浮窗权限。 */
val RuleRuntimeOptions.requiresOverlay: Boolean
    get() = enableSnapshotButton || enableActivityService || enableEventService || enableTrackService

/**
 * 按悬浮窗授权计算服务目标，不修改用户保存的设置。
 * @param granted 当前是否允许显示系统悬浮窗
 * @return 状态通知与非窗口监听保持原值的运行选项
 */
fun RuleRuntimeOptions.withOverlayGrant(granted: Boolean): RuleRuntimeOptions =
    if (granted) this else copy(
        enableSnapshotButton = false,
        enableActivityService = false,
        enableEventService = false,
        enableTrackService = false,
    )
