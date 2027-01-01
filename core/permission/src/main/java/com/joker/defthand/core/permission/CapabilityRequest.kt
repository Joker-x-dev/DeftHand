package com.joker.defthand.core.permission

/**
 * 功能授权需求。每条路径内的能力必须全部具备，路径顺序表示优先级。
 * @param paths 按最小授权原则排列的备选路径
 * @param optional 可选增强，不参与放行判断
 */
data class CapabilityRequest(
    val paths: List<Set<Capability>>,
    val optional: Set<Capability> = emptySet(),
) {
    init {
        require(paths.isNotEmpty()) { "至少需要一条执行路径" }
    }

    /** 需要订阅的能力集合。 */
    val observed: Set<Capability> = paths.flatten().toSet() + optional

    /**
     * 获取首条完整可用的执行路径。
     * @param grants 本轮授权快照
     * @return 可执行路径，缺少必需授权时为空引用
     */
    fun resolve(grants: CapabilityGrants): Set<Capability>? = paths.firstOrNull(grants::isReady)

    /**
     * 选取未满足项最少的路径，避免同时索取多条路径的权限。
     * @param grants 本轮授权快照
     * @return 建议开通的单条路径
     */
    fun suggested(grants: CapabilityGrants): Set<Capability> =
        paths.minBy { path -> path.count { !grants[it] } }

    companion object {
        /**
         * 构造全部必需的单路径请求。
         * @param required 必需能力
         * @param optional 可选增强
         * @return 去重的授权请求
         */
        fun all(required: Collection<Capability>, optional: Collection<Capability> = emptyList()) =
            CapabilityRequest(listOf(required.toSet()), optional.toSet() - required.toSet())
    }
}
