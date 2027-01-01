package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.impl.model.BuiltinTool
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 文件视觉工具目录。
 *
 * 声明 [AgentToolCategory.FILE] 下的图片读取工具 `read_image`：把用户指定的图片作为视觉输入返回给模型。
 * 参数名、长度上限与说明取自 Eta 的 `AgentFileVisionToolCatalog`，模型侧调用契约保持一致。
 *
 * 图片读取属于终端环境的一部分，分组开关 [AgentToolCatalogOptions.terminalTools] 关闭时整个分区不参与发布。
 * 条目由 [AgentSensitiveToolPolicy] 标记为敏感，原始参数与结果不写入持久会话；执行侧依赖文件与相册读取通道，
 * 该通道未随本分区交付时仍然发布定义。
 *
 * @author Joker.X
 */
internal class AgentFileVisionToolCatalog : AgentToolCatalogSection {

    /** 分区类别。 */
    override val category: AgentToolCategory = AgentToolCategory.FILE

    /**
     * 列出文件视觉工具条目。
     *
     * @param options 目录开关，关闭终端分组时返回空列表
     * @param capabilities 当前设备能力快照，分区不按其收窄
     * @return 文件视觉工具条目列表
     * @author Joker.X
     */
    override fun descriptors(
        options: AgentToolCatalogOptions,
        capabilities: AgentToolCapabilities,
    ): List<AgentToolDescriptor> {
        if (!options.terminalTools) return emptyList()
        return listOf(
            agentToolDescriptor(
                name = BuiltinTool.READ_IMAGE,
                description = DESCRIPTION_READ_IMAGE,
                properties = linkedMapOf(
                    "path" to AgentToolSchema.text(
                        "图片路径。可用应用工作区内的绝对路径、file URI，或已授权的系统相册 content URI；工作区之外的路径会被拒绝。",
                        maxLength = MAX_PATH_CHARS,
                    ),
                ),
                required = listOf("path"),
            ),
        )
    }

    /** 文件视觉工具面向模型的用途说明与参数上限。 */
    private companion object {

        /** 图片路径的最大字符数。 */
        const val MAX_PATH_CHARS = 1_024

        /** 读取图片。 */
        const val DESCRIPTION_READ_IMAGE =
            "读取用户指定路径或系统相册 URI 中的一张图片，并作为视觉输入提供给模型。" +
                "同一轮最多调用一次；需要查看多张图片时，等待当前图片返回并观察后，再在下一轮读取下一张。"
    }
}
