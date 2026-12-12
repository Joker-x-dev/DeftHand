package com.joker.defthand.feature.market.api.util

import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.record.api.model.RecordMacro

/**
 * 本地内容的市场来源解析。
 *
 * 只有从市场下载或发布过的本地内容才带有市场方案标识：
 * 订阅正文保存了市场方案原文地址，宏保存了发布时的来源信息。
 * 分享到市场时据此判断应该更新已有方案还是发布新方案。
 *
 * @author Joker.X
 */
object MarketPublishSource {

    /** 市场规则方案原文地址中的方案标识匹配规则。 */
    private val RULE_PLAN_ID = Regex("""market/rule/raw\?id=(\d+)""")

    /**
     * 读取订阅对应的市场方案标识。
     *
     * @param subscription 本地订阅正文
     * @return 市场方案 ID，未发布过的订阅为空
     * @author Joker.X
     */
    fun rulePlanId(subscription: RawSubscription): Long? {
        val url = subscription.updateUrl?.takeIf { it.isNotBlank() }
            ?: subscription.checkUpdateUrl?.takeIf { it.isNotBlank() }
            ?: return null
        return RULE_PLAN_ID.find(url)?.groupValues?.getOrNull(1)?.toLongOrNull()
    }

    /**
     * 读取录制宏对应的市场方案标识。
     *
     * @param macro 本地录制宏
     * @return 市场方案 ID，本地录制的宏为空
     * @author Joker.X
     */
    fun recordPlanId(macro: RecordMacro): Long? = macro.source?.planId
}
