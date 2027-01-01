package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.impl.model.BuiltinTool
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 浏览器工具目录。
 *
 * 声明共享离屏 Agent 浏览器工具的 Schema。参数名、必填项、枚举值与默认值取自 Eta 同名工具，
 * 模型侧调用契约保持一致。
 *
 * 分组开关 [AgentToolCatalogOptions.browserTools] 关闭时整个分区不参与发布。
 * 执行侧由共享 WebView 会话提供：页面可离屏执行脚本与截图，也可以在浏览器页面挂载供用户查看。
 *
 * @author Joker.X
 */
internal class AgentBrowserToolCatalog : AgentToolCatalogSection {

    /** 分区类别。 */
    override val category: AgentToolCategory = AgentToolCategory.BROWSER

    /**
     * 列出浏览器工具条目。
     *
     * @param options 目录开关，关闭浏览器分组时返回空列表
     * @param capabilities 当前设备能力快照，浏览器工具不按其收窄
     * @return 浏览器工具条目列表
     * @author Joker.X
     */
    override fun descriptors(
        options: AgentToolCatalogOptions,
        capabilities: AgentToolCapabilities,
    ): List<AgentToolDescriptor> {
        if (!options.browserTools) return emptyList()
        return listOf(
            agentToolDescriptor(
                name = BuiltinTool.BROWSER_USE,
                description = DESCRIPTION_BROWSER_USE,
                properties = linkedMapOf(
                    "action" to AgentToolSchema.enumString(
                        "本次唯一执行的浏览器动作。",
                        "navigate",
                        "search",
                        "get_readable",
                        "get_text",
                        "find_elements",
                        "click",
                        "type",
                        "scroll",
                        "screenshot",
                        "get_page_info",
                        "go_back",
                        "go_forward",
                        "reload",
                        "wait_for_selector",
                    ),
                    "query" to AgentToolSchema.text("search 要搜索的关键词。"),
                    "url" to AgentToolSchema.text("navigate 要访问的 URL。"),
                    "selector" to AgentToolSchema.text(
                        "click、type、get_text、find_elements 或 wait_for_selector 使用的 CSS selector。",
                    ),
                    "text" to AgentToolSchema.text(
                        "type 要输入的文本。只会发送给工具，不会显示在运行摘要中。",
                    ),
                    "submit" to AgentToolSchemaExtensions.boolean("type 输入后是否提交所在表单，默认 false。"),
                    "coordinate_x" to AgentToolSchemaExtensions.integer(
                        "click 或 type 的视口 X 坐标，和 coordinate_y 一起使用。",
                    ),
                    "coordinate_y" to AgentToolSchemaExtensions.integer(
                        "click 或 type 的视口 Y 坐标，和 coordinate_x 一起使用。",
                    ),
                    "amount" to AgentToolSchemaExtensions.integer("scroll 的滚动像素量。"),
                    "direction" to AgentToolSchema.enumString(
                        "scroll 的滚动方向。",
                        "up",
                        "down",
                    ),
                    "offset" to AgentToolSchemaExtensions.integer(
                        "get_readable 或 get_text 的文本起始偏移，默认 0。",
                    ),
                    "max_chars" to AgentToolSchemaExtensions.integer(
                        "get_readable 或 get_text 最多返回的文本字符数。",
                    ),
                    "read_image" to AgentToolSchemaExtensions.boolean(
                        "screenshot 时是否把截图附给模型直接查看，默认 true。",
                    ),
                    "timeout_ms" to AgentToolSchemaExtensions.integer(
                        "navigate 或 wait_for_selector 的超时毫秒数。",
                    ),
                ),
                // action 可省略：只给 query 时按 search 处理，兼容模型自然输出。
                required = emptyList(),
            ),
        )
    }

    /** 浏览器工具面向模型的用途说明。 */
    private companion object {

        /** 离屏浏览器操作。 */
        const val DESCRIPTION_BROWSER_USE =
            "操作 DeftHand 共享的离屏 Agent 浏览器，不会切换到外部浏览器。一次调用只执行一个 action；" +
                "网页浏览通常先 navigate，再用 get_readable 提取正文，或用 find_elements 查找可交互元素。" +
                "需要把 URI 显式交给外部应用时使用 open_uri。"
    }
}
