package com.joker.defthand.feature.rule.api.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsItemEntity
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.RuleSubsViewEntry

/**
 * 订阅详情预览数据。
 *
 * 提供一组稳定的订阅样本，覆盖完整规则内容与空订阅两种形态，
 * 供订阅详情页面的基本信息、分类、全局规则和应用规则四个面板使用。
 *
 * @author Joker.X
 */
object RuleSubsPreviewData {

    /**
     * 完整订阅样本。
     */
    val fullSubscription: RawSubscription = RawSubscription(
        id = 9L,
        name = "Mrlc的战神—天下无敌",
        version = 152,
        author = "Mrlc",
        checkUpdateUrl = "./gkd.version.json5",
        supportUri = "https://tool.gljlw.com/qq/?qq=1757089",
        categories = listOf(
            RawSubscription.RawCategory(key = 0, name = "开屏广告"),
            RawSubscription.RawCategory(key = 1, name = "青少年模式"),
            RawSubscription.RawCategory(key = 2, name = "更新提示"),
            RawSubscription.RawCategory(key = 3, name = "评价提示"),
            RawSubscription.RawCategory(key = 4, name = "局部广告"),
        ),
        globalGroups = listOf(
            RawSubscription.RawGlobalGroup(
                key = 0,
                name = "全局规则",
                desc = "对所有应用生效的通用规则",
                enable = true,
                rules = listOf(
                    RawSubscription.RawGlobalRule(
                        key = 0,
                        name = "跳过启动广告",
                        matches = listOf("[text*=\"跳过\"][text.length<10]"),
                    ),
                    RawSubscription.RawGlobalRule(
                        key = 1,
                        name = "关闭弹窗",
                        matches = listOf("[text=\"关闭\"]"),
                    ),
                ),
            ),
            RawSubscription.RawGlobalGroup(
                key = 1,
                name = "全局-关闭更新提示",
                desc = "关闭通用更新弹窗",
                enable = false,
                rules = listOf(
                    RawSubscription.RawGlobalRule(
                        key = 0,
                        name = "取消更新",
                        matches = listOf("[text=\"以后再说\"]"),
                    ),
                ),
            ),
        ),
        apps = listOf(
            RawSubscription.RawApp(
                id = "com.tencent.mm",
                name = "微信",
                groups = listOf(
                    RawSubscription.RawAppGroup(
                        key = 1,
                        name = "开屏广告",
                        desc = "微信启动页广告",
                        enable = true,
                        rules = listOf(
                            RawSubscription.RawAppRule(
                                key = 0,
                                name = "跳过",
                                action = "clickNode",
                                matches = listOf("[text*=\"跳过\"]"),
                            ),
                        ),
                    ),
                    RawSubscription.RawAppGroup(
                        key = 2,
                        name = "局部广告-朋友圈",
                        desc = "朋友圈广告",
                        enable = true,
                        rules = emptyList(),
                    ),
                ),
            ),
            RawSubscription.RawApp(
                id = "com.ss.android.ugc.aweme",
                name = "抖音",
                groups = listOf(
                    RawSubscription.RawAppGroup(
                        key = 3,
                        name = "开屏广告-抖音",
                        desc = "抖音开屏",
                        enable = true,
                        rules = emptyList(),
                    ),
                ),
            ),
            RawSubscription.RawApp(
                id = "com.autonavi.minimap",
                name = "高德地图",
                groups = emptyList(),
            ),
        ),
    )

    /**
     * 空订阅样本。
     */
    val emptySubscription: RawSubscription = RawSubscription(
        id = -100L,
        name = "本地订阅",
        version = 0,
    )

    /**
     * 订阅列表样本，覆盖导入订阅与本地订阅两种来源。
     */
    val subscriptionList: List<RawSubscription> = listOf(
        fullSubscription,
        emptySubscription,
    )

    /**
     * 带启用状态的订阅列表样本，供订阅列表页面预览使用。
     */
    val subscriptionEntryList: List<RuleSubsViewEntry> = subscriptionList.mapIndexed { index, subscription ->
        RuleSubsViewEntry(
            subsItem = RuleSubsItemEntity(
                id = subscription.id,
                enable = index == 0,
                order = index,
            ),
            subscription = subscription,
        )
    }
}

/**
 * 订阅详情预览参数提供者。
 *
 * @author Joker.X
 */
class RuleSubsPreviewParameterProvider : PreviewParameterProvider<RawSubscription> {

    /** 完整订阅与空订阅两组预览输入。 */
    override val values: Sequence<RawSubscription>
        get() = sequenceOf(
            RuleSubsPreviewData.fullSubscription,
            RuleSubsPreviewData.emptySubscription,
        )
}

/**
 * 订阅列表预览参数提供者。
 *
 * 订阅列表页展示的是带启用状态的订阅条目，与详情页的单份订阅不同，
 * 因此单独提供一组列表输入，覆盖正常列表与空列表两种形态。
 *
 * @author Joker.X
 */
class RuleSubsListPreviewParameterProvider : PreviewParameterProvider<List<RuleSubsViewEntry>> {

    /** 正常列表与空列表两组预览输入。 */
    override val values: Sequence<List<RuleSubsViewEntry>>
        get() = sequenceOf(
            RuleSubsPreviewData.subscriptionEntryList,
            emptyList(),
        )
}
