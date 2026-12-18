package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import android.net.Uri
import com.joker.defthand.feature.ai.api.database.entity.AiMessageEntity
import com.joker.defthand.feature.ai.api.database.entity.AiMessageTypes
import com.joker.defthand.feature.ai.api.datastore.GeminiImageConfig
import com.joker.defthand.feature.ai.api.datastore.ImageGenAspectRatio
import com.joker.defthand.feature.ai.api.datastore.ImageGenBackend
import com.joker.defthand.feature.ai.api.datastore.ImageGenResolution
import com.joker.defthand.feature.ai.api.datastore.ImageGenSettings
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.imagegen.ImageGenRuntimeConfig
import com.joker.defthand.feature.ai.api.repository.ImageGenSettingsRepository
import com.joker.defthand.feature.ai.impl.model.AiComposerAttachment
import com.joker.defthand.feature.ai.impl.runtime.imagegen.GeneratedImageActivityPayload
import com.joker.defthand.feature.ai.impl.runtime.imagegen.GeneratedImageBatchInput
import com.joker.defthand.feature.ai.impl.runtime.imagegen.GeneratedImageFileStore
import com.joker.defthand.feature.ai.impl.runtime.imagegen.GeneratedImageRecord
import com.joker.defthand.feature.ai.impl.runtime.imagegen.GeneratedImageRepository
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenConversationHistory
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenHttpClients
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenInputImage
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenReferencePreparer
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenRunContext
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenRunContextHolder
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenToolCatalog
import java.io.File
import java.nio.file.Files
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentImageGenToolCatalog
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolCatalog
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolRequirementRegistry
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer

/**
 * generate_image 工具执行、参考图解析与菜单发布测试。
 *
 * @author Joker.X
 */
class GenerateImageToolHandlerTest {

    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 1, 2, 3)
    private val pngBase64 = Base64.getEncoder().encodeToString(png)
    private val json = Json { ignoreUnknownKeys = true }

    private class Transport(
        var responder: (Request, String) -> Response,
    ) {
        val bodies = CopyOnWriteArrayList<String>()
        val paths = CopyOnWriteArrayList<String>()
        val client: OkHttpClient = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val buffer = Buffer()
            req.body?.writeTo(buffer)
            val body = buffer.readUtf8()
            bodies += body
            paths += req.url.toString()
            responder(req, body)
        }.build()
    }

    private fun response(request: Request, code: Int, body: String): Response = Response.Builder()
        .request(request).protocol(Protocol.HTTP_1_1).code(code).message("m")
        .body(body.toResponseBody("application/json".toMediaType())).build()

    private fun successTransport() = Transport { req, _ ->
        response(req, 200, "{\"steps\":[{\"type\":\"model_output\",\"content\":[{\"type\":\"image\",\"mime_type\":\"image/png\",\"data\":\"$pngBase64\"}]}]}")
    }

    private class TempGeneratedImageRepository : GeneratedImageRepository {
        val dir: File = Files.createTempDirectory("imagegen-handler-test").toFile().apply { deleteOnExit() }
        val store = GeneratedImageFileStore(dir) { 512 to 384 }
        override fun listRecords(): List<GeneratedImageRecord> = store.listRecords()
        override fun saveGeneratedImagesBatch(inputs: List<GeneratedImageBatchInput>, sessionKey: String?, beforeCommit: () -> Unit): List<GeneratedImageRecord> =
            store.saveGeneratedImagesBatch(inputs, sessionKey, beforeCommit)
        override fun saveGeneratedImage(bytes: ByteArray, mimeType: String, prompt: String, model: String, backend: String): GeneratedImageRecord =
            store.saveGeneratedImage(bytes, mimeType, prompt, model, backend)
        override fun findById(id: String): GeneratedImageRecord? = store.findById(id)
        override fun deleteRecord(filePath: String): Boolean = store.deleteRecord(filePath)
        override fun clearAll(): Int = store.clearAll()
        override fun totalStorageBytes(): Long = store.totalStorageBytes()
        override fun isManagedFile(file: File): Boolean = store.isManagedFile(file)
        override fun latestGeneratedId(sessionKey: String?): String? = store.latestGeneratedId(sessionKey)
        override fun saveToSystemGallery(source: String): Result<Uri> = Result.failure(UnsupportedOperationException())
        override fun shareImage(source: String): Result<Unit> = Result.failure(UnsupportedOperationException())
        override fun toComposerAttachment(record: GeneratedImageRecord): AiComposerAttachment.Image? = null
    }

    private class History(var messages: List<AiMessageEntity> = emptyList()) : ImageGenConversationHistory {
        override suspend fun messages(conversationId: String): List<AiMessageEntity> = messages
    }

    private val sizes = object : ImageGenReferencePreparer {
        override fun prepare(rawBytes: ByteArray, rawMimeType: String): ImageGenInputImage = ImageGenInputImage(rawBytes, "image/png", 512, 384)
    }

    private fun handler(
        settings: ImageGenSettings = ImageGenSettings(enabled = true),
        credentials: com.joker.defthand.feature.ai.api.datastore.ImageGenCredentials = com.joker.defthand.feature.ai.api.datastore.ImageGenCredentials(geminiApiKey = "gemini-key"),
        transport: Transport = successTransport(),
        history: History = History(),
        repo: TempGeneratedImageRepository = TempGeneratedImageRepository(),
        runContext: ImageGenRunContextHolder = ImageGenRunContextHolder().apply {
            publish(ImageGenRunContext(conversationId = "conv-1", sessionKey = "conv-1", isCancelled = { false }))
        },
    ): Triple<GenerateImageToolHandler, Transport, TempGeneratedImageRepository> {
        val repository = ImageGenSettingsRepository(
            FakeImageGenSettingsStore(settings),
            FakeImageGenCredentialsStore(credentials),
            FakeAiProviderConfigRepository(),
        )
        return Triple(
            GenerateImageToolHandler(
                settingsRepository = repository,
                generatedImageRepository = repo,
                messageRepository = history,
                runContextHolder = runContext,
                httpClients = ImageGenHttpClients(transport.client),
                referencePreparer = sizes,
            ),
            transport,
            repo,
        )
    }

    private fun parse(text: String): JsonObject = json.parseToJsonElement(text).jsonObject

    private suspend fun GenerateImageToolHandler.executeArgs(
        prompt: String,
        aspectRatio: String? = null,
        resolution: String? = null,
        count: Int? = null,
        referenceImages: List<String>? = null,
    ): AgentToolOutcome {
        val args = buildJsonObject {
            put("prompt", prompt)
            if (aspectRatio != null) put("aspect_ratio", aspectRatio)
            if (resolution != null) put("resolution", resolution)
            if (count != null) put("count", count)
            if (referenceImages != null) {
                put("reference_images", JsonArray(referenceImages.map { JsonPrimitive(it) }))
            }
        }
        return execute(args)
    }


    @Test
    fun rejectsBlankPromptDisabledAndMissingKey() = runBlocking {
        val (handler, _, _) = handler()
        val blank = handler.executeArgs(prompt = "  ")
        assertEquals("EMPTY_PROMPT", blank.payload["code"]!!.jsonPrimitive.content)
        assertEquals(false, blank.payload["ok"]!!.jsonPrimitive.booleanOrNull)
        assertEquals(null, GeneratedImageActivityPayload.decode(blank.command))

        val (disabledHandler, disabledTransport, _) = handler(settings = ImageGenSettings(enabled = false))
        val disabled = disabledHandler.executeArgs(prompt = "cat")
        assertEquals("IMAGE_GEN_DISABLED", disabled.payload["code"]!!.jsonPrimitive.content)
        assertTrue(disabledTransport.paths.isEmpty())

        val (missingKeyHandler, missingKeyTransport, _) = handler(credentials = com.joker.defthand.feature.ai.api.datastore.ImageGenCredentials())
        val missing = missingKeyHandler.executeArgs(prompt = "cat")
        assertEquals("IMAGE_GEN_MISSING_API_KEY", missing.payload["code"]!!.jsonPrimitive.content)
        assertTrue(missingKeyTransport.paths.isEmpty())
    }

    @Test
    fun generatesImagePersistsAndReturnsChatPayload() = runBlocking {
        val (handler, transport, repo) = handler()
        val outcome = handler.executeArgs(prompt = "A cat in the rain")
        assertEquals(true, outcome.payload["ok"]!!.jsonPrimitive.booleanOrNull)
        assertEquals(1, outcome.payload["count"]!!.jsonPrimitive.intOrNull)
        val images = outcome.payload["images"]!!.jsonArray
        assertEquals(1, images.size)
        val savedId = images[0].jsonObject["id"]!!.jsonPrimitive.content
        val record = assertNotNull(repo.findById(savedId))
        assertTrue(File(record.filePath).isFile)
        assertEquals(512, record.width)
        assertEquals("A cat in the rain", record.prompt)
        val payload = assertNotNull(GeneratedImageActivityPayload.decode(outcome.command))
        assertEquals(savedId, payload.images.single().id)
        assertEquals(record.filePath, payload.images.single().filePath)
        assertEquals("gemini-nano-banana-2.1", payload.model)
        assertEquals("gemini", payload.backend)
        assertEquals(null, payload.errorMessage)
        assertEquals(1, transport.paths.size)
        assertTrue(transport.paths.single().endsWith("/interactions"))
        val body = parse(transport.bodies.single())
        assertEquals("gemini-nano-banana-2.1", body["model"]!!.jsonPrimitive.content)
        assertEquals("A cat in the rain", body["input"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content)
    }

    @Test
    fun clampsCountAspectRatioAndResolutionToModelCapability() = runBlocking {
        val (handler, transport, _) = handler(
            settings = ImageGenSettings(
                enabled = true,
                backend = ImageGenBackend.GEMINI,
                defaultAspectRatio = ImageGenAspectRatio.RATIO_16_9,
                defaultResolution = ImageGenResolution.R_4K,
                gemini = GeminiImageConfig(model = "gemini-3.1-flash-lite-image"),
            ),
        )
        val outcome = handler.executeArgs(prompt = "sunset", resolution = "4K", count = 2)
        assertEquals(true, outcome.payload["ok"]!!.jsonPrimitive.booleanOrNull)
        val payload = assertNotNull(GeneratedImageActivityPayload.decode(outcome.command))
        assertEquals("1K", payload.resolution)
        assertEquals("16:9", payload.aspectRatio)
        assertEquals(2, payload.requestedCount)
        assertEquals(2, payload.images.size)
        assertEquals(2, transport.paths.size)
        val format = parse(transport.bodies[0])["response_format"]!!.jsonObject
        assertEquals("1K", format["image_size"]!!.jsonPrimitive.content)
        assertEquals("16:9", format["aspect_ratio"]!!.jsonPrimitive.content)

        val (bigHandler, bigTransport, _) = handler()
        val big = bigHandler.executeArgs(prompt = "sky", count = 9, resolution = "4K", aspectRatio = "4:3")
        val bigPayload = assertNotNull(GeneratedImageActivityPayload.decode(big.command))
        assertEquals(4, bigPayload.requestedCount)
        assertEquals(4, bigPayload.images.size)
        assertEquals(4, bigTransport.paths.size)
        val format2 = parse(bigTransport.bodies.first())["response_format"]!!.jsonObject
        assertEquals("4K", format2["image_size"]!!.jsonPrimitive.content)
        assertEquals("4:3", format2["aspect_ratio"]!!.jsonPrimitive.content)
    }

    @Test
    fun failureKeepsSanitizedReasonInChatPayload() = runBlocking {
        val unauthorized = Transport { req, _ ->
            response(req, 401, "{\"error\":{\"code\":\"invalid_api_key\",\"message\":\"Incorrect API key: gemini-key-secret\"},\"request_id\":\"r-77\"}")
        }
        val (handler, _, repo) = handler(transport = unauthorized)
        val outcome = handler.executeArgs(prompt = "cat")
        assertEquals(false, outcome.payload["ok"]!!.jsonPrimitive.booleanOrNull)
        assertEquals("HTTP_401_invalid_api_key", outcome.payload["code"]!!.jsonPrimitive.content)
        val payload = assertNotNull(GeneratedImageActivityPayload.decode(outcome.command))
        assertNotNull(payload.errorMessage)
        assertTrue(payload.errorMessage!!.contains("API Key 无效或未授权"))
        assertTrue(payload.errorMessage!!.contains("r-77"))
        assertFalse(payload.errorMessage!!.contains("gemini-key-secret"))
        assertTrue(payload.images.isEmpty())
        assertEquals(0, repo.listRecords().size)
    }

    @Test
    fun resolvesLatestUserImageAndRejectsMissingUserImage() = runBlocking {
        val runContext = ImageGenRunContextHolder().apply {
            publish(
                ImageGenRunContext(
                    conversationId = "conv-1",
                    sessionKey = "conv-1",
                    currentTurnUserImages = listOf("data:image/png;base64,$pngBase64"),
                    isCancelled = { false },
                ),
            )
        }
        val (handler, transport, _) = handler(runContext = runContext)
        val outcome = handler.executeArgs(prompt = "turn it blue", referenceImages = listOf("latest_user_image"))
        assertEquals(true, outcome.payload["ok"]!!.jsonPrimitive.booleanOrNull)
        val payload = assertNotNull(GeneratedImageActivityPayload.decode(outcome.command))
        assertEquals(1, payload.referenceCount)
        val input = parse(transport.bodies.single())["input"]!!.jsonArray
        assertEquals("image", input[1].jsonObject["type"]!!.jsonPrimitive.content)
        assertTrue(input[1].jsonObject["data"]!!.jsonPrimitive.content.isNotEmpty())

        val (noUserHandler, noUserTransport, _) = handler(history = History(), runContext = ImageGenRunContextHolder())
        val missing = noUserHandler.executeArgs(prompt = "edit", referenceImages = listOf("latest_user_image"))
        assertEquals("REFERENCE_IMAGE_NOT_FOUND", missing.payload["code"]!!.jsonPrimitive.content)
        assertTrue(noUserTransport.paths.isEmpty())
    }

    @Test
    fun resolvesLatestGeneratedImageByIdAndRejectsForeignPathsAndExcessReferences() = runBlocking {
        val repo = TempGeneratedImageRepository()
        val first = repo.saveGeneratedImage(png, "image/png", "cat", "gemini-nano-banana-2.1", "gemini")
        val second = repo.saveGeneratedImage(png, "image/png", "dog", "gemini-nano-banana-2.1", "gemini")
        val previousPayload = GeneratedImageActivityPayload(
            prompt = "cat",
            model = "gemini-nano-banana-2.1",
            backend = "gemini",
            images = listOf(
                GeneratedImageActivityPayload.GeneratedImageItem(second.id, second.filePath, second.mimeType, second.width, second.height),
            ),
        )
        val history = History(
            listOf(
                AiMessageEntity(id = "m1", conversationId = "conv-1", sortIndex = 1, type = AiMessageTypes.TOOL, toolName = "generate_image", toolStatus = "succeeded", content = previousPayload.encode()),
            ),
        )
        val (handler, transport, _) = handler(history = history, repo = repo)
        val latest = handler.executeArgs(prompt = "more detail", referenceImages = listOf("latest_generated_image"))
        assertEquals(true, latest.payload["ok"]!!.jsonPrimitive.booleanOrNull)
        assertEquals(1, assertNotNull(GeneratedImageActivityPayload.decode(latest.command)).referenceCount)
        assertTrue(parse(transport.bodies.single())["input"]!!.jsonArray.size == 2)

        val byId = handler.executeArgs(prompt = "use first", referenceImages = listOf(first.id))
        assertEquals(true, byId.payload["ok"]!!.jsonPrimitive.booleanOrNull)
        val unknownId = handler.executeArgs(prompt = "missing", referenceImages = listOf("img_missing_asset"))
        assertEquals("REFERENCE_IMAGE_NOT_FOUND", unknownId.payload["code"]!!.jsonPrimitive.content)

        val outside = Files.createTempFile("foreign-secret", ".png").toFile().apply { deleteOnExit() }
        outside.writeBytes(png)
        val foreign = handler.executeArgs(prompt = "steal", referenceImages = listOf(outside.absolutePath))
        assertEquals("REFERENCE_PATH_FORBIDDEN", foreign.payload["code"]!!.jsonPrimitive.content)
        val forbiddenPayload = assertNotNull(GeneratedImageActivityPayload.decode(foreign.command))
        assertNotNull(forbiddenPayload.errorMessage)
        assertFalse(foreign.payload.toString().contains(outside.absolutePath))

        val (liteHandler, liteTransport, _) = handler(
            settings = ImageGenSettings(enabled = true, gemini = GeminiImageConfig(model = "gemini-3.1-flash-lite-image")),
            repo = repo,
        )
        val tooMany = liteHandler.executeArgs(prompt = "both", referenceImages = listOf(first.id, second.id))
        assertEquals("TOO_MANY_REFERENCE_IMAGES", tooMany.payload["code"]!!.jsonPrimitive.content)
        assertTrue(liteTransport.paths.isEmpty())
    }

    @Test
    fun toolIsPublishedOnlyWhenEnabled() {
        val registry = DefaultAgentToolRequirementRegistry()
        val catalog = DefaultAgentToolCatalog(registry, DefaultAgentToolCatalog.defaultSections())
        val capabilities = com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities(rootAvailable = true)
        val disabledSchemas = catalog.schemas(capabilities, AgentToolCatalogOptions())
        assertFalse(disabledSchemas.any { it.jsonObject["function"]!!.jsonObject["name"]!!.jsonPrimitive.content == ImageGenToolCatalog.TOOL_NAME })
        val disabledDescriptors = catalog.descriptors(capabilities, AgentToolCatalogOptions())
        assertFalse(disabledDescriptors.any { it.name == ImageGenToolCatalog.TOOL_NAME })
        assertTrue(AgentImageGenToolCatalog().descriptors(AgentToolCatalogOptions(imageGenTools = false), capabilities).isEmpty())
        assertNotNull(registry.find(ImageGenToolCatalog.TOOL_NAME))

        val enabled = catalog.schemas(capabilities, AgentToolCatalogOptions(imageGenTools = true))
        val schema = enabled.single { it.jsonObject["function"]!!.jsonObject["name"]!!.jsonPrimitive.content == ImageGenToolCatalog.TOOL_NAME }
        val fn = schema.jsonObject["function"]!!.jsonObject
        assertEquals("generate_image", fn["name"]!!.jsonPrimitive.content)
        val params = fn["parameters"]!!.jsonObject
        assertEquals(listOf("prompt"), (params["required"] as JsonArray).map { it.jsonPrimitive.content })
        val properties = params["properties"]!!.jsonObject
        assertEquals("string", properties["prompt"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        val ratios = properties["aspect_ratio"]!!.jsonObject["enum"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertEquals(listOf("auto", "1:1", "16:9", "9:16", "4:3", "3:4", "3:2", "2:3"), ratios)
        val resolutions = properties["resolution"]!!.jsonObject["enum"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertEquals(listOf("1K", "2K", "4K"), resolutions)
        val count = properties["count"]!!.jsonObject
        assertEquals("integer", count["type"]!!.jsonPrimitive.content)
        assertEquals(1, count["minimum"]!!.jsonPrimitive.intOrNull)
        assertEquals(4, count["maximum"]!!.jsonPrimitive.intOrNull)
        val refs = properties["reference_images"]!!.jsonObject
        assertEquals("array", refs["type"]!!.jsonPrimitive.content)
        assertTrue(refs["description"]!!.jsonPrimitive.content.contains("latest_user_image"))
        assertTrue(refs["description"]!!.jsonPrimitive.content.contains("latest_generated_image"))
    }
}