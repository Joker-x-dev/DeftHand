package com.joker.defthand.feature.main.api.preview

import com.joker.defthand.feature.ai.api.model.AiConversation
import java.time.LocalDate
import java.time.ZoneId

/**
 * 侧边抽屉会话条目的预览静态数据。
 *
 * 抽屉与 AI 会话条目组件都需要一组稳定的会话样本：前者验证抽屉内的整体留白与分组，
 * 后者验证条目的选中态、分支标识与标题截断，因此集中在此，不重复定义在页面文件里。
 *
 * @author Joker.X
 */
object AiSidebarPreviewData {

    /**
     * 计算指定天数前的本地时间戳，固定在当天中午，保证按自然日分组的结果稳定。
     *
     * @param days 距今天数
     * @return 对应日期的本地时间戳
     */
    private fun daysAgo(days: Long): Long =
        LocalDate.now().minusDays(days).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** 预览用会话样本：覆盖置顶、今天、昨天、过去 7 天、过去 30 天、更早月份与分支标识，末条使用超长标题验证单行截断。 */
    val conversations = listOf(
        AiConversation(
            id = "preview-pinned",
            title = "关闭所有后台应用",
            createdAt = daysAgo(0) - 3_600_000L,
            updatedAt = daysAgo(0),
            pinnedAt = daysAgo(0) + 600_000L,
            preview = "已清理后台应用",
        ),
        AiConversation(
            id = "preview-1",
            title = "把手机亮度调到最低",
            createdAt = daysAgo(0) - 3_600_000L,
            updatedAt = daysAgo(0) - 3_600_000L,
            preview = "已把系统亮度调整为 0%",
        ),
        AiConversation(
            id = "preview-branch",
            title = "打开微信给妈妈发消息",
            createdAt = daysAgo(0) - 7_200_000L,
            updatedAt = daysAgo(0) - 7_200_000L,
            preview = "消息已发送",
            parentConversationId = "preview-1",
        ),
        AiConversation(
            id = "preview-yesterday",
            title = "订明早七点的闹钟",
            createdAt = daysAgo(1) - 600_000L,
            updatedAt = daysAgo(1),
            preview = "已设置闹钟",
        ),
        AiConversation(
            id = "preview-7-days",
            title = "查询明天的天气",
            createdAt = daysAgo(3) - 600_000L,
            updatedAt = daysAgo(3),
            preview = "明天晴转多云",
        ),
        AiConversation(
            id = "preview-30-days",
            title = "整理相册截图",
            createdAt = daysAgo(15) - 600_000L,
            updatedAt = daysAgo(15),
            preview = "已整理 12 张截图",
        ),
        AiConversation(
            id = "preview-old",
            title = "打开抖音，点击搜索，进入搜索页面，输入王者荣耀，进行搜索",
            createdAt = daysAgo(70) - 600_000L,
            updatedAt = daysAgo(70),
            preview = "已在抖音搜索王者荣耀",
        ),
    )
}
