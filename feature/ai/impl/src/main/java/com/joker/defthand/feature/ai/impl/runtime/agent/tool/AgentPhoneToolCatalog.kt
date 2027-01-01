package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.impl.model.BuiltinTool
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 手机专属工具目录。
 *
 * 声明当前上下文、应用检索、应用启动、画面呈现与 URI 交给外部应用处理工具的 Schema。参数名、必填项、
 * 枚举值与默认值取自 Eta 同名工具，模型侧调用契约保持一致。
 *
 * 执行侧依赖 Android 应用控制器、时间与最近位置读取、虚拟屏呈现通道；[present_to_user] 依赖 DeftHand 尚未
 * 具备的虚拟屏画面移交能力，目录仅声明工具定义与调用契约。
 *
 * @author Joker.X
 */
internal class AgentPhoneToolCatalog : AgentToolCatalogSection {

    /** 分区类别。 */
    override val category: AgentToolCategory = AgentToolCategory.PHONE

    /**
     * 列出手机专属工具条目。
     *
     * @param options 目录开关，手机工具不参与分组开关
     * @param capabilities 当前设备能力快照，手机工具不按其收窄
     * @return 手机专属工具条目列表
     * @author Joker.X
     */
    override fun descriptors(
        options: AgentToolCatalogOptions,
        capabilities: AgentToolCapabilities,
    ): List<AgentToolDescriptor> = listOf(
        agentToolDescriptor(
            name = BuiltinTool.GET_CURRENT_CONTEXT,
            description = "获取手机当前时间、时区和最近系统位置；涉及现在、今天、明天或所在位置时调用。",
        ),
        agentToolDescriptor(
            name = BuiltinTool.SEARCH_APPS,
            description = DESCRIPTION_SEARCH_APPS,
            properties = linkedMapOf(
                "query" to AgentToolSchema.text("应用名或包名片段，例如 QQ、微信、com.tencent。"),
                "include_system" to AgentToolSchemaExtensions.boolean("是否包含系统应用，默认 false。"),
                "limit" to AgentToolSchemaExtensions.integer("最多返回 1 到 20 个结果，默认 10。"),
            ),
            required = listOf("query"),
        ),
        agentToolDescriptor(
            name = BuiltinTool.LAUNCH_APP,
            description = DESCRIPTION_LAUNCH_APP,
            properties = linkedMapOf(
                "package_name" to AgentToolSchema.text("精确 Android 包名，例如 com.tencent.mobileqq。"),
                "app_name" to AgentToolSchema.text("应用显示名，例如 QQ。"),
                "display" to AgentToolSchemaExtensions.enumStringWithDefault(
                    "auto",
                    "启动目标画布：auto（默认，跨应用任务优先在后台虚拟屏执行，不打断用户当前主屏）、" +
                        "virtual（显式在后台虚拟屏启动）、main（显式在物理主屏前台打开）。",
                    "auto",
                    "virtual",
                    "main",
                ),
            ),
        ),
        agentToolDescriptor(
            name = BuiltinTool.PRESENT_TO_USER,
            description = DESCRIPTION_PRESENT_TO_USER,
            properties = linkedMapOf(
                "reason" to AgentToolSchema.text(
                    "可选，向用户呈现画面的简短原因，例如“已到达支付确认页”。",
                ),
            ),
        ),
        agentToolDescriptor(
            name = BuiltinTool.OPEN_URI,
            description = DESCRIPTION_OPEN_URI,
            properties = linkedMapOf(
                "uri" to AgentToolSchema.text("确定有效、可由系统处理的 URI。"),
            ),
            required = listOf("uri"),
        ),
    )

    /** 手机专属工具面向模型的用途说明。 */
    private companion object {

        /** 应用检索。 */
        const val DESCRIPTION_SEARCH_APPS =
            "搜索手机上已安装的 Android 应用，返回应用名和包名。打开应用前如果不确定包名，先调用这个工具。"

        /** 启动应用。 */
        const val DESCRIPTION_LAUNCH_APP =
            "启动一个已安装 Android 应用。优先提供 package_name；只有应用名时允许模糊匹配，匹配多个会返回候选而不会启动。" +
                "ok=true 表示启动请求已提交；launch_status=window_observed 才表示已在目标画布观察到应用窗口，" +
                "unconfirmed 时先 observe_screen 确认，不要直接重复启动。"

        /** 呈现给用户。 */
        const val DESCRIPTION_PRESENT_TO_USER =
            "将后台虚拟屏中已经准备就绪的应用画面无缝放大并移交到物理主屏前台，供用户直接查看、完成验证或确认付款。" +
                "当任务在虚拟屏内已完成前置操作、到达收银台/二维码/结果页，或遇到安全窗口需要用户本人操作时调用。"

        /** 打开 URI。 */
        const val DESCRIPTION_OPEN_URI =
            "把一个确定有效的 URI 显式交给 Android 外部应用处理，例如 https、tel、geo 或应用 deep link。" +
                "它不用于读取网页或网页交互。不要编造 URI。"
    }
}
