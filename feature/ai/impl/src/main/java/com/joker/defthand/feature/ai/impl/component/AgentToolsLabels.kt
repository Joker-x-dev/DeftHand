package com.joker.defthand.feature.ai.impl.component

import androidx.annotation.StringRes
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentToolCategory
import com.joker.defthand.feature.ai.impl.model.AiToolRequirementHint

/**
 * 分区标题文案资源。
 *
 * @param category 分区类别
 * @return 字符串资源 id
 * @author Joker.X
 */
@StringRes
internal fun toolGroupTitle(category: AgentToolCategory): Int = when (category) {
    AgentToolCategory.SCREEN -> AiImplRes.string.ai_tools_group_screen
    AgentToolCategory.GESTURE -> AiImplRes.string.ai_tools_group_gesture
    AgentToolCategory.TEXT_SYSTEM -> AiImplRes.string.ai_tools_group_text_system
    AgentToolCategory.DEVICE_DIRECT -> AiImplRes.string.ai_tools_group_device_direct
    AgentToolCategory.DEVICE_SENSITIVE_READ -> AiImplRes.string.ai_tools_group_device_sensitive_read
    AgentToolCategory.DEVICE_SENSITIVE_ACTION -> AiImplRes.string.ai_tools_group_device_sensitive_action
    AgentToolCategory.WEB -> AiImplRes.string.ai_tools_group_web
    AgentToolCategory.BROWSER -> AiImplRes.string.ai_tools_group_browser
    AgentToolCategory.FILE -> AiImplRes.string.ai_tools_group_file
    AgentToolCategory.PHONE -> AiImplRes.string.ai_tools_group_phone
    AgentToolCategory.MEMORY -> AiImplRes.string.ai_tools_group_memory
    AgentToolCategory.AUTOMATION -> AiImplRes.string.ai_tools_group_automation
    AgentToolCategory.SKILL -> AiImplRes.string.ai_tools_group_skill
    AgentToolCategory.NOTIFICATION -> AiImplRes.string.ai_tools_group_notification
    AgentToolCategory.SUBAGENT -> AiImplRes.string.ai_tools_group_subagent
    AgentToolCategory.IMAGE_GEN -> AiImplRes.string.ai_tools_group_image_gen
    AgentToolCategory.SCHEDULED -> AiImplRes.string.ai_scheduled_title
}

/**
 * 能力提示文案资源。
 *
 * @param hint 能力提示
 * @return 字符串资源 id
 * @author Joker.X
 */
@StringRes
internal fun requirementHintText(hint: AiToolRequirementHint): Int = when (hint) {
    AiToolRequirementHint.PRIVILEGE -> AiImplRes.string.impl_ai_tools_requirement_privilege
    AiToolRequirementHint.UNSUPPORTED -> AiImplRes.string.impl_ai_tools_requirement_unsupported
    AiToolRequirementHint.UNIMPLEMENTED -> AiImplRes.string.impl_ai_tools_requirement_unimplemented
    AiToolRequirementHint.ROOT_REQUIRED -> AiImplRes.string.ai_tools_requirement_root
    AiToolRequirementHint.PRIVILEGE_OPTIONAL -> AiImplRes.string.impl_tools_requirement_privilege_optional
    AiToolRequirementHint.ACCESSIBILITY -> AiImplRes.string.ai_tools_requirement_accessibility
    AiToolRequirementHint.NOTIFICATION_ACCESS -> AiImplRes.string.ai_tools_requirement_notification
    AiToolRequirementHint.USAGE_ACCESS -> AiImplRes.string.ai_tools_requirement_usage
    AiToolRequirementHint.LOCATION_ACCESS -> AiImplRes.string.ai_tools_requirement_location
    AiToolRequirementHint.CALENDAR_ACCESS -> AiImplRes.string.ai_tools_requirement_calendar
    AiToolRequirementHint.COLOROS_ONLY -> AiImplRes.string.ai_tools_requirement_coloros
}