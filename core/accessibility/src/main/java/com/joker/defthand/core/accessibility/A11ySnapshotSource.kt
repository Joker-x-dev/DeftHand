package com.joker.defthand.core.accessibility

import com.joker.defthand.core.accessibility.NodeTreeEntry

/**
 * 快照采集所需的节点树能力。
 *
 * 节点树展开依赖系统 `AccessibilityService` 实例，无法通过 Hilt 注入，因此由运行期实现
 * 注册到 [A11ySnapshotSourceRegistry]，数据层只面向本端口，不直接持有具体服务单例。
 *
 * @author Joker.X
 */
interface A11ySnapshotSource {

    /**
     * 展开当前活动窗口的节点树。
     *
     * @return 按层级展开的节点条目；无窗口或无节点时为空列表
     * @author Joker.X
     */
    fun snapshotNodeTree(): List<NodeTreeEntry>

    /**
     * 采集当前活动窗口的全保真节点快照。
     *
     * 与 [snapshotNodeTree] 的文本形态不同，返回值保留选择器可寻址的全部属性，
     * 用于后续在没有无障碍服务时离线试匹配；无窗口时返回 null。
     *
     * @return 快照 JSON 文本，无窗口时返回 null
     * @author Joker.X
     */
    fun snapshotNodeSnapshotJson(): String?
}

/**
 * 快照节点树能力注册表。
 *
 * 由无障碍服务在连接时注册自身、销毁时注销；未注册表示当前没有可用的节点树来源。
 * 数据层通过 [current] 取值，缺失时按「能力不可用」处理，而不是依赖服务是否已连接。
 *
 * @author Joker.X
 */
object A11ySnapshotSourceRegistry {

    @Volatile
    private var source: A11ySnapshotSource? = null

    /** 当前可用的节点树来源，未注册时为 null。 */
    val current: A11ySnapshotSource?
        get() = source

    /**
     * 注册或注销节点树来源。
     *
     * @param source 新的来源；传 null 表示注销
     * @author Joker.X
     */
    fun register(source: A11ySnapshotSource?) {
        this.source = source
    }

    /**
     * 按实例身份注销节点树来源。
     *
     * 只有当前来源仍指向该实例时才清空，避免旧实例销毁清掉新实例的注册。
     *
     * @param source 待注销的来源
     * @author Joker.X
     */
    fun unregister(source: A11ySnapshotSource) {
        if (this.source === source) this.source = null
    }
}
