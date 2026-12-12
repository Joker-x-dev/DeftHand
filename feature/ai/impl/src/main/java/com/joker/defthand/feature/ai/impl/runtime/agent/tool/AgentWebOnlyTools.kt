package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import java.util.Locale

/**
 * 只访问网络、不读取或操作设备界面的工具。
 *
 * 这些工具结果与当前屏幕无关，执行它们既不需要建虚拟屏，也不需要采集设备截图。
 * 判定只依据工具名集合，不解析参数内容，也不猜测页面地址。
 *
 * @author Joker.X
 */
internal object AgentWebOnlyTools {

    /** 共享浏览器操作工具名。 */
    const val BROWSER_USE = "browser_use"

    /** 网页正文读取工具名。 */
    const val FETCH_URL = "fetch_url"

    /** 网页检索工具名。 */
    const val WEB_SEARCH = "web_search"

    /** 网页工具名集合。 */
    val NAMES: Set<String> = setOf(BROWSER_USE, FETCH_URL, WEB_SEARCH)

    /**
     * 判断工具是否只访问网络。
     *
     * @param name 工具名
     * @return 只访问网络时为 true
     * @author Joker.X
     */
    fun contains(name: String): Boolean = name.trim().lowercase(Locale.ROOT) in NAMES
}
