package com.joker.defthand.feature.ai.impl.state

import com.joker.defthand.core.permission.Capability
import com.joker.defthand.core.permission.CapabilityRequest
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import com.joker.defthand.feature.ai.api.model.agent.ToolExecutionAccess
import com.joker.defthand.feature.ai.api.model.agent.ToolSystemAccess

/**
 * 工具的全部可授权前提。系统权限与高级执行通道允许同时缺失。
 * @return 用于设置开关及对话续跑的同一授权请求
 */
internal fun LocalToolRequirement.authorizationRequest(): CapabilityRequest {
    val required = buildSet {
        if (accessibility) add(Capability.A11Y)
        when (systemAccess) {
            ToolSystemAccess.USAGE -> add(Capability.USAGE)
            ToolSystemAccess.NOTIFICATIONS -> add(Capability.LISTENER)
            ToolSystemAccess.LOCATION -> add(Capability.LOCATION)
            ToolSystemAccess.CALENDAR_READ -> add(Capability.CALENDAR_READ)
            ToolSystemAccess.CALENDAR_WRITE -> add(Capability.CALENDAR_WRITE)
            ToolSystemAccess.NONE -> Unit
        }
        if (rootRequirement == RootRequirement.REQUIRED) {
            add(Capability.ROOT)
        } else if (execution == ToolExecutionAccess.PRIVILEGED) {
            add(Capability.PRIVILEGE)
        }
    }
    return CapabilityRequest.all(required)
}

/**
 * 判断阻塞原因是否可通过用户主动授权解决。
 * @return 当前应用具备明确的授权入口时为 true
 */
internal fun String?.canRequestAuthorization(): Boolean = when (this) {
    AgentToolCapabilities.CODE_ACCESSIBILITY_UNAVAILABLE,
    AgentToolCapabilities.CODE_ROOT_REQUIRED,
    AgentToolCapabilities.CODE_PRIVILEGE_REQUIRED,
    AgentToolCapabilities.CODE_NOTIFICATION_ACCESS_REQUIRED,
    AgentToolCapabilities.CODE_APP_USAGE_ACCESS_REQUIRED,
    AgentToolCapabilities.CODE_LOCATION_PERMISSION_REQUIRED,
    AgentToolCapabilities.CODE_CALENDAR_PERMISSION_REQUIRED -> true
    else -> false
}
