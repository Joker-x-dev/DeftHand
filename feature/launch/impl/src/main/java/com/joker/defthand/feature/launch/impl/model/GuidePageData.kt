package com.joker.defthand.feature.launch.impl.model

import android.content.Context
import com.joker.defthand.feature.launch.impl.R
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 引导页页面数据
 *
 * @param title 页面标题
 * @param description 页面描述
 * @param image 插画资源 ID
 * @author Joker.X
 */
data class GuidePageData(
    val title: String,
    val description: String,
    val image: Int
)

/**
 * 引导页数据提供者
 *
 * 引导页只在首次启动时展示，页面内容全部来自字符串资源，便于多语言维护。
 *
 * @author Joker.X
 */
object GuidePageProvider {

    /**
     * 获取所有引导页数据
     *
     * @param context 上下文，用于解析字符串资源
     * @return 引导页数据列表，按展示顺序排列
     * @author Joker.X
     */
    fun getGuidePages(context: Context): List<GuidePageData> = listOf(
        GuidePageData(
            title = context.getString(R.string.guide_page_1_title),
            description = context.getString(R.string.guide_page_1_desc),
            image = CoreRes.drawable.img_guide_ai
        ),
        GuidePageData(
            title = context.getString(R.string.guide_page_2_title),
            description = context.getString(R.string.guide_page_2_desc),
            image = CoreRes.drawable.img_guide_rule
        ),
        GuidePageData(
            title = context.getString(R.string.guide_page_3_title),
            description = context.getString(R.string.guide_page_3_desc),
            image = CoreRes.drawable.img_guide_record
        ),
        GuidePageData(
            title = context.getString(R.string.guide_page_4_title),
            description = context.getString(R.string.guide_page_4_desc),
            image = CoreRes.drawable.img_guide_market
        )
    )
}
