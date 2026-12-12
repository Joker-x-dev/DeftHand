package com.joker.defthand.feature.market.api.preview

import com.joker.defthand.core.model.entity.DictItem
import com.joker.defthand.feature.market.api.model.MarketPlan
import kotlinx.serialization.json.JsonPrimitive

/**
 * 方案市场预览数据。
 *
 * 覆盖规则与录制两种方案以及四种审核状态，供页面与卡片预览使用，不参与运行时请求。
 *
 * @author Joker.X
 */
object MarketPreviewData {

    /** 分类字典预览数据，与线上 marketCategory 字典同构。 */
    val categories: List<DictItem> = listOf(
        DictItem(id = 33, name = "自动跳过", value = JsonPrimitive("自动跳过")),
        DictItem(id = 34, name = "自动点击", value = JsonPrimitive("自动点击")),
        DictItem(id = 35, name = "免广告", value = JsonPrimitive("免广告")),
        DictItem(id = 36, name = "签到任务", value = JsonPrimitive("签到任务")),
        DictItem(id = 37, name = "效率工具", value = JsonPrimitive("效率工具")),
        DictItem(id = 38, name = "其他", value = JsonPrimitive("其他")),
    )

    /** 市场列表预览数据。 */
    val plans: List<MarketPlan> = listOf(
        MarketPlan(
            id = 101,
            name = "美团外卖筛选助手",
            description = "进入指定分类后按评分排序，帮你下单前比较附近餐厅。",
            version = 2,
            category = "效率工具",
            summary = "3 全局 · 13 应用 · 40 规则",
            status = 1,
            authorName = "FlowLab",
            downloadCount = 2100,
            favoriteCount = 88,
            favorited = true,
            updateTime = "2026-10-19 09:20:00",
        ),
        MarketPlan(
            id = 102,
            name = "小红书每日签到",
            description = "固定流程宏，打开小红书后自动完成签到并领取积分。",
            version = 1,
            category = "签到任务",
            status = 1,
            authorName = "momo",
            stepCount = 6,
            durationMs = 12_000,
            downloadCount = 6400,
            favoriteCount = 210,
            favorited = false,
            updateTime = "2026-10-21 21:05:00",
        ),
    )

    /** 我的发布预览数据。 */
    val myPlans: List<MarketPlan> = listOf(
        MarketPlan(
            id = 201,
            name = "开屏广告跳过",
            description = "覆盖常用应用的开屏广告。",
            version = 3,
            category = "自动跳过",
            status = 0,
            stepCount = 5,
            durationMs = 8_000,
            updateTime = "2026-10-22 10:00:00",
        ),
        MarketPlan(
            id = 202,
            name = "每日签到合辑",
            description = "每天打开应用后自动完成签到。",
            version = 1,
            category = "签到任务",
            status = 1,
            stepCount = 9,
            durationMs = 21_000,
            updateTime = "2026-10-15 08:30:00",
        ),
        MarketPlan(
            id = 203,
            name = "弹窗清理",
            description = "处理各类更新提示弹窗。",
            version = 2,
            category = "其他",
            status = 2,
            stepCount = 4,
            durationMs = 6_000,
            reason = "简介与实际步骤不符，请补充说明后重新提交。",
            updateTime = "2026-10-18 19:42:00",
        ),
        MarketPlan(
            id = 204,
            name = "旧版广告规则",
            description = "早期整理的广告规则集合。",
            version = 5,
            category = "免广告",
            status = 3,
            stepCount = 0,
            summary = "1 全局 · 8 应用 · 22 规则",
            updateTime = "2026-09-30 11:10:00",
        ),
    )
}
