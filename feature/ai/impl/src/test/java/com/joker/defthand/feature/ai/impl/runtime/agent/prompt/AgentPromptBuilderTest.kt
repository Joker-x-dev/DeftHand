package com.joker.defthand.feature.ai.impl.runtime.agent.prompt

import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ModelImage
import com.joker.defthand.feature.ai.impl.runtime.prompt.Prompts
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.runtime.browser.history

/**
 * Agent 系统提示组装测试。
 *
 * 覆盖消息顺序、扩展段落注入位、多模态用户消息与随 App 发布的提示词资源完整性。
 *
 * @author Joker.X
 */
class AgentPromptBuilderTest {

    /** 测试模板，占位符与真实资源保持同一套规则。 */
    private val template = "模型={{model}}\n{{tools}}{{#root_available}}\nroot=yes{{/root_available}}" +
        "{{#root_unavailable}}\nroot=no{{/root_unavailable}}"

    /** 待测组装器。 */
    private val builder = AgentPromptBuilder(AgentPromptTemplate { template })

    @Test
    fun systemMessagesFollowFixedOrder() {
        val messages = builder.systemMessages(
            config = loopConfig(systemPrompt = "自定义系统提示"),
            capabilities = loopCapabilities(rootAvailable = false),
            tools = listOf(tool("echo")),
            extensions = AgentPromptExtensions(
                roleplay = AgentPromptSection { "角色设定" },
                memory = AgentPromptSection { "记忆内容" },
                skill = AgentPromptSection { "技能索引" },
            ),
        )

        assertEquals(5, messages.size)
        assertEquals("自定义系统提示", messages[0].content)
        assertTrue(messages[1].content.contains("模型=test-model"))
        assertTrue(messages[1].content.contains("root=no"))
        assertEquals("角色设定", messages[2].content)
        assertEquals("记忆内容", messages[3].content)
        assertEquals("技能索引", messages[4].content)
        assertTrue(messages.all { message -> message.role == AgentMessageRoles.SYSTEM })
    }

    @Test
    fun blankExtensionsAreOmitted() {
        val messages = builder.systemMessages(
            config = loopConfig(),
            capabilities = loopCapabilities(rootAvailable = true),
            tools = listOf(tool("echo")),
            extensions = AgentPromptExtensions(
                memory = AgentPromptSection { "   " },
            ),
        )

        assertEquals(1, messages.size)
        assertTrue(messages.single().content.contains("root=yes"))
        assertTrue(messages.single().content.contains("echo"))
    }

    @Test
    fun disabledToolIsNotPublishedInPrompt() {
        val messages = builder.systemMessages(
            config = loopConfig(),
            capabilities = loopCapabilities(),
            tools = listOf(tool("echo", enabled = false)),
        )

        assertFalse(messages.single().content.contains("- echo"))
        assertTrue(messages.single().content.contains("本轮未发布可用工具"))
    }

    @Test
    fun userMessageWithoutImagesUsesPlainText() {
        val message = builder.userMessage("打开设置")

        assertEquals(AgentMessageRoles.USER, message.role)
        assertEquals("打开设置", message.content)
        assertTrue(message.contentJson.isEmpty())
    }

    @Test
    fun userMessageWithImagesUsesMultimodalContent() {
        val message = builder.userMessage(
            text = "看图",
            images = listOf(ModelImage(reference = "data:image/png;base64,AAAA", mimeType = "image/png", bytes = 3)),
        )

        assertEquals("看图", message.content)
        val parts = Json.parseToJsonElement(message.contentJson).jsonArray
        assertEquals(2, parts.size)
        assertEquals("text", (parts[0] as JsonObject)["type"]?.jsonPrimitive?.content)
        assertEquals("image_url", (parts[1] as JsonObject)["type"]?.jsonPrimitive?.content)
        assertEquals(
            "data:image/png;base64,AAAA",
            (parts[1] as JsonObject)["image_url"]?.jsonObject?.get("url")?.jsonPrimitive?.content,
        )
    }

    @Test
    fun initialMessagesPlaceHistoryBetweenSystemAndUser() {
        val messages = builder.initialMessages(
            config = loopConfig(),
            capabilities = loopCapabilities(),
            tools = listOf(tool("echo")),
            prompt = "当前请求",
            history = listOf(
                ConversationMessage(
                    role = AgentMessageRoles.USER,
                    content = "历史请求",
                ),
            ),
        )

        assertEquals(
            listOf(AgentMessageRoles.SYSTEM, AgentMessageRoles.USER, AgentMessageRoles.USER),
            messages.map { message -> message.role },
        )
        assertEquals("历史请求", messages[1].content)
        assertEquals("当前请求", messages[2].content)
    }

    @Test
    fun publishedTemplateRendersWithoutPlaceholders() {
        val text = assetText(AgentPromptTemplate.AGENT_SYSTEM_RESOURCE)
        assertTrue(text.contains("安全边界"))
        assertTrue(text.contains("{{tools}}"))
        assertTrue(text.contains("{{model}}"))
        assertTrue(text.contains("{{#root_available}}"))
        assertTrue(text.contains("{{#root_unavailable}}"))
        val shell = Prompts.render(text, mapOf(
            "model" to "test-model",
            "tools" to "- echo",
            "compact_tools" to null,
            "root_available" to null,
            "root_unavailable" to null,
            "shell_available" to "1",
        ))
        assertTrue(shell.contains("当前高级服务以 Shell 身份连接"))
        assertFalse(shell.contains("当前没有 Root 执行身份"))
        assertFalse(shell.contains("当前高级服务以 Root 身份连接"))

        val rootAvailable = Prompts.render(
            text,
            mapOf(
                "model" to "test-model",
                "tools" to "- echo：测试工具",
                "compact_tools" to null,
                "shell_available" to null,
                "root_available" to "1",
                "root_unavailable" to null,
            ),
        )
        assertFalse(rootAvailable.contains("{{"))
        assertTrue(rootAvailable.contains("当前高级服务以 Root 身份连接"))
        assertFalse(rootAvailable.contains("当前没有 Root 执行身份"))

        val rootUnavailable = Prompts.render(
            text,
            mapOf(
                "model" to "test-model",
                "tools" to "- echo：测试工具",
                "compact_tools" to null,
                "shell_available" to null,
                "root_available" to null,
                "root_unavailable" to "1",
            ),
        )
        assertFalse(rootUnavailable.contains("{{"))
        assertTrue(rootUnavailable.contains("当前没有 Root 执行身份"))
    }

    @Test
    fun missingTemplateFailsFast() {
        val failing = AgentPromptBuilder(AgentPromptTemplate { throw IllegalStateException("资源缺失") })
        val error = runCatching {
            failing.systemMessages(
                config = loopConfig(),
                capabilities = loopCapabilities(),
                tools = emptyList(),
            )
        }.exceptionOrNull()
        assertTrue(error is IllegalStateException)
    }

    /**
     * 构造工具条目。
     *
     * @param name 工具名
     * @param enabled 是否启用
     * @return 工具条目
     * @author Joker.X
     */
    private fun tool(
        name: String,
        enabled: Boolean = true,
    ): AgentToolDescriptor = AgentToolDescriptor(
        name = name,
        description = "测试工具 " + name,
        enabled = enabled,
    )

    /**
     * 构造模型配置。
     *
     * @param systemPrompt 自定义系统提示
     * @return 模型配置
     * @author Joker.X
     */
    private fun loopConfig(systemPrompt: String = "") =
        ModelConfig(
            baseUrl = "https://api.example.com",
            apiKey = "sk-test",
            model = "test-model",
            systemPrompt = systemPrompt,
        )

    /**
     * 构建设备能力快照。
     *
     * @param rootAvailable Root 授权是否可用
     * @return 设备能力快照
     * @author Joker.X
     */
    private fun loopCapabilities(rootAvailable: Boolean = false) =
        AgentToolCapabilities(
            rootAvailable = rootAvailable,
        )

    /**
     * 读取随 App 发布的提示词资源。
     *
     * @param name 资源文件名
     * @return 资源正文
     * @author Joker.X
     */
    private fun assetText(name: String): String {
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        while (dir != null && !File(dir, RESOURCE_DIR).isDirectory) dir = dir.parentFile
        val resource = File(requireNotNull(dir) { "未找到提示词资源目录：$RESOURCE_DIR" }, "$RESOURCE_DIR/$name")
        assertTrue(resource.isFile, "缺少提示词资源：" + name)
        return resource.readText(Charsets.UTF_8)
    }

    private companion object {

        /** 提示词资源相对工程根目录的位置。 */
        const val RESOURCE_DIR = "app/src/main/assets/prompts"
    }
}
