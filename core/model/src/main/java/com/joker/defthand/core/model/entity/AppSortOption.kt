package com.joker.defthand.core.model.entity

import androidx.annotation.StringRes
import com.joker.defthand.core.resource.R

/**
 * 应用列表排序方式。
 *
 * 对应 gkd 的排序选项，供应用列表与订阅「应用规则」标签页共用；
 * `value` 用于持久化在应用设置中。
 *
 * @param value 持久化取值
 * @param labelResId 显示名称资源 ID
 * @author Joker.X
 */
enum class AppSortOption(val value: Int, @StringRes val labelResId: Int) {
    /** 按应用名称排序。 */
    ByAppName(0, R.string.app_sort_name),

    /** 按最近使用时间排序。 */
    ByUsedTime(3, R.string.app_sort_recent_used),

    /** 按最近触发规则时间排序。 */
    ByActionTime(2, R.string.app_sort_recent_trigger),
    ;

    companion object {
        /** 菜单展示顺序。 */
        val objects: List<AppSortOption> = listOf(ByAppName, ByUsedTime, ByActionTime)

        /**
         * 按持久化取值读取排序方式。
         *
         * @param value 持久化取值
         * @return 排序方式，未知取值返回 [ByAppName]
         * @author Joker.X
         */
        fun of(value: Int): AppSortOption = entries.find { it.value == value } ?: ByAppName
    }
}
