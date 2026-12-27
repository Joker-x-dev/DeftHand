package com.joker.defthand.feature.launch.impl.model

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.joker.defthand.feature.launch.impl.R
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 引导顺序与图文资源，在组合时按当前语言解析。
 * @param title 标题
 * @param description 功能简介
 * @param image 主题插画
 */
internal enum class GuidePageData(
    @StringRes val title: Int,
    @StringRes val description: Int,
    @DrawableRes val image: Int,
) {
    /** 手写问候。 */
    Welcome(R.string.guide_welcome, R.string.guide_intro, CoreRes.drawable.ic_logo),
    /** 智能操作。 */
    Assistant(R.string.guide_page_1_title, R.string.guide_page_1_desc, CoreRes.drawable.img_guide_ai),
    /** 条件规则。 */
    Rules(R.string.guide_page_2_title, R.string.guide_page_2_desc, CoreRes.drawable.img_guide_rule),
    /** 录制回放。 */
    Record(R.string.guide_page_3_title, R.string.guide_page_3_desc, CoreRes.drawable.img_guide_record),
    /** 分享与发现。 */
    Market(R.string.guide_page_4_title, R.string.guide_page_4_desc, CoreRes.drawable.img_guide_market),
}
