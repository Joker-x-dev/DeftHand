package com.joker.defthand.feature.ai.api.runtime

import com.joker.defthand.feature.ai.impl.state.AiSettingsState
import com.joker.defthand.feature.ai.api.repository.AiSettingsStoreRepository
import com.joker.defthand.feature.ai.api.repository.AiPipStoreRepository
import com.joker.defthand.feature.ai.api.repository.AiTaskVerifyStoreRepository
import com.joker.defthand.feature.ai.api.repository.CloudModelStoreRepository
import com.joker.defthand.feature.ai.api.database.dao.AiCloudModelDao
import com.joker.defthand.feature.ai.api.database.dao.AiSettingsDao
import com.joker.defthand.feature.ai.api.database.AiCloudModelDataSource
import com.joker.defthand.feature.ai.api.database.AiSettingsDataSource
import com.joker.defthand.feature.ai.api.database.entity.AiCloudModelEntity
import com.joker.defthand.feature.ai.api.database.entity.AiSettingsEntity
import com.joker.defthand.feature.ai.api.datastore.AiPipStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.AiTaskVerifyStoreDataSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import okhttp3.OkHttpClient
import okio.Buffer
import okio.BufferedSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import com.joker.defthand.feature.ai.impl.runtime.inference.RemoteLlmEngine
import com.joker.defthand.feature.ai.api.database.AiSettingsDataSourceImpl
import com.joker.defthand.feature.ai.api.database.AiCloudModelDataSourceImpl

/**
 * 云端流式响应增量解析测试。
 *
 * SSE 解析位于 RemoteLlmEngine 的私有方法中：extractDelta 决定单行数据如何换算成正文与思考，
 * readStream 决定多行如何累积、何时结束、空正文如何兜底。两者出错都不会抛异常，
 * 只会让对话静默变空，因此逐行、逐协议覆盖。
 *
 * 生产代码未暴露这些方法，测试通过反射直接调用，不修改生产代码。
 *
 * @author Joker.X
 */
class StreamDeltaParseTest {

    /** 被测引擎实例，仅用于调用解析方法。 */
    private val engine = RemoteLlmEngine(
        settingsState = AiSettingsState(
            aiSettingsStoreRepository = AiSettingsStoreRepository(AiSettingsDataSourceImpl(NoopSettingsDao)),
            aiTaskVerifyStoreRepository = AiTaskVerifyStoreRepository(NoopVerifyDataSource),
            aiPipStoreRepository = AiPipStoreRepository(NoopPipDataSource),
            applicationScope = CoroutineScope(Dispatchers.Unconfined),
        ),
        cloudModelStoreRepository = CloudModelStoreRepository(
            aiCloudModelDataSource = AiCloudModelDataSourceImpl(NoopCloudModelDao),
            scope = CoroutineScope(Dispatchers.Unconfined),
        ),
        externalOkHttpClient = OkHttpClient(),
    )

    /**
     * OpenAI 兼容协议从 delta.content 取正文增量。
     */
    @Test
    fun openAiDeltaCarriesContent() {
        val (content, reasoning) = extractDelta(
            "openai",
            """{"choices":[{"delta":{"content":"你好"}}]}""",
        )

        assertEquals("你好", content)
        assertNull(reasoning)
    }

    /**
     * OpenAI 兼容协议的 reasoning_content 字段作为思考增量。
     */
    @Test
    fun openAiDeltaCarriesReasoningContent() {
        val (content, reasoning) = extractDelta(
            "openai",
            """{"choices":[{"delta":{"content":"答案","reasoning_content":"先想一想"}}]}""",
        )

        assertEquals("答案", content)
        assertEquals("先想一想", reasoning)
    }

    /**
     * 聚合服务的 reasoning 写法同样作为思考增量。
     */
    @Test
    fun openAiDeltaCarriesReasoningAlias() {
        val (_, reasoning) = extractDelta(
            "openai",
            """{"choices":[{"delta":{"reasoning":"再想一想"}}]}""",
        )

        assertEquals("再想一想", reasoning)
    }

    /**
     * 部分服务端在流中返回完整消息，正文从 message.content 兜底。
     */
    @Test
    fun openAiDeltaFallsBackToMessageContent() {
        val (content, _) = extractDelta(
            "openai",
            """{"choices":[{"message":{"content":"完整内容"}}]}""",
        )

        assertEquals("完整内容", content)
    }

    /**
     * 非法 JSON 行不抛异常，正文与思考都为空。
     */
    @Test
    fun openAiDeltaIgnoresMalformedJson() {
        val (content, reasoning) = extractDelta("openai", "{not-json")

        assertNull(content)
        assertNull(reasoning)
    }

    /**
     * Anthropic 协议的 content_block_delta 取 delta.text。
     */
    @Test
    fun anthropicDeltaCarriesBlockText() {
        val (content, reasoning) = extractDelta(
            "anthropic",
            """{"type":"content_block_delta","delta":{"type":"text_delta","text":"片段"}}""",
        )

        assertEquals("片段", content)
        assertNull(reasoning)
    }

    /**
     * Anthropic 协议的 content_block_start 取 content_block.text。
     */
    @Test
    fun anthropicDeltaCarriesStartBlockText() {
        val (content, _) = extractDelta(
            "anthropic",
            """{"type":"content_block_start","content_block":{"type":"text","text":"开头"}}""",
        )

        assertEquals("开头", content)
    }

    /**
     * Anthropic 协议的其他事件类型不产生增量。
     */
    @Test
    fun anthropicDeltaIgnoresOtherEventTypes() {
        val (content, reasoning) = extractDelta(
            "anthropic",
            """{"type":"message_stop"}""",
        )

        assertNull(content)
        assertNull(reasoning)
    }

    /**
     * Gemini 协议从 candidates 的 parts 拼接正文。
     */
    @Test
    fun geminiDeltaJoinsCandidateParts() {
        val (content, reasoning) = extractDelta(
            "gemini",
            """{"candidates":[{"content":{"parts":[{"text":"前半"},{"text":"后半"}]}}]}""",
        )

        assertEquals("前半后半", content)
        assertNull(reasoning)
    }

    /**
     * Gemini 协议缺少候选时返回空增量。
     */
    @Test
    fun geminiDeltaWithoutCandidatesReturnsNull() {
        val (content, _) = extractDelta("gemini", """{"promptFeedback":{}}""")

        assertNull(content)
    }

    /**
     * 多行 SSE 累积为完整正文，并在结束标记处停止。
     */
    @Test
    fun readStreamAccumulatesUntilDone() {
        val outcome = readStream(
            """
            data: {"choices":[{"delta":{"content":"帮"}}]}
            data: {"choices":[{"delta":{"content":"你"}}]}

            data: [DONE]
            data: {"choices":[{"delta":{"content":"不应出现"}}]}
            """.trimIndent(),
            protocol = "openai",
        )

        assertEquals("Ok", outcomeKind(outcome))
        assertEquals("帮你", okContent(outcome))
    }

    /**
     * 增量按正文与思考分别回调，界面据此边收边画。
     */
    @Test
    fun readStreamForwardsDeltasToCallback() {
        val pieces = mutableListOf<Pair<String, String>>()

        readStream(
            """
            data: {"choices":[{"delta":{"reasoning_content":"想一想"}}]}
            data: {"choices":[{"delta":{"content":"好的"}}]}
            data: [DONE]
            """.trimIndent(),
            protocol = "openai",
            onDelta = { content, reasoning -> pieces += content to reasoning },
        )

        assertEquals(listOf("" to "想一想", "好的" to ""), pieces)
    }

    /**
     * 非 data 行与空行被忽略，不影响累积结果。
     */
    @Test
    fun readStreamIgnoresCommentsAndBlankLines() {
        val outcome = readStream(
            """
            event: message

            : ping
            data: {"choices":[{"delta":{"content":"正文"}}]}
            data: [DONE]
            """.trimIndent(),
            protocol = "openai",
        )

        assertEquals("正文", okContent(outcome))
    }

    /**
     * 正文为空但思考里带动作 JSON 时，抢救出该 JSON 作为结果。
     */
    @Test
    fun readStreamSalvagesActionJsonFromReasoning() {
        val outcome = readStream(
            """data: {"choices":[{"delta":{"reasoning_content":"决定执行 {\"action\":\"click\",\"text\":\"搜索\"}"}}]}""" +
                "\ndata: [DONE]",
            protocol = "openai",
        )

        assertEquals("Ok", outcomeKind(outcome))
        assertEquals("""{"action":"click","text":"搜索"}""", okContent(outcome))
    }

    /**
     * 只有思考且没有动作 JSON 时按空正文返回可重试结果。
     */
    @Test
    fun readStreamReportsEmptyWhenOnlyReasoning() {
        val outcome = readStream(
            """
            data: {"choices":[{"delta":{"reasoning_content":"想了很久"}}]}
            data: [DONE]
            """.trimIndent(),
            protocol = "openai",
        )

        assertEquals("Empty", outcomeKind(outcome))
        assertTrue(outcomeMessage(outcome).contains("思考内容"))
    }

    /**
     * 完全没有可解析内容时按空正文返回可重试结果。
     */
    @Test
    fun readStreamReportsEmptyWhenNothingParsed() {
        val outcome = readStream("data: [DONE]", protocol = "openai")

        assertEquals("Empty", outcomeKind(outcome))
        assertTrue(outcomeMessage(outcome).isNotBlank())
    }

    /**
     * Anthropic 与 Gemini 协议同样能通过完整 SSE 流累积正文。
     */
    @Test
    fun readStreamSupportsAnthropicAndGeminiStreams() {
        val anthropic = readStream(
            """
            data: {"type":"content_block_delta","delta":{"text":"甲"}}
            data: {"type":"message_stop"}
            """.trimIndent(),
            protocol = "anthropic",
        )
        val gemini = readStream(
            """data: {"candidates":[{"content":{"parts":[{"text":"乙"}]}}]}""",
            protocol = "gemini",
        )

        assertEquals("甲", okContent(anthropic))
        assertEquals("乙", okContent(gemini))
    }

    /**
     * 调用被测引擎的私有增量解析方法。
     *
     * @param protocol 接口协议
     * @param data 已去掉前缀的 SSE 数据行
     * @return 正文增量与思考增量
     */
    private fun extractDelta(protocol: String, data: String): Pair<String?, String?> {
        val method = RemoteLlmEngine::class.java.getDeclaredMethod(
            "extractDelta",
            String::class.java,
            String::class.java,
        ).apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        return method.invoke(engine, protocol, data) as Pair<String?, String?>
    }

    /**
     * 调用被测引擎的私有流式累积方法。
     *
     * @param text 完整 SSE 文本
     * @param protocol 接口协议
     * @param onDelta 增量回调
     * @return 单次请求结果
     */
    private fun readStream(
        text: String,
        protocol: String,
        onDelta: ((String, String) -> Unit)? = null,
    ): Any {
        val method = RemoteLlmEngine::class.java.getDeclaredMethod(
            "readStream",
            BufferedSource::class.java,
            String::class.java,
            Function2::class.java,
        ).apply { isAccessible = true }
        return method.invoke(engine, Buffer().writeUtf8(text), protocol, onDelta)
            ?: error("流式解析未返回结果")
    }

    /**
     * 读取结果类型名。
     *
     * @param outcome 单次请求结果
     * @return 结果类型名
     */
    private fun outcomeKind(outcome: Any): String = outcome.javaClass.simpleName

    /**
     * 读取成功结果中的正文。
     *
     * @param outcome 单次请求结果
     * @return 累积正文，非成功结果时为 null
     */
    private fun okContent(outcome: Any): String? =
        outcome.javaClass.methods.firstOrNull { it.name == "getContent" }?.invoke(outcome) as String?

    /**
     * 读取空结果或失败结果中的说明文本。
     *
     * @param outcome 单次请求结果
     * @return 说明文本，成功结果时为空串
     */
    private fun outcomeMessage(outcome: Any): String =
        outcome.javaClass.methods
            .firstOrNull { it.name == "getDetail" || it.name == "getMessage" }
            ?.invoke(outcome) as? String ?: ""
}

/**
 * 占位设置 DAO。
 *
 * 引擎解析方法不读取设置，这里只满足构造参数。
 *
 * @author Joker.X
 */
private object NoopSettingsDao : AiSettingsDao {
    override suspend fun upsert(entity: AiSettingsEntity) = Unit
    override suspend fun query(): AiSettingsEntity? = null
}

/**
 * 占位完成校验开关数据源。
 *
 * @author Joker.X
 */
private object NoopVerifyDataSource : AiTaskVerifyStoreDataSource {
    override suspend fun readEnabled(): Boolean = false
    override suspend fun writeEnabled(enabled: Boolean) = Unit
}

/**
 * 占位小窗开关数据源。
 *
 * @author Joker.X
 */
private object NoopPipDataSource : AiPipStoreDataSource {
    override suspend fun readEnabled(): Boolean = false
    override suspend fun writeEnabled(enabled: Boolean) = Unit
    override suspend fun readOperable(): Boolean = false
    override suspend fun writeOperable(operable: Boolean) = Unit
}

/**
 * 占位云端模型 DAO。
 *
 * @author Joker.X
 */
private object NoopCloudModelDao : AiCloudModelDao {
    override suspend fun insertAll(models: List<AiCloudModelEntity>) = Unit
    override suspend fun clear() = Unit
    override suspend fun queryAll(): List<AiCloudModelEntity> = emptyList()
    override fun observeAll(): Flow<List<AiCloudModelEntity>> = flowOf(emptyList())
}
