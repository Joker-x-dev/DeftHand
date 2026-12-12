package com.joker.defthand.feature.rule.api.model

import androidx.annotation.StringRes
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 规则组排序方式。
 *
 * 对应 gkd 的规则组排序选项，供应用规则组配置页使用；`value` 用于持久化在应用设置中。
 *
 * @param value 持久化取值
 * @param labelResId 显示名称资源 ID
 * @author Joker.X
 */
enum class RuleSortOption(val value: Int, @StringRes val labelResId: Int) {
    /** 按订阅内原始顺序排列。 */
    ByDefault(0, RuleRes.string.rule_sort_default),

    /** 按最近触发时间排序，未触发过的排在最后。 */
    ByActionTime(1, CoreRes.string.app_sort_recent_trigger),

    /** 按规则组名称排序。 */
    ByRuleName(2, RuleRes.string.rule_sort_name),
    ;

    companion object {
        /** 菜单展示顺序。 */
        val objects: List<RuleSortOption> = listOf(ByDefault, ByActionTime, ByRuleName)

        /**
         * 按持久化取值读取排序方式。
         *
         * @param value 持久化取值
         * @return 排序方式，未知取值返回 [ByDefault]
         * @author Joker.X
         */
        fun of(value: Int): RuleSortOption = entries.find { it.value == value } ?: ByDefault
    }
}
