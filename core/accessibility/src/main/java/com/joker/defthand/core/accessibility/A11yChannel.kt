package com.joker.defthand.core.accessibility

/**
 * 无障碍执行通道。
 *
 * - [A11yMode] 通过系统无障碍服务读取节点并执行动作；
 * - [AutomationMode] 通过特权服务的 UiAutomation 读取节点并注入输入事件。
 *
 * 数值会持久化到本地设置，需保持稳定。
 *
 * @param value 持久化数值
 * @param label 展示名称
 * @author Joker.X
 */
sealed class A11yChannel(val value: Int, val label: String) {

    /** 无障碍模式 */
    data object A11yMode : A11yChannel(1, "无障碍")

    /** 自动化模式 */
    data object AutomationMode : A11yChannel(2, "自动化")

    companion object {
        /** 全部执行通道。 */
        val all by lazy { listOf(A11yMode, AutomationMode) }

        /**
         * 按持久化数值查找执行通道。
         *
         * @param value 持久化数值
         * @return 匹配的执行通道，未匹配时返回 [A11yMode]
         * @author Joker.X
         */
        fun findByValue(value: Int): A11yChannel = all.find { it.value == value } ?: A11yMode
    }
}
