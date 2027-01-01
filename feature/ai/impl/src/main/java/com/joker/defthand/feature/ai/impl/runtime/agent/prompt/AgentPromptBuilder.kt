package com.joker.defthand.feature.ai.impl.runtime.agent.prompt

import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ModelImage
import com.joker.defthand.feature.ai.impl.runtime.prompt.Prompts
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentToolSummary
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * Agent 系统提示与初始消息组装。
 *
 * 系统提示由三部分组成：模型配置中的自定义系统提示、随 App 发布的角色与约束模板、技能/记忆/角色扮演
 * 扩展段落。模板沿用 `assets/prompts/` 资源与 `{{name}}` 占位符规则，工具清单、模型标识与 Root 授权状态
 * 在每次组装时按当轮事实渲染，因此系统提示可以在运行中按能力变化重建。
 *
 * 组装结果是已冻结的 [ConversationMessage] 列表，直接写入上下文会话；本类不读会话状态，也不发起请求。
 *
 * @param template 系统提示模板来源，默认读取随 App 发布的资源
 * @author Joker.X
 */
internal class AgentPromptBuilder(
    private val template: AgentPromptTemplate = AgentPromptTemplate.assets(),
) {

    /**
     * 组装系统提示消息。
     *
     * 消息顺序固定为：自定义系统提示、角色与约束模板、角色扮演段落、记忆段落、技能段落。空白段落与空白
     * 自定义提示不产生消息，调用方因此不需要按功能开关拼装系统提示。
     *
     * @param config 本次运行的模型配置
     * @param capabilities 本次运行的设备能力快照
     * @param tools 本轮发布给模型的工具条目，仅启用的条目写入工具清单
     * @param extensions 扩展段落集合，未接入的能力保持为空
     * @param compact 是否精简工具模式：目录只保留名称与一句摘要，并注入按需加载规则
     * @return 按请求顺序排列的系统消息列表
     * @throws IllegalStateException 系统提示模板资源缺失时
     * @author Joker.X
     */
    fun systemMessages(
        config: ModelConfig,
        capabilities: AgentToolCapabilities,
        tools: List<AgentToolDescriptor>,
        extensions: AgentPromptExtensions = AgentPromptExtensions.EMPTY,
        compact: Boolean = false,
    ): List<ConversationMessage> {
        val context = AgentPromptExtensionContext(
            config = config,
            capabilities = capabilities,
            tools = tools,
        )
        return buildList {
            if (config.systemPrompt.isNotBlank()) {
                add(systemMessage(config.systemPrompt))
            }
            add(systemMessage(renderSystemPrompt(config, capabilities, tools, compact)))
            addSection(extensions.roleplay, context)
            addSection(extensions.memory, context)
            addSection(extensions.skill, context)
        }
    }

    /**
     * 组装一次运行的完整初始消息。
     *
     * 系统提示、历史消息与当前用户消息按协议要求的顺序拼接；历史为空时等价于首次对话。
     *
     * @param config 本次运行的模型配置
     * @param capabilities 本次运行的设备能力快照
     * @param tools 本轮发布给模型的工具条目
     * @param prompt 用户当前请求
     * @param images 当前请求附带的图片
     * @param history 此前的会话消息
     * @param extensions 扩展段落集合
     * @param compact 是否精简工具模式
     * @return 初始消息列表
     * @throws IllegalStateException 系统提示模板资源缺失时
     * @author Joker.X
     */
    fun initialMessages(
        config: ModelConfig,
        capabilities: AgentToolCapabilities,
        tools: List<AgentToolDescriptor>,
        prompt: String,
        images: List<ModelImage> = emptyList(),
        history: List<ConversationMessage> = emptyList(),
        extensions: AgentPromptExtensions = AgentPromptExtensions.EMPTY,
        compact: Boolean = false,
    ): List<ConversationMessage> = buildList {
        addAll(systemMessages(config, capabilities, tools, extensions, compact))
        addAll(history)
        add(userMessage(prompt, images))
    }

    /**
     * 构造用户消息。
     *
     * 无图片时使用纯文本正文；附带图片时按 OpenAI 兼容的多模态内容数组表达，文本片段置于图片之前，
     * 图片引用直接使用 [ModelImage.reference]，协议侧不再解析本地路径。
     *
     * @param text 用户文本
     * @param images 随消息发送的图片
     * @return 用户消息
     * @author Joker.X
     */
    fun userMessage(
        text: String,
        images: List<ModelImage> = emptyList(),
    ): ConversationMessage = if (images.isEmpty()) {
        ConversationMessage(role = AgentMessageRoles.USER, content = text)
    } else {
        ConversationMessage(
            role = AgentMessageRoles.USER,
            content = text,
            contentJson = buildJsonArray {
                add(
                    buildJsonObject {
                        put("type", "text")
                        put("text", text)
                    },
                )
                images.forEach { image ->
                    add(
                        buildJsonObject {
                            put("type", "image_url")
                            put(
                                "image_url",
                                buildJsonObject {
                                    put("url", image.reference)
                                },
                            )
                        },
                    )
                }
            }.toString(),
        )
    }

    /**
     * 渲染角色与约束模板。
     *
     * 模板只承载运行期内稳定的事实：模型标识、工具清单与 Root 授权是否已确认。瞬时状态由工具结果告知模型，
     * 避免系统提示随检测进度变化而失去服务端前缀缓存。
     *
     * @param config 本次运行的模型配置
     * @param capabilities 本次运行的设备能力快照
     * @param tools 本轮发布给模型的工具条目
     * @param compact 是否精简工具模式
     * @return 渲染后的系统提示正文
     * @author Joker.X
     */
    private fun renderSystemPrompt(
        config: ModelConfig,
        capabilities: AgentToolCapabilities,
        tools: List<AgentToolDescriptor>,
        compact: Boolean,
    ): String {
        val toolLines = tools
            .filter { descriptor -> descriptor.enabled }
            .map { descriptor ->
                val description = if (compact) {
                    // 精简模式只保留说明首句，完整用法通过 load_tools 按需获取
                    AgentToolSummary.of(descriptor.description)
                } else {
                    descriptor.description
                }
                "- " + descriptor.name + "：" + description.ifBlank { "无说明" }
            }
            .ifEmpty { listOf("- 本轮未发布可用工具") }
        return Prompts.render(
            template.agentSystem(),
            mapOf(
                "model" to config.model.ifBlank { config.modelDisplayName }.ifBlank { "未配置" },
                "tools" to toolLines.joinToString(separator = "\n"),
                "compact_tools" to if (compact) "1" else null,
                "root_available" to if (capabilities.rootAvailable) SECTION_ENABLED else null,
                "shell_available" to if (!capabilities.rootAvailable && capabilities.shellAvailable) SECTION_ENABLED else null,
                "root_unavailable" to if (capabilities.privilegeAvailable) null else SECTION_ENABLED,
            ),
        ).trim()
    }

    /**
     * 追加上一个扩展段落。
     *
     * 提供者返回 null 或空白时不产生消息，段落内容原样进入系统消息，由提供者负责措辞。
     *
     * @param section 扩展段落提供者，未接入时为 null
     * @param context 当轮提示词上下文
     * @author Joker.X
     */
    private fun MutableList<ConversationMessage>.addSection(
        section: AgentPromptSection?,
        context: AgentPromptExtensionContext,
    ) {
        val body = section?.section(context)?.trim().orEmpty()
        if (body.isEmpty()) return
        add(systemMessage(body))
    }

    /**
     * 构造系统消息。
     *
     * @param content 系统消息正文
     * @return 系统消息
     * @author Joker.X
     */
    private fun systemMessage(content: String): ConversationMessage = ConversationMessage(
        role = AgentMessageRoles.SYSTEM,
        content = content,
    )

    private companion object {

        /** 启用可选段落时写入的占位值，段落正文本身由模板提供。 */
        const val SECTION_ENABLED = "1"
    }
}
