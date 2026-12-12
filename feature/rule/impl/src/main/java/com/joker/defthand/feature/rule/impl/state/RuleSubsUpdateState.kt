package com.joker.defthand.feature.rule.impl.state

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 规则订阅更新状态。
 *
 * 订阅是否存在新版本只有真正发起检查后才知道，本地订阅索引并不保存该结果。
 * 这里缓存最近一次检查中「发现新版本」的订阅标识，供规则首页等页面直接读取，
 * 避免页面自行发起网络请求；没有检查过时为空集合，页面不展示更新标记。
 *
 * @author Joker.X
 */
object RuleSubsUpdateState {

    private val _availableIds = MutableStateFlow<Set<Long>>(emptySet())

    /** 最近一次检查中发现新版本的订阅标识集合。 */
    val availableIds: StateFlow<Set<Long>> = _availableIds.asStateFlow()

    /**
     * 写入一次检查结果。
     *
     * @param ids 发现新版本的订阅标识集合
     * @author Joker.X
     */
    fun update(ids: Set<Long>) {
        _availableIds.value = ids
    }

    /**
     * 清除缓存的检查结果。
     *
     * 订阅被删除或用户已应用更新后调用，避免页面继续展示过期的更新标记。
     *
     * @author Joker.X
     */
    fun clear() {
        _availableIds.value = emptySet()
    }
}
