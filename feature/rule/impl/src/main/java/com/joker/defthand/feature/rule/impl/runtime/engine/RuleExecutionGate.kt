package com.joker.defthand.feature.rule.impl.runtime.engine

import com.joker.defthand.feature.rule.api.model.RuleSettings

/**
 * 按执行时的通道与设置决定是否处理事件、查询节点或派发动作。
 *
 * @param settings 当前规则设置
 * @param effective 当前通道是否有效
 * @param hasRules 全部应用及全局范围内是否存在可执行规则
 * @param blocked 当前应用是否被「局部关闭」屏蔽
 */
internal class RuleExecutionGate(
    private val settings: () -> RuleSettings,
    private val effective: () -> Boolean,
    private val hasRules: () -> Boolean,
    private val blocked: () -> Boolean = { false },
) {
    /** 仅允许规则运行时进入引擎队列。 */
    val eventsEnabled: Boolean get() = settings().enableAutomator && effective()

    /** 节点与动作使用同一门控；延迟任务不得复用调度时的判定结果。 */
    val matchingEnabled: Boolean get() {
        val current = settings()
        return current.enableAutomator && current.enableMatch && effective() && hasRules() && !blocked()
    }

    /**
     * 仅在执行权限仍然有效时取得节点或执行动作。
     *
     * @param block 受保护的操作
     * @return 操作结果，权限失效时为 null
     */
    inline fun <T> ifMatching(block: () -> T): T? = if (matchingEnabled) block() else null
}
