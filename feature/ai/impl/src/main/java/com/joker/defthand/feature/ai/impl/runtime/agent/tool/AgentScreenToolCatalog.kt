package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.impl.model.BuiltinTool
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema

/**
 * 屏幕观察与 GUI 操作权工具目录。
 *
 * 声明 [AgentToolCategory.SCREEN] 下的两个基础工具：`observe_screen` 采集当前界面并登记观察快照，
 * `release_gui` 结束手机操作阶段并失效旧观察。参数名、默认值与上下界取自 Eta 的
 * `AgentContextAppToolCatalog`，模型侧调用契约保持一致。
 *
 * 两个工具不参与分组开关：界面观察是所有节点动作的入口，关闭后模型无法取得 `observation_id`，
 * 手势类工具会整体失效。执行侧 `observe_screen` 由感知层支撑，`release_gui` 的跨会话操作权仲裁
 * 依赖运行协调器，未接通前只失效本运行的观察快照。
 *
 * @author Joker.X
 */
internal class AgentScreenToolCatalog : AgentToolCatalogSection {

    /** 分区类别。 */
    override val category: AgentToolCategory = AgentToolCategory.SCREEN

    /**
     * 列出屏幕观察工具条目。
     *
     * @param options 目录开关，屏幕观察工具不参与分组开关
     * @param capabilities 当前设备能力快照，分区不按其收窄，可用性由目录组装器统一裁决
     * @return 屏幕观察工具条目列表
     * @author Joker.X
     */
    override fun descriptors(
        options: AgentToolCatalogOptions,
        capabilities: AgentToolCapabilities,
    ): List<AgentToolDescriptor> {
        val properties = linkedMapOf(
            "include_ui_tree" to AgentToolSchemaExtensions.boolean(
                "是否返回 UI 节点列表，默认 true。",
                default = AgentScreenObservationContract.DEFAULT_INCLUDE_UI_TREE,
            ),
            "max_nodes" to AgentToolSchemaExtensions.integer(
                "最多返回 1 到 120 个 UI 节点，默认 60。",
                minimum = AgentScreenObservationContract.MIN_MAX_NODES,
                maximum = AgentScreenObservationContract.MAX_MAX_NODES,
                default = AgentScreenObservationContract.DEFAULT_MAX_NODES,
            ),
        )
        // 不具备图片能力的模型不暴露截图参数，观察层也不会返回图片。
        if (capabilities.visionAvailable) {
            properties["include_screenshot"] = AgentToolSchemaExtensions.boolean(
                "是否附加当前屏幕截图，默认 false；仅在 UI 节点不足以完成任务时显式开启。",
                default = AgentScreenObservationContract.DEFAULT_INCLUDE_SCREENSHOT,
            )
        }
        return listOf(
            agentToolDescriptor(
                name = BuiltinTool.OBSERVE_SCREEN,
                description = if (capabilities.visionAvailable) {
                    DESCRIPTION_OBSERVE_SCREEN
                } else {
                    DESCRIPTION_OBSERVE_SCREEN + "当前模型不支持图片输入，只返回 UI 节点与 OCR 文本。"
                },
                properties = properties,
            ),
            agentToolDescriptor(
                name = BuiltinTool.ASK_EXPLORER,
                description = DESCRIPTION_ASK_EXPLORER,
                properties = mapOf(
                    "query" to AgentToolSchema.text(
                        "要查找的界面文字、控件描述或资源标识关键词。",
                    ),
                ),
                required = listOf("query"),
            ),
            agentToolDescriptor(
                name = BuiltinTool.RELEASE_GUI,
                description = DESCRIPTION_RELEASE_GUI,
            ),
        )
    }

    /** 屏幕观察工具面向模型的用途说明。 */
    private companion object {

        /** 观察屏幕。 */
        const val DESCRIPTION_OBSERVE_SCREEN =
            "观察当前屏幕并登记观察快照，是取得 UI 节点 index 与 observation_id 的唯一入口。" +
                "默认只返回前台应用、屏幕尺寸、observation_id 与 UI 节点，不附截图。" +
                "节点为空、目标无法唯一识别、界面以 Canvas/地图/图片/二维码等视觉内容为主，" +
                "或任务依赖颜色、图像、空间布局时，显式设置 include_screenshot=true；" +
                "补截图时保持 include_ui_tree=true，以同一次新观察刷新节点和 observation_id，" +
                "禁止把新截图与旧节点混用。" +
                "节点动作必须原样携带同一次观察的 observation_id；树被截断但节点语义仍有效时，" +
                "优先把 max_nodes 提高到 120 后重试。" +
                "手机操作阶段完成后调用 release_gui，让其他会话继续；释放或用户接管后必须重新观察才能操作。"

        /** 按关键词查找界面元素。 */
        const val DESCRIPTION_ASK_EXPLORER =
            "当前节点列表找不到目标时，按关键词重新采集当前屏幕并返回候选节点。" +
                "结果包含新的 observation_id 与候选节点的 index、标签、可点击/可编辑状态；" +
                "拿到候选后直接用 tap_element 或 scroll_element 操作。"

        /** 释放 GUI 操作权。 */
        const val DESCRIPTION_RELEASE_GUI =
            "结束当前手机操作阶段并释放操作权，让其他会话使用手机。纯思考、网页、Shell 或文件工作不需要继续占用手机。" +
                "释放后旧观察、节点与坐标全部失效；再次操作前先 observe_screen。没有持有操作权时调用也会成功。"
    }
}
