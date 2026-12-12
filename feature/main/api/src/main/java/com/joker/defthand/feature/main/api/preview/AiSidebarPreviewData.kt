package com.joker.defthand.feature.main.api.preview

import com.joker.defthand.feature.ai.api.model.AiConversation

/**
 * 侧边抽屉会话条目的预览静态数据。
 *
 * 抽屉与 AI 会话条目组件都需要一组稳定的会话样本：前者验证抽屉内的整体留白，
 * 后者验证条目的选中态与标题截断，因此集中在此，不重复定义在页面文件里。
 *
 * @author Joker.X
 */
object AiSidebarPreviewData {

    /** 预览使用的固定基准时间，取常量以保证预览渲染稳定。 */
    private const val NOW = 1_760_000_000_000L

    /** 预览用会话样本：首条会话为当前选中，末条会话使用超长标题验证单行截断。 */
    val conversations = listOf(
        AiConversation(
            id = "preview-1",
            title = "把手机亮度调到最低",
            createdAt = NOW - 60_000L * 30,
            updatedAt = NOW - 60_000L * 3,
            preview = "已把系统亮度调整为 0%",
        ),
        AiConversation(
            id = "preview-2",
            title = "打开微信给妈妈发消息",
            createdAt = NOW - 60_000L * 120,
            updatedAt = NOW - 60_000L * 45,
            preview = "消息已发送",
        ),
        AiConversation(
            id = "preview-3",
            title = "打开抖音，点击搜索，进入搜索页面，输入王者荣耀，进行搜索",
            createdAt = NOW - 60_000L * 240,
            updatedAt = NOW - 60_000L * 90,
            preview = "已在抖音搜索王者荣耀",
        ),
    )
}
