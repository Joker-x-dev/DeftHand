package com.joker.defthand.feature.market.api.model

import kotlinx.serialization.Serializable

/**
 * 方案市场方案类型。
 *
 * 规则方案与录制方案后端分表存储、分接口发布，两者只在市场列表层合并展示。
 *
 * @param value 与后端约定的类型值
 * @author Joker.X
 */
enum class MarketMode(val value: Int) {
    /** 规则方案，正文为 JSON5。 */
    RULE(0),

    /** 录制方案，正文为 JSON。 */
    RECORD(1),
    ;

    companion object {

        /**
         * 按类型值查找方案类型。
         *
         * @param value 类型值
         * @return 匹配的方案类型，未知值回落为规则方案
         * @author Joker.X
         */
        fun fromValue(value: Int): MarketMode = entries.firstOrNull { it.value == value } ?: RULE
    }
}

/**
 * 方案市场方案状态。
 *
 * 状态由审核流程驱动：待审核经审核通过后上架，拒绝或作者下架后不再出现在市场列表。
 *
 * @param value 与后端约定的状态值
 * @author Joker.X
 */
enum class MarketStatus(val value: Int) {
    /** 待审核。 */
    PENDING(0),

    /** 已上架。 */
    ONLINE(1),

    /** 已拒绝。 */
    REJECTED(2),

    /** 已下架。 */
    OFFLINE(3),
    ;

    companion object {

        /**
         * 按状态值查找方案状态。
         *
         * @param value 状态值
         * @return 匹配的方案状态，未知值回落为待审核
         * @author Joker.X
         */
        fun fromValue(value: Int): MarketStatus = entries.firstOrNull { it.value == value } ?: PENDING
    }
}

/**
 * 市场方案。
 *
 * 规则方案与录制方案共用本模型：规则方案使用 [summary] 描述规模，录制方案使用
 * [targetApp]、[targetAppName]、[stepCount] 与 [durationMs] 描述适用应用与录制规模。
 * 方案正文不随本模型下发，需要正文时单独请求下载接口。
 *
 * @param id 方案 ID
 * @param name 方案名称
 * @param description 方案简介
 * @param version 正文版本号，用于本地检查更新
 * @param category 分类，取字典 marketCategory 的文本
 * @param summary 规模摘要文本，仅规则方案使用
 * @param targetApp 适用应用包名，仅录制方案使用
 * @param targetAppName 适用应用名称，仅录制方案使用
 * @param stepCount 步骤数，仅录制方案使用
 * @param durationMs 录制总时长（毫秒），仅录制方案使用
 * @param status 方案状态
 * @param authorUserId 作者用户 ID
 * @param authorName 作者昵称
 * @param downloadCount 下载数
 * @param favoriteCount 收藏数
 * @param reportCount 举报数
 * @param favorited 当前用户是否已收藏
 * @param reason 最近一次审核意见，仅本人发布列表返回
 * @param auditTime 最近一次审核时间，仅本人发布列表返回
 * @param createTime 创建时间
 * @param updateTime 更新时间
 * @author Joker.X
 */
@Serializable
data class MarketPlan(
    val id: Long = 0,
    val name: String = "",
    val description: String? = null,
    val version: Int = 1,
    val category: String? = null,
    val summary: String? = null,
    val targetApp: String? = null,
    val targetAppName: String? = null,
    val stepCount: Int = 0,
    val durationMs: Long = 0,
    val status: Int = 0,
    val authorUserId: Long = 0,
    val authorName: String? = null,
    val downloadCount: Int = 0,
    val favoriteCount: Int = 0,
    val reportCount: Int = 0,
    val favorited: Boolean = false,
    val reason: String? = null,
    val auditTime: String? = null,
    val createTime: String? = null,
    val updateTime: String? = null,
) {

    /** 方案状态枚举。 */
    val statusEnum: MarketStatus
        get() = MarketStatus.fromValue(status)

    /** 录制总时长换算的秒数，向上取整，避免有步骤的录制显示为 0 秒。 */
    val durationSeconds: Int
        get() = ((durationMs + 999L) / 1_000L).toInt()
}

/**
 * 就地更新列表中指定方案的收藏状态与收藏数。
 *
 * 收藏切换先在本地列表生效，服务端确认或失败回滚时复用本函数，保证列表项展示与状态一致。
 *
 * @param planId 方案 ID
 * @param favorited 收藏状态
 * @param favoriteCount 收藏数
 * @return 更新后的列表；列表中不存在该方案时保持原样
 * @author Joker.X
 */
fun List<MarketPlan>.withFavoriteState(
    planId: Long,
    favorited: Boolean,
    favoriteCount: Int,
): List<MarketPlan> = map { plan ->
    if (plan.id == planId) {
        plan.copy(favorited = favorited, favoriteCount = favoriteCount)
    } else {
        plan
    }
}
