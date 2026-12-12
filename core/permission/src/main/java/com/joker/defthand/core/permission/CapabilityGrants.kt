package com.joker.defthand.core.permission

import androidx.compose.runtime.Immutable

/**
 * 一组能力在某次判定下的授权结果快照。
 *
 * 权限弹层与模式校验共用同一份判定结果，避免两处各自探测系统权限导致
 * 「弹层显示已就绪、入口仍判定缺失」的不一致。
 *
 * @param granted 能力到授权结果的映射；未包含的能力视为未授权
 * @author Joker.X
 */
@Immutable
data class CapabilityGrants(
    val granted: Map<Capability, Boolean>,
) {

    /**
     * 查询单个能力的授权结果。
     *
     * @param capability 目标能力
     * @return 已授权时返回 true，未包含在快照中同样返回 false
     * @author Joker.X
     */
    operator fun get(capability: Capability): Boolean = granted[capability] == true

    /**
     * 判断指定能力是否全部已授权。
     *
     * @param capabilities 待判断的能力集合
     * @return 全部已授权时返回 true，集合为空时返回 true
     * @author Joker.X
     */
    fun isReady(capabilities: Collection<Capability>): Boolean =
        capabilities.all { granted[it] == true }

    companion object {

        /** 不含任何能力的空快照。 */
        val Empty = CapabilityGrants(emptyMap())
    }
}
