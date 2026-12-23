package com.joker.defthand.feature.rule.impl.editor.domain

import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.SubscriptionDraft

/**
 * 订阅编辑页的完整草稿。
 *
 * [info] 承载订阅基础信息与类别，[globalGroups] 与 [apps] 承载下级规则组和应用；
 * 下级内容同样作为草稿保存，显式保存前不写入仓库。
 *
 * @param info 订阅基础信息与类别草稿
 * @param globalGroups 全局规则组
 * @param apps 应用规则组
 * @author Joker.X
 */
data class SubscriptionEditorDraft(
    val info: SubscriptionDraft = SubscriptionDraft(),
    val globalGroups: List<RawSubscription.RawGlobalGroup> = emptyList(),
    val apps: List<RawSubscription.RawApp> = emptyList(),
) {
    /**
     * 仅对规则组与应用执行草稿变换，保持基础信息与类别原样。
     *
     * @param transform 基于当前规则组与应用生成新正文的变换
     * @return 变换后的草稿
     * @author Joker.X
     */
    fun mutateGroupsAndApps(transform: (RawSubscription) -> RawSubscription): SubscriptionEditorDraft {
        val raw = RawSubscription(
            id = info.id ?: NEW_SUBSCRIPTION_ID,
            name = info.name,
            version = info.version?.toIntOrNull() ?: 1,
            globalGroups = globalGroups,
            apps = apps,
        )
        val next = transform(raw)
        return copy(globalGroups = next.globalGroups, apps = next.apps)
    }

    companion object {
        /** 尚未落库的新订阅占位 ID。 */
        private const val NEW_SUBSCRIPTION_ID = -1L

        /**
         * 从仓库中的订阅正文生成编辑草稿。
         *
         * @param subscription 订阅正文
         * @return 订阅编辑草稿
         * @author Joker.X
         */
        fun from(subscription: RawSubscription): SubscriptionEditorDraft = SubscriptionEditorDraft(
            info = RuleDraftConverter.toSubscriptionDraft(subscription),
            globalGroups = subscription.globalGroups,
            apps = subscription.apps,
        )
    }
}
