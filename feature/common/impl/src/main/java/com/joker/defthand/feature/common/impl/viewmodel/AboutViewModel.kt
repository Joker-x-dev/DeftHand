package com.joker.defthand.feature.common.impl.viewmodel

import com.joker.defthand.feature.common.impl.R
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.common.api.model.AboutLink
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * 关于页面 ViewModel。
 *
 * 页面展示的开发者、项目和相关资源链接由 ViewModel 统一提供，页面只负责渲染和转发点击事件。
 */
@HiltViewModel
class AboutViewModel @Inject constructor() : BaseViewModel() {

    /** 开发者主页链接。 */
    val developerLink: AboutLink = AboutLink(
        title = "Joker.X",
        url = "https://github.com/Joker-x-dev",
        description = "joker.x.dev@gmail.com",
    )

    /** 项目地址链接：应用的两个代码仓库。 */
    val projectLinks: List<AboutLink> = listOf(
        AboutLink(
            title = "GitHub",
            url = "https://github.com/Joker-x-dev/DeftHand",
        ),
        AboutLink(
            title = "Gitee",
            url = "https://gitee.com/Joker-x-dev/DeftHand",
        ),
    )

    /** 相关链接，包含快速开发框架文档。 */
    val resourceLinks: List<AboutLink> = listOf(
        AboutLink(
            title = "",
            titleResId = R.string.about_development_framework,
            url = "https://compose.dusksnow.top",
        ),
    )
}
