package com.joker.defthand.feature.rule.impl.state

/**
 * 快照设置页面状态。
 *
 * @param volumeTrigger 是否在音量变化时采集快照
 * @param screenshotTrigger 是否在命中特征事件时采集快照
 * @param hideStatusBar 是否在快照截图中裁剪状态栏
 * @param saveToast 是否在采集时展示保存提示
 * @param autoExport 是否在采集后导出压缩包到下载目录
 * @param targetAppId 截屏快照的目标应用包名
 * @param eventSelector 截屏快照的特征事件选择器
 * @author Joker.X
 */
data class RuleSnapshotSettingsUiState(
    val volumeTrigger: Boolean = false,
    val screenshotTrigger: Boolean = false,
    val hideStatusBar: Boolean = false,
    val saveToast: Boolean = true,
    val autoExport: Boolean = false,
    val targetAppId: String = "",
    val eventSelector: String = "",
)
