package com.joker.defthand.feature.market.api.state

import com.joker.defthand.feature.market.api.model.MarketMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 分享到市场的进程级草稿状态。
 *
 * 分享入口在打开发布页面前写入草稿，发布页读取后立即消费：方案正文是一整段 JSON，
 * 放进导航参数会让回退栈长期持有大字符串，因此正文只走本状态传递。
 *
 * @author Joker.X
 */
object MarketShareState {

    /**
     * 待发布的方案草稿。
     *
     * @param mode 方案类型
     * @param name 方案默认名称，取自订阅名或宏名
     * @param content 方案正文，规则方案为 JSON5，录制方案为 JSON
     * @param summary 规模摘要文本，规则方案展示全局、应用与规则数量
     * @param macroId 发起分享的本地宏标识，仅录制方案使用
     * @author Joker.X
     */
    data class Draft(
        val mode: MarketMode,
        val name: String,
        val content: String,
        val summary: String,
        val macroId: String? = null,
    )

    private val _draft = MutableStateFlow<Draft?>(null)

    /** 当前待发布的方案草稿，为空表示没有待发布内容。 */
    val draft: StateFlow<Draft?> = _draft.asStateFlow()

    /**
     * 写入待发布的方案草稿。
     *
     * @param draft 方案草稿
     * @author Joker.X
     */
    fun prepare(draft: Draft) {
        _draft.value = draft
    }

    /**
     * 取出并清空方案草稿。
     *
     * @return 方案草稿，没有待发布内容时为空
     * @author Joker.X
     */
    fun consume(): Draft? {
        val current = _draft.value
        _draft.value = null
        return current
    }
}
