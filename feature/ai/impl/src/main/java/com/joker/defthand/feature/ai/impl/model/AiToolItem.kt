package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.impl.state.authTarget

/**
 * 工具列表中的单个工具。
 *
 * [requiredOptions] 是工具参与发布前必须开启的分组开关，由工具目录分区推导；
 * [enabled] 同时取决于分组开关与单工具禁用集合，[implemented] 表示执行层是否接入该工具。
 * [requirement] 是需求注册表中的执行条件，能力提示与当前设备过滤都基于它和当前能力快照推导；
 * [requirementHint]、[authTarget] 与 [visibleOnCurrentDevice] 由能力投影填充，目录布局本身不感知设备能力。
 *
 * @param name 工具名，与工具目录声明一致
 * @param description 面向模型的工具说明
 * @param enabled 是否参与发布
 * @param implemented 执行层是否已接入
 * @param requiredOptions 发布所需的分组开关
 * @param requirement 执行条件声明
 * @param requirementHint 能力不足时的提示，充足时为空
 * @param authTarget 补齐能力对应的授权入口，无可用入口时为空
 * @param visibleOnCurrentDevice 当前设备是否可用
 * @author Joker.X
 */
internal data class AiToolItem(
    val name: String,
    val description: String,
    val enabled: Boolean,
    val implemented: Boolean,
    val requiredOptions: Set<AiToolOption>,
    val requirement: LocalToolRequirement,
    val requirementHint: AiToolRequirementHint? = null,
    val authTarget: AiToolAuthTarget? = null,
    val visibleOnCurrentDevice: Boolean = true,
)
