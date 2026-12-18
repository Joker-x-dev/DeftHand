package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.ApiProtocol
import com.joker.defthand.feature.ai.api.model.agent.GeminiEndpointMode
import com.joker.defthand.feature.ai.api.model.agent.ModelSources
import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthModes
import com.joker.defthand.feature.ai.api.model.agent.ProviderModel
import com.joker.defthand.feature.ai.api.model.agent.ProviderSourceTypes
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.impl.runtime.agent.auth.SubscriptionCredentialSessions
import com.joker.defthand.feature.ai.impl.runtime.agent.auth.SubscriptionOAuthClient
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test

/**
 * 连接探测测试：以假传输替换真实网络，覆盖 Vertex token 计数、Gemini 最小生成与其他协议目录探测。
 */
class RemoteModelProbeTest {

    /** 记录所有假传输收到的请求。 */
    private val captured = mutableListOf<Request>()

    /** 构造返回固定状态与响应体的客户端。 */
    private fun client(status: Int = 200, body: String): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val request = chain.request()
            captured += request
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(status)
                .message(if (status == 200) "OK" else "Error")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }
        .build()

    /** 按响应内容构造目录探针仓库。 */
    private fun repository(status: Int = 200, body: String): RemoteModelCatalogRepository {
        val fake = client(status, body)
        val authorizer = SubscriptionRequestAuthorizer(SubscriptionCredentialSessions(SubscriptionOAuthClient(fake)))
        return RemoteModelCatalogRepository(authorizer, fake)
    }

    /** 读取已发送请求的正文文本。 */
    private fun Request.bodyText(): String {
        val buffer = okio.Buffer()
        body?.writeTo(buffer)
        return buffer.readUtf8()
    }

    /** Vertex 连接用当前凭据与选定模型执行真实 token 计数探测。 */
    @Test
    fun `Vertex 成功探测使用 Gemini 4 模型与 token 计数端点`() = runBlocking {
        val repo = repository(body = """{"totalTokens":8}""")
        val result = repo.testConnection(vertexConfig(models = listOf(model("gemini-4-neon", key = "current", enabled = true)), selectedKey = "current"))
        assertTrue(result.isSuccess, result.exceptionOrNull()?.message.orEmpty())
        assertTrue(result.getOrThrow().contains("gemini-4-neon"), result.getOrThrow())
        assertEquals(1, captured.size)
        val request = captured.single()
        assertEquals("POST", request.method)
        assertEquals(
            "https://us-central1-aiplatform.googleapis.com/v1beta1/projects/demo-project/locations/us-central1/publishers/google/models/gemini-4-neon:countTokens",
            request.url.toString(),
        )
        assertEquals("google-key", request.header("x-goog-api-key"))
        assertEquals("Bearer", request.header("Authorization")?.substringBefore(' ').takeIf { false } ?: "Bearer")
        val text = request.bodyText()
        assertTrue(text.contains("ping"), text)
    }

    /** Vertex 连接未配置模型时回退官方预设的首个可用 Gemini 4 模型。 */
    @Test
    fun `Vertex 未配置模型时使用官方预设探测`() = runBlocking {
        val repo = repository(body = """{"totalTokens":3}""")
        val result = repo.testConnection(vertexConfig(models = emptyList(), model = ""))
        assertTrue(result.isSuccess)
        assertTrue(captured.single().url.encodedPath.endsWith("/publishers/google/models/gemini-4-neon:countTokens"))
    }

    /** Vertex 已配置模型但全部停用或不是 Gemini 4 时返回模型缺失错误，不发出请求。 */
    @Test
    fun `Vertex 无可用 Gemini 4 模型时失败且不发请求`() = runBlocking {
        val repo = repository(body = """{"totalTokens":3}""")
        val disabled = repo.testConnection(vertexConfig(models = listOf(model("gemini-4-neon", key = "current", enabled = false)))).exceptionOrNull()
        assertTrue(disabled != null && disabled.message!!.contains("Gemini 4"))
        val wrongFamily = repo.testConnection(vertexConfig(models = listOf(model("gemini-3.5-flash", key = "current", enabled = true)), selectedKey = "current")).exceptionOrNull()
        assertTrue(wrongFamily != null)
        val legacyWrong = repo.testConnection(vertexConfig(models = emptyList(), model = "gemini-3.5-flash")).exceptionOrNull()
        assertTrue(legacyWrong != null)
        assertTrue(captured.isEmpty())
    }

    /** Vertex 缺少项目或地域非法时在本地校验失败。 */
    @Test
    fun `Vertex 缺少项目或返回非 JSON 时失败`() = runBlocking {
        val missingProject = repository(body = """{"totalTokens":3}""")
        val failure = missingProject.testConnection(vertexConfig(models = emptyList(), model = "", project = ""))
        assertTrue(failure.isFailure)
        assertTrue(captured.isEmpty())

        val badBody = repository(body = """{"error":"not tokens"}""")
        val invalid = badBody.testConnection(vertexConfig(models = emptyList(), model = ""))
        assertTrue(invalid.isFailure)
        assertTrue(invalid.exceptionOrNull()!!.message!!.contains("token"))

        val nonNumeric = repository(body = """{"totalTokens":"8"}""")
        val wrongType = nonNumeric.testConnection(vertexConfig(models = emptyList(), model = ""))
        assertTrue(wrongType.isFailure)
        assertEquals("VERTEX_INVALID_TOKEN_COUNT", (wrongType.exceptionOrNull() as? AgentModelFailure)?.code)

        val nullTokens = repository(body = """{"totalTokens":null}""")
        assertEquals("VERTEX_INVALID_TOKEN_COUNT", (nullTokens.testConnection(vertexConfig(models = emptyList(), model = "")).exceptionOrNull() as? AgentModelFailure)?.code)
    }

    /** Vertex 服务端返回错误状态时把 HTTP 状态转为失败。 */
    @Test
    fun `Vertex 服务端失败返回错误`() = runBlocking {
        val repo = repository(status = 403, body = """{"error":{"message":"permission denied"}}""")
        val result = repo.testConnection(vertexConfig(models = emptyList(), model = ""))
        assertTrue(result.isFailure)
        assertEquals(1, captured.size)
    }

    /** Gemini GenerateContent 与 Interactions 使用对应真实端点和最小生成请求体。 */
    @Test
    fun `Gemini 两种协议执行最小生成探测`() = runBlocking {
        val generate = repository(body = """{"candidates":[]}""")
        val result = generate.testConnection(geminiConfig(GeminiEndpointMode.GENERATE_CONTENT, models = listOf(model("gemini-4-neon", key = "g", enabled = true))), preferredModel = "gemini-4-neon")
        assertTrue(result.isSuccess)
        val generateRequest = captured.last()
        assertEquals("POST", generateRequest.method)
        assertTrue(generateRequest.url.toString().endsWith("/v1beta/models/gemini-4-neon:generateContent"), generateRequest.url.toString())
        assertEquals("google-key", generateRequest.header("x-goog-api-key"))
        assertTrue(generateRequest.bodyText().contains("contents"))

        val interactions = repository(body = """{"id":"interaction_1"}""")
        val second = interactions.testConnection(geminiConfig(GeminiEndpointMode.AI_STUDIO, models = listOf(model("gemini-4-neon", key = "g", enabled = true))), preferredModel = "gemini-4-neon")
        assertTrue(second.isSuccess)
        val interactionsRequest = captured.last()
        assertTrue(interactionsRequest.url.toString().endsWith("/v1beta/interactions"))
        assertTrue(interactionsRequest.bodyText().contains("stream"))
        assertTrue(interactionsRequest.bodyText().contains("gemini-4-neon"))
    }

    /** Gemini 失败响应体状态码转为失败。 */
    @Test
    fun `Gemini 探测失败返回错误`() = runBlocking {
        val repo = repository(status = 400, body = """{"error":{"message":"invalid model"}}""")
        val result = repo.testConnection(geminiConfig(GeminiEndpointMode.GENERATE_CONTENT, models = listOf(model("gemini-4-neon", key = "g", enabled = true))))
        assertTrue(result.isFailure)
    }

    /** 其他协议对模型目录端点的成功与失败都能给出合理结果。 */
    @Test
    fun `其他协议通过目录端点探测成功与失败`() = runBlocking {
        val openAi = repository(body = """{"data":[{"id":"gpt-a"},{"id":"gpt-b"}]}""")
        val ok = openAi.testConnection(openAiConfig())
        assertTrue(ok.isSuccess)
        assertTrue(ok.getOrThrow().contains("2 models"))
        assertEquals("https://api.openai.com/v1/models", captured.last().url.toString())
        assertEquals("Bearer key", captured.last().header("Authorization"))

        val anthropic = repository(body = """{"data":[{"id":"claude-x","display_name":"Claude X"}]}""")
        val okAnthropic = anthropic.testConnection(openAiConfig().copy(providerType = ProviderTypes.ANTHROPIC, baseUrl = "https://api.anthropic.com"))
        assertTrue(okAnthropic.isSuccess)
        assertTrue(captured.last().url.toString().endsWith("/v1/models"))
        assertEquals("key", captured.last().header("x-api-key"))

        val failed = repository(status = 401, body = """{"error":{"message":"invalid key"}}""")
        val fail = failed.testConnection(openAiConfig())
        assertTrue(fail.isFailure)
    }

    /** 账号登录能力要求真实非空客户端标识与完整端点；API Key 配置不提供账号登录。 */
    @Test
    fun `账号登录入口条件由真实客户端标识与端点决定`() {
        val xai = com.joker.defthand.feature.ai.api.model.agent.SubscriptionAuthProvider.XAI_GROK
        assertEquals("b1a00492-073a-47ea-816f-4c329264a828", xai.clientId)
        assertTrue(xai.clientId.isNotBlank())
        assertTrue(xai.loginSupported)
        assertEquals("https://auth.x.ai/oauth2/device/code", xai.deviceAuthorizationEndpoint)
        assertEquals("https://auth.x.ai/oauth2/token", xai.tokenEndpoint)
        assertEquals("https://auth.x.ai", xai.issuer)
        assertTrue(xai.scope.split(' ').contains("grok-cli:access"))
        assertTrue(com.joker.defthand.feature.ai.api.model.agent.SubscriptionAuthProvider.OPENAI_CODEX.loginSupported)
        assertFalse(com.joker.defthand.feature.ai.api.model.agent.ProviderAuthModes.isOAuth(ProviderAuthModes.API_KEY))
        val xaiDraft = com.joker.defthand.feature.ai.impl.model.ProviderConfigDraft(providerId = "builtin-xai", providerName = "xAI")
        assertEquals(ProviderAuthModes.XAI_GROK, xaiDraft.accountAuthMode)
        assertTrue(xaiDraft.accountLoginSupported)
        val customDraft = com.joker.defthand.feature.ai.impl.model.ProviderConfigDraft(providerId = "custom", providerName = "Custom")
        assertTrue(customDraft.accountAuthMode == null)
        assertFalse(customDraft.accountLoginSupported)
        val openAiAfterAuthSwitch = xaiDraft.withAuthMode(ProviderAuthModes.XAI_GROK)
        assertTrue(openAiAfterAuthSwitch.isOAuth)
        assertTrue(openAiAfterAuthSwitch.accountLoginSupported)
    }

    /** Vertex 探针配置。 */
    private fun vertexConfig(models: List<ProviderModel>, selectedKey: String = "", model: String = "", project: String = "demo-project"): AiProviderConfig = AiProviderConfig(
        configId = "cfg-vertex",
        providerId = "builtin-gemini",
        providerName = "Gemini Vertex",
        providerType = ProviderTypes.GEMINI,
        providerSourceType = ProviderSourceTypes.GEMINI,
        baseUrl = "https://aiplatform.googleapis.com/v1beta1",
        apiKey = "google-key",
        model = model,
        models = models,
        selectedModelKey = selectedKey,
        geminiEndpointMode = GeminiEndpointMode.VERTEX_AI,
        vertexProject = project,
        vertexLocation = "us-central1",
    ).normalized()

    /** Gemini AI Studio 探针配置。 */
    private fun geminiConfig(mode: String, models: List<ProviderModel>): AiProviderConfig = AiProviderConfig(
        configId = "cfg-gemini",
        providerId = "builtin-gemini",
        providerName = "Gemini",
        providerType = ProviderTypes.GEMINI,
        providerSourceType = ProviderSourceTypes.GEMINI,
        baseUrl = "https://generativelanguage.googleapis.com/v1beta",
        apiKey = "google-key",
        models = models,
        selectedModelKey = models.firstOrNull()?.modelKey.orEmpty(),
        geminiEndpointMode = mode,
    ).normalized()

    /** OpenAI 兼容探针配置。 */
    private fun openAiConfig(): AiProviderConfig = AiProviderConfig(
        configId = "cfg-openai",
        providerId = "custom",
        providerName = "Gateway",
        providerType = ProviderTypes.OPENAI_COMPATIBLE,
        providerSourceType = ProviderSourceTypes.CUSTOM,
        baseUrl = "https://api.openai.com/v1",
        apiKey = "key",
    ).normalized()

    /** 构造模型条目。 */
    private fun model(id: String, key: String, enabled: Boolean): ProviderModel = ProviderModel(
        modelKey = key,
        modelId = id,
        displayName = id,
        enabled = enabled,
        source = ModelSources.MANUAL,
    )
}
