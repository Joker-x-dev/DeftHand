package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.core.permission.Capability
import com.joker.defthand.feature.ai.impl.runtime.chat.MindSettings

/**
 * 感知设置草稿，包名保留原始换行及尚未完成的输入。
 * @property settings 后台感知选项
 * @property memory 长期记忆工具开关
 * @property packages 每行一个包名
 */
internal data class MindDraft(
    val settings: MindSettings,
    val memory: Boolean,
    val packages: String,
) {
    /**
     * 仅修改包名或记忆开关时不打断提交，无改动确认可重新申请已撤销的权限。
     * @param current 已保存的感知偏好
     * @param memoryEnabled 长期记忆当前开关
     * @return 确认时需要复核的授权
     */
    fun requiredPermissions(current: MindSettings, memoryEnabled: Boolean): List<Capability> = buildList {
        val retry = settings.enabled == current.enabled && settings.sources == current.sources &&
            settings.notify == current.notify && memory == memoryEnabled && MindSettings.packages(packages) == current.excluded
        if (settings.enabled && settings.sources && (retry || !current.enabled || !current.sources)) {
            add(Capability.LISTENER)
            add(Capability.CALENDAR_READ)
        }
        if (settings.enabled && settings.notify && (retry || !current.enabled || !current.notify)) {
            add(Capability.NOTIFY)
        }
    }
}
