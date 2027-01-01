package com.joker.defthand.feature.ai.impl.state

import com.joker.defthand.feature.ai.api.datastore.AiToolCatalogSettings
import com.joker.defthand.feature.ai.api.datastore.toCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolRequirementRegistry
import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentToolCatalogSection
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentToolCategory
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolCatalog
import com.joker.defthand.feature.ai.impl.model.AiToolGroup
import com.joker.defthand.feature.ai.impl.model.ModelToolGroup
import com.joker.defthand.feature.ai.impl.model.AiToolItem
import com.joker.defthand.feature.ai.impl.model.AiToolOption









/**
 * 工具目录布局。
 *
 * 汇总各工具目录分区声明的条目，按 [AgentToolCategory] 归并为设置页分组。分组开关需求通过
 * 逐项关闭开关后观察工具是否仍被声明得到，因此新增工具或新增分组开关时无需在设置页维护名称映射。
 *
 * 未在需求注册表登记的工具与工具目录组装器一致地丢弃；同名工具重复声明视为目录错误并立即失败。
 *
 * @param registry 工具需求注册表
 * @param implementedTools 执行层已接入的工具名集合
 * @param sections 工具目录分区，默认取运行期默认分区
 * @throws IllegalStateException 同名工具被多个分区声明时
 * @author Joker.X
 */
internal class AiToolCatalogLayout(
    registry: AgentToolRequirementRegistry,
    implementedTools: Set<String>,
    private val sections: List<AgentToolCatalogSection> = DefaultAgentToolCatalog.defaultSections(),
) {

    /** 全部分组开关开启时的设置，用于枚举完整目录。 */
    private val allSettings: AiToolCatalogSettings =
        AiToolOption.entries.fold(AiToolCatalogSettings()) { settings, option ->
            option.enabled(settings)
        }

    /** 全部分组开关开启时的目录开关。 */
    private val allOptions: AgentToolCatalogOptions = allSettings.toCatalogOptions()

    /** 枚举目录使用的能力快照，分区只按能力收窄 Schema，不改变工具名。 */
    private val capabilities: AgentToolCapabilities = AgentToolCapabilities(rootAvailable = true)

    /** 按分区声明顺序展开的全部工具。 */
    private val declaredTools: List<DeclaredTool> = buildList {
        val declaredNames = mutableSetOf<String>()
        for (section in sections) {
            for (descriptor in section.descriptors(allOptions, capabilities)) {
                val requirement = registry.find(descriptor.name) ?: continue
                check(declaredNames.add(descriptor.name)) { "工具被重复声明：" + descriptor.name }
                add(
                    DeclaredTool(
                        category = section.category,
                        name = descriptor.name,
                        description = descriptor.description,
                        requiredOptions = resolveRequiredOptions(descriptor.name),
                        requirement = requirement,
                        implemented = descriptor.name in implementedTools,
                    ),
                )
            }
        }
    }

    /** 工具名到声明信息的索引。 */
    private val toolsByName: Map<String, DeclaredTool> = declaredTools.associateBy { it.name }

    /** 工具总数。 */
    val totalToolCount: Int
        get() = declaredTools.size

    /**
     * 构造设置页分组。
     *
     * @param settings 工具目录设置
     * @return 按分区声明顺序排列的分组
     * @author Joker.X
     */
    fun groups(settings: AiToolCatalogSettings): List<AiToolGroup> {
        val disabled = ModelToolGroup.disabledActions(settings.disabledTools)
        return declaredTools
            .groupBy { tool -> tool.category }
            .map { (category, tools) ->
                AiToolGroup(
                    category = category,
                    tools = tools.map { tool ->
                        AiToolItem(
                            name = tool.name,
                            description = tool.description,
                            enabled = tool.requiredOptions.all { option -> option.isEnabled(settings) } &&
                                tool.name !in disabled,
                            implemented = tool.implemented,
                            requiredOptions = tool.requiredOptions,
                            requirement = tool.requirement,
                        )
                    },
                )
            }
    }

    /**
     * 查询单个工具发布所需的分组开关。
     *
     * @param name 工具名
     * @return 所需分组开关，未登记时为空集合
     * @author Joker.X
     */
    fun requiredOptions(name: String): Set<AiToolOption> =
        toolsByName[name]?.requiredOptions.orEmpty()

    /**
     * 查询分区内的工具名。
     *
     * @param category 分区类别
     * @return 分区内的工具名，顺序即声明顺序
     * @author Joker.X
     */
    fun toolNames(category: AgentToolCategory): List<String> =
        declaredTools.filter { tool -> tool.category == category }.map { tool -> tool.name }

    /**
     * 推导工具的发布前置分组开关。
     *
     * 逐项关闭分组开关后重新枚举分区，工具不再被声明即表示该开关是发布前置条件；
     * 工具只依赖单个开关时得到单项集合，依赖多个开关时得到全部分组开关的集合。
     *
     * @param name 工具名
     * @return 发布所需的分组开关
     * @author Joker.X
     */
    private fun resolveRequiredOptions(name: String): Set<AiToolOption> = buildSet {
        AiToolOption.entries.forEach { option ->
            val disabledOptions = option.disabled(allSettings).toCatalogOptions()
            val stillDeclared = sections.any { section ->
                section.descriptors(disabledOptions, capabilities).any { descriptor ->
                    descriptor.name == name
                }
            }
            if (!stillDeclared) add(option)
        }
    }

    /**
     * 分区声明中的工具条目。
     *
     * @param category 所属分区
     * @param name 工具名
     * @param description 工具说明
     * @param requiredOptions 发布所需的分组开关
     * @param requirement 执行条件声明
     * @param implemented 执行层是否已接入
     * @author Joker.X
     */
    private data class DeclaredTool(
        val category: AgentToolCategory,
        val name: String,
        val description: String,
        val requiredOptions: Set<AiToolOption>,
        val requirement: LocalToolRequirement,
        val implemented: Boolean,
    )
}

