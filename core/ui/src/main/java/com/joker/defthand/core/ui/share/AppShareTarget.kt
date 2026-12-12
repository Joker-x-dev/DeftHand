package com.joker.defthand.core.ui.share

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.joker.defthand.core.ui.R
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 应用分享渠道。
 *
 * 枚举同时承载渠道的展示信息与分发目标，分享弹层直接遍历枚举渲染渠道网格，
 * 新增渠道只需补充枚举项、文案与图标，无需改动布局与分发逻辑。
 *
 * 渠道顺序与图标尺寸沿用参考实现的十渠道布局，图标为白色单色矢量图，
 * 绘制在品牌色圆形底上。
 *
 * @param labelRes 渠道名称文案
 * @param brandColor 图标圆形底色，取渠道官方品牌色
 * @param iconRes 白色单色矢量图标
 * @param packageNames 定向分享的候选包名，按顺序尝试；为空表示不做定向分发
 * @author Joker.X
 */
enum class AppShareTarget(
    @StringRes val labelRes: Int,
    val brandColor: Color,
    @DrawableRes val iconRes: Int,
    val packageNames: List<String> = emptyList(),
) {

    /** 微信好友，品牌色 #07C160 为微信官方标志绿。 */
    WECHAT(
        labelRes = CoreRes.string.wechat,
        brandColor = Color(0xFF07C160),
        iconRes = R.drawable.ic_share_wechat,
        packageNames = listOf("com.tencent.mm"),
    ),

    /** QQ，品牌色 #12B7F5 为 QQ 官方标志蓝；未安装 QQ 时回退到 TIM。 */
    QQ(
        labelRes = CoreRes.string.qq,
        brandColor = Color(0xFF12B7F5),
        iconRes = R.drawable.ic_share_qq,
        packageNames = listOf("com.tencent.mobileqq", "com.tencent.tim"),
    ),

    /** 微博，品牌色 #E6162D 为微博官方标志红。 */
    WEIBO(
        labelRes = R.string.share_target_weibo,
        brandColor = Color(0xFFE6162D),
        iconRes = R.drawable.ic_share_weibo,
        packageNames = listOf("com.sina.weibo"),
    ),

    /** 钉钉，品牌色 #0089FF 为钉钉官方标志蓝。 */
    DINGTALK(
        labelRes = R.string.share_target_dingtalk,
        brandColor = Color(0xFF0089FF),
        iconRes = R.drawable.ic_share_dingtalk,
        packageNames = listOf("com.alibaba.android.rimet"),
    ),

    /** 小红书，品牌色 #FF2442 为小红书官方标志红。 */
    XIAOHONGSHU(
        labelRes = R.string.share_target_xiaohongshu,
        brandColor = Color(0xFFFF2442),
        iconRes = R.drawable.ic_share_xiaohongshu,
        packageNames = listOf("com.xingin.xhs"),
    ),

    /** Twitter，品牌色 #1DA1F2 为 Twitter 官方标志蓝。 */
    TWITTER(
        labelRes = R.string.share_target_twitter,
        brandColor = Color(0xFF1DA1F2),
        iconRes = R.drawable.ic_share_twitter,
        packageNames = listOf("com.twitter.android"),
    ),

    /** Facebook，品牌色 #1877F2 为 Facebook 官方标志蓝；未安装主应用时回退到 Lite。 */
    FACEBOOK(
        labelRes = R.string.share_target_facebook,
        brandColor = Color(0xFF1877F2),
        iconRes = R.drawable.ic_share_facebook,
        packageNames = listOf("com.facebook.katana", "com.facebook.lite"),
    ),

    /** 短信，品牌色 #4CAF50 为短信应用的绿色强调。 */
    SMS(
        labelRes = R.string.share_target_sms,
        brandColor = Color(0xFF4CAF50),
        iconRes = R.drawable.ic_share_sms,
    ),

    /** 复制分享文案，品牌色 #FFB300 为复制动作的琥珀色强调。 */
    COPY(
        labelRes = R.string.share_target_copy,
        brandColor = Color(0xFFFFB300),
        iconRes = R.drawable.ic_share_copy,
    ),

    /** 系统分享面板兜底，品牌色 #455A64 为中性蓝灰。 */
    MORE(
        labelRes = R.string.share_target_more,
        brandColor = Color(0xFF455A64),
        iconRes = R.drawable.ic_share_more,
    ),
}
