package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolRequirementRegistry
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonArray
import com.joker.defthand.feature.ai.impl.component.subagentProfileSummary
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskSelfToolCatalog

/**
 * 工具目录组装器。
 *
 * 把各分区声明的内置工具条目与 [AgentDynamicToolSource] 提供的运行期登记条目汇总为模型可用的
 * 工具目录：权限等级取自 [AgentToolRequirementRegistry]，敏感标记取自 [AgentSensitiveToolPolicy]，
 * 启用状态由用户禁用开关与设备能力共同裁决。未登记的工具不发布，需求注册表是发布与执行共用的
 * 唯一权限来源。
 *
 * 组装结果有两个视图：[schemas] 是发布给模型的 OpenAI function 形态工具描述，
 * 只包含最终启用的条目；[descriptors] 是设置页与调试输出使用的完整条目列表，
 * 停用条目保留 [AgentToolDescriptor.enabled] 为 false，便于展示原因与重新启用。
 *
 * 新增内置工具类别时向构造参数传入新的 [AgentToolCatalogSection] 实现，组装入口不枚举工具名。
 *
 * @param registry 工具需求注册表
 * @param sections 参与组装的工具目录分区
 * @param dynamicTools 运行期登记的外部工具来源，默认不含外部工具
 * @author Joker.X
 */
internal class DefaultAgentToolCatalog(
    private val registry: AgentToolRequirementRegistry,
    private val sections: List<AgentToolCatalogSection>,
    private val dynamicTools: AgentDynamicToolSource = AgentDynamicToolSource.NONE,
) {

    /**
     * 汇总工具条目。
     *
     * 内置条目按分区声明顺序输出，运行期登记的条目紧随其后；权限等级、敏感标记与启用状态在此统一填充。
     * 未在需求注册表登记的工具被丢弃，同名内置工具重复声明视为目录错误并立即失败。
     *
     * 外部工具与内置工具同名时保留内置声明并丢弃外部条目；未提供执行器的外部工具视为尚未接入，
     * 不进入目录。
     *
     * @param capabilities 当前设备能力快照
     * @param options 目录开关与单工具禁用集合
     * @return 工具条目列表，包含被停用的内置条目
     * @throws IllegalStateException 同名工具被多个分区声明时
     * @author Joker.X
     */
    fun descriptors(
        capabilities: AgentToolCapabilities,
        options: AgentToolCatalogOptions = AgentToolCatalogOptions(),
    ): List<AgentToolDescriptor> {
        val declaredNames = LinkedHashSet<String>()
        val builtInDescriptors = mutableListOf<AgentToolDescriptor>()
        sections.forEach { section ->
            // 定时任务管理分区只对主对话开放，运行期与子代理目录不含管理入口
            if (section.category == AgentToolCategory.SCHEDULED && !options.scheduledTaskManage) return@forEach
            section.descriptors(options, capabilities).forEach { descriptor ->
                val requirement = registry.find(descriptor.name) ?: return@forEach
                check(declaredNames.add(descriptor.name)) { "工具被重复声明：" + descriptor.name }
                val allowedByPolicy = options.isToolEnabled(descriptor.name) &&
                    (options.guiTools || !(requirement.gui || requirement.accessibility))
                builtInDescriptors.add(
                    descriptor.copy(
                        group = section.category.label,
                        requirement = requirement,
                        sensitive = AgentSensitiveToolPolicy.isSensitive(descriptor.name),
                        enabled = allowedByPolicy &&
                            capabilities.unavailableCode(descriptor.name, registry) == null,
                    ),
                )
            }
        }
        if (options.scheduledTaskSelfRun) {
            ScheduledTaskSelfToolCatalog.descriptors().forEach { descriptor ->
                val requirement = registry.find(descriptor.name) ?: return@forEach
                builtInDescriptors.add(
                    descriptor.copy(
                        group = AgentToolCategory.SCHEDULED.label,
                        requirement = requirement,
                        sensitive = AgentSensitiveToolPolicy.isSensitive(descriptor.name),
                        enabled = options.isToolEnabled(descriptor.name),
                    ),
                )
            }
        }
        return builtInDescriptors + dynamicDescriptors(declaredNames, capabilities, options)
    }

    /**
     * 构造模型可用的工具目录。
     *
     * @param capabilities 当前设备能力快照
     * @param options 目录开关与单工具禁用集合
     * @return 已启用工具的 JSON Schema 数组，每项为 OpenAI function 形态
     * @throws IllegalStateException 同名工具被多个分区声明时
     * @author Joker.X
     */
    fun schemas(
        capabilities: AgentToolCapabilities,
        options: AgentToolCatalogOptions = AgentToolCatalogOptions(),
    ): JsonArray = buildJsonArray {
        descriptors(capabilities, options).forEach { descriptor ->
            val schema = descriptor.schema ?: return@forEach
            if (!descriptor.enabled) return@forEach
            add(schema)
        }
    }

    /**
     * 把运行期登记的外部工具转换为目录条目。
     *
     * 名称、说明与参数 Schema 完全取自登记方，目录只补充权限、敏感标记与启用状态：
     * 未登记执行条件、未接入执行器或与内置工具同名时都不发布。
     *
     * @param declaredNames 已声明的内置工具名，跨分区与外部工具共用
     * @param capabilities 当前设备能力快照
     * @param options 目录开关与单工具禁用集合
     * @return 可发布的外部工具条目，顺序与登记顺序一致
     * @author Joker.X
     */
    private fun dynamicDescriptors(
        declaredNames: MutableSet<String>,
        capabilities: AgentToolCapabilities,
        options: AgentToolCatalogOptions,
    ): List<AgentToolDescriptor> = dynamicTools.registrations().mapNotNull { registration ->
        val name = registration.name
        if (!declaredNames.add(name)) {
            AppLogger.e("外部工具与内置工具同名，已忽略：name=" + name)
            return@mapNotNull null
        }
        // 未登记执行条件的外部工具与内置工具一致地不发布。
        val requirement = registry.find(name) ?: return@mapNotNull null
        if (!registration.attached) return@mapNotNull null
        if (!options.mcpTools) return@mapNotNull null
        AgentToolDescriptor(
            name = name,
            description = registration.description,
            enabled = options.isToolEnabled(name) && capabilities.unavailableCode(name, registry) == null,
            sensitive = AgentSensitiveToolPolicy.isSensitive(name),
            requirement = requirement,
            external = true,
            group = EXTERNAL_TOOL_GROUP,
            schema = AgentToolSchema.function(
                name = name,
                description = registration.description,
                parameters = registration.parameters,
            ),
        )
    }

    /** 默认分区装配。 */
    companion object {

        /** 外部注册工具在目录索引中的分组名称。 */
        const val EXTERNAL_TOOL_GROUP = "外部工具"

        /**
         * 构造默认参与的目录分区。
         *
         * 子代理分区的说明需要列出当前可用档案，因此由调用方传入渲染入口；工具列表页等只做静态
         * 枚举的场景省略该入口，分区仍会声明工具条目，只是说明里不含档案清单。
         *
         * @param subagentProfileSummary 可用子代理档案清单渲染入口
         * @return 按发布顺序排列的分区列表
         * @author Joker.X
         */
        fun defaultSections(
            subagentProfileSummary: () -> String = { "" },
        ): List<AgentToolCatalogSection> = listOf(
            AgentScreenToolCatalog(),
            AgentGestureToolCatalog(),
            AgentTextSystemToolCatalog(),
            AgentDeviceToolCatalog(),
            AgentSystemControlToolCatalog(),
            AgentDeviceSensitiveReadToolCatalog(),
            AgentDeviceSensitiveActionToolCatalog(),
            AgentWebToolCatalog(),
            AgentBrowserToolCatalog(),
            AgentFileVisionToolCatalog(),
            AgentFileToolCatalog(),
            AgentPhoneToolCatalog(),
            AgentMemoryToolCatalog(),
            AgentSkillToolCatalog(),
            AgentAutomationToolCatalog(),
            AgentSubagentToolCatalog(subagentProfileSummary),
            AgentNotificationToolCatalog(),
            AgentImageGenToolCatalog(),
            AgentScheduledToolCatalog(),
        )
    }
}