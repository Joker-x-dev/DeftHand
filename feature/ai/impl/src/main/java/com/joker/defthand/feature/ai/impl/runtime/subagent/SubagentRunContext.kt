package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 主运行向子代理传递的继承上下文。
 *
 * 子代理沿用主运行的模型配置、设备能力快照与工具目录开关：能力快照决定哪些工具可用，
 * 目录开关决定哪些工具分组参与发布。子代理只能在此基础上收窄，不能提升权限，
 * 写入与终端能力由档案另行声明。
 *
 * @param config 主运行的模型配置
 * @param capabilities 主运行的设备能力快照
 * @param catalogOptions 主运行的工具目录开关
 * @author Joker.X
 */
internal data class SubagentRunContext(
    val config: ModelConfig,
    val capabilities: AgentToolCapabilities,
    val catalogOptions: AgentToolCatalogOptions,
)

/**
 * 继承上下文持有者。
 *
 * 工具执行入口拿不到单次运行的输入，因此主运行在受理时把继承上下文发布到本持有者，
 * 子代理执行器按当前快照构造嵌套运行。只保留最近一次发布值：同一时刻只有一个主运行，
 * 并发子代理共享同一份继承上下文。
 *
 * @author Joker.X
 */
@Singleton
internal class SubagentRunContextHolder @Inject constructor() {

    /** 继承上下文状态源。 */
    private val _current = MutableStateFlow<SubagentRunContext?>(null)

    /** 对外暴露的继承上下文，未开始运行时为 null。 */
    val current: StateFlow<SubagentRunContext?> = _current.asStateFlow()

    /**
     * 发布继承上下文。
     *
     * @param context 继承上下文，null 表示清空
     * @author Joker.X
     */
    fun publish(context: SubagentRunContext?) {
        _current.value = context
    }
}
