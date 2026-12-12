package com.joker.defthand.feature.ai.impl.runtime.subagent

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 子代理活动登记表。
 *
 * 对外暴露当前进程内全部子代理运行的活动快照，按子代理标识索引：运行中的快照随事件流刷新，
 * 结束后保留终态便于回看。页面与诊断入口只订阅 [snapshots]，不接触执行器内部状态。
 *
 * 读取方拿到的是不可变映射副本，登记与读取可以并发发生。
 *
 * @author Joker.X
 */
@Singleton
internal class SubagentActivityRegistry @Inject constructor() {

    /** 快照状态源。 */
    private val _snapshots = MutableStateFlow<Map<String, SubagentActivitySnapshot>>(emptyMap())

    /** 对外暴露的快照映射，顺序即登记顺序。 */
    val snapshots: StateFlow<Map<String, SubagentActivitySnapshot>> = _snapshots.asStateFlow()

    /**
     * 写入或刷新一个子代理快照。
     *
     * @param snapshot 活动快照
     * @author Joker.X
     */
    fun publish(snapshot: SubagentActivitySnapshot) {
        _snapshots.value = _snapshots.value + (snapshot.subagentId to snapshot)
    }

    /**
     * 读取指定子代理的快照。
     *
     * @param subagentId 子代理运行标识
     * @return 活动快照，未登记时为 null
     * @author Joker.X
     */
    fun snapshotOf(subagentId: String): SubagentActivitySnapshot? = _snapshots.value[subagentId]

    /**
     * 清除指定子代理的快照。
     *
     * @param subagentId 子代理运行标识
     * @author Joker.X
     */
    fun remove(subagentId: String) {
        if (subagentId !in _snapshots.value) return
        _snapshots.value = _snapshots.value - subagentId
    }
}
