package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.impl.model.BuiltinTool
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenToolCatalog

/**
 * AI 生图工具目录分区。
 *
 * 仅在生图功能开启时发布 generate_image 工具声明，关闭时整个分区不参与目录构建。
 *
 * @author Joker.X
 */
internal class AgentImageGenToolCatalog : AgentToolCatalogSection {
    override val category: AgentToolCategory = AgentToolCategory.IMAGE_GEN

    override fun descriptors(
        options: AgentToolCatalogOptions,
        capabilities: AgentToolCapabilities,
    ): List<AgentToolDescriptor> {
        if (!options.imageGenTools) return emptyList()
        return listOf(
            AgentToolDescriptor(
                name = BuiltinTool.GENERATE_IMAGE.id,
                description = ImageGenToolCatalog.DESCRIPTION,
                schema = ImageGenToolCatalog.schema(),
            ),
        )
    }
}
