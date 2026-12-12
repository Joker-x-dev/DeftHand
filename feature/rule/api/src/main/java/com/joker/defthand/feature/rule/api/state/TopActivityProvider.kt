package com.joker.defthand.feature.rule.api.state

import com.joker.defthand.feature.rule.api.model.TopActivity

/**
 * 当前顶层页面提供者。
 *
 * 顶层页面由无障碍事件驱动，运行期实现注册到本宿主，
 * 数据层读取时不再直接依赖规则引擎的运行时状态。
 *
 * @author Joker.X
 */
object TopActivityProvider {

    /** 当前顶层页面，未连接时为默认值。 */
    @Volatile
    var current: TopActivity = TopActivity()
}
