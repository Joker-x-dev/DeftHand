package com.joker.defthand.feature.market.api.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * 方案市场功能域路由。
 *
 * @author Joker.X
 */
object MarketRoutes {

    /**
     * 分享到市场页面。
     *
     * 页面只承载「把本地方案提交到市场」的表单，方案正文由分享入口写入进程级分享状态，
     * 路由本身不携带正文，避免把整段 JSON 塞进回退栈。
     *
     * @param mode 方案类型值，用于确定页面标题与提交接口
     * @author Joker.X
     */
    @Serializable
    data class MarketPublish(
        val mode: Int = 0,
    ) : NavKey

    /**
     * 方案详情页面。
     *
     * 规则方案与录制方案共用同一个详情页，方案类型决定读取哪张表的详情接口。
     *
     * @param mode 方案类型值
     * @param id 方案 ID
     * @author Joker.X
     */
    @Serializable
    data class MarketDetail(
        val mode: Int = 0,
        val id: Long = 0,
    ) : NavKey

    /**
     * 我的发布页面。
     *
     * 页面内以标签区分订阅与录制两种方案，各自分页读取本人发布的全部状态记录。
     *
     * @author Joker.X
     */
    @Serializable
    data object MarketMyPublish : NavKey

    /**
     * 方案市场主页面。
     *
     * 从规则模式或录制模式进入时携带初始子标签，页面据此决定先展示哪一类方案。
     *
     * @param tab 初始子标签序号，0 为录制、1 为规则
     * @author Joker.X
     */
    @Serializable
    data class MarketHome(
        val tab: Int = 0,
    ) : NavKey

    /**
     * 方案市场搜索页面。
     *
     * 关键词与结果属于页面即时状态，不进入路由，避免回退栈保存上一次的查询内容。
     *
     * @author Joker.X
     */
    @Serializable
    data object MarketSearch : NavKey

    /**
     * 我的收藏页面。
     *
     * 页面内以标签区分订阅与录制两种方案，各自分页读取当前用户已收藏的方案。
     *
     * @author Joker.X
     */
    @Serializable
    data object MarketFavorite : NavKey


}
