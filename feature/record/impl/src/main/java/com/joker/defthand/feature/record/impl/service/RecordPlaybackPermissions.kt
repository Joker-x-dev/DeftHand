package com.joker.defthand.feature.record.impl.service

import com.joker.defthand.feature.record.api.R as RecordRes
import com.joker.defthand.core.permission.CapabilityState
import com.joker.defthand.core.accessibility.A11yRuntime
import com.joker.defthand.core.permission.Capability
import com.joker.defthand.core.permission.CapabilityRequest
import com.joker.defthand.core.permission.PermissionMode
import com.joker.defthand.feature.record.api.model.RecordMacro
import com.joker.defthand.feature.record.api.model.RecordStepType

/**
 * 判断文字输入是否缺少节点通道。系统无障碍与高级自动化均可提供节点。
 *
 * @param nodeAvailable 是否存在有效节点服务
 * @return 宏含输入步骤且缺少节点服务时返回 true
 */
internal fun RecordMacro.missingTextChannel(nodeAvailable: Boolean = A11yRuntime.service != null): Boolean =
    !nodeAvailable && steps.any { it.type == RecordStepType.INPUT }

/**
 * 宏按键的启动要求。仅在缺少节点服务时提供系统无障碍授权入口。
 *
 * @param nodeAvailable 是否存在有效节点服务
 * @return 录制基础要求及按步骤追加的能力
 */
internal fun RecordMacro.playbackPermissions(nodeAvailable: Boolean = A11yRuntime.service != null): CapabilityRequest {
    val mode = PermissionMode.RECORD
    val required = if (missingTextChannel(nodeAvailable)) mode.required + Capability.A11Y else mode.required
    return CapabilityRequest.all(required, mode.optional)
}

/**
 * 复检宏按键与回放所需的实时能力。
 *
 * @return 缺失能力的提示资源，全部满足时返回 null
 */
internal fun RecordMacro.playbackPermissionError(): Int? = when {
    !CapabilityState.isReady(PermissionMode.RECORD) -> RecordRes.string.record_need_privilege
    missingTextChannel() -> RecordRes.string.record_text_channel_required
    else -> null
}
