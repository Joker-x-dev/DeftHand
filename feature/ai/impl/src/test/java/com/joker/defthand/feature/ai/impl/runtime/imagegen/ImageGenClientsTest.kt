package com.joker.defthand.feature.ai.impl.runtime.imagegen

import com.joker.defthand.feature.ai.api.datastore.ImageGenAspectRatio
import com.joker.defthand.feature.ai.api.datastore.ImageGenBackend
import com.joker.defthand.feature.ai.api.datastore.ImageGenGeminiEndpoint
import com.joker.defthand.feature.ai.api.datastore.ImageGenResolution
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.feature.ai.api.model.imagegen.ImageGenRuntimeConfig
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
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
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer

/**
 * 生图协议客户端测试。
 *
 * 使用假传输核对六个渠道的请求构造、认证头、参考图参数、响应解析、错误收敛、取消与重定向拦截，
 * 不发起真实网络请求。
 *
 * @author Joker.X
 */
class ImageGenClientsTest {

    private val samplePngBytes = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
        0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
    )
    private val samplePngBase64 = Base64.getEncoder().encodeToString(samplePngBytes)
    private val sampleJpegBytes = byteArrayOf(
        0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(),
        0x00, 0x10, 0x4A, 0x46, 0x49, 0x46,
    )
    private val json = Json { ignoreUnknownKeys = true }
    private val ref = ImageGenInputImage(samplePngBytes, "image/png", 800, 600)

    private fun config(
        backend: ImageGenBackend,
        model: String,
        baseUrl: String,
        apiKey: String = "test-key",
        headers: List<ProviderCustomHeader> = emptyList(),
        resolution: ImageGenResolution = ImageGenResolution.R_1K,
        endpointMode: String = ImageGenGeminiEndpoint.AI_STUDIO,
        vertexProject: String = "",
        vertexLocation: String = "global",
        quality: String = "auto",
        watermark: Boolean = false,
        promptExtend: Boolean = true,
    ) = ImageGenRuntimeConfig(
        enabled = true,
        backend = backend,
        model = model,
        baseUrl = baseUrl,
        apiKey = apiKey,
        defaultAspectRatio = ImageGenAspectRatio.AUTO,
        defaultResolution = resolution,
        customHeaders = headers,
        geminiEndpointMode = endpointMode,
        vertexProject = vertexProject,
        vertexLocation = vertexLocation,
        openAiQuality = quality,
        watermark = watermark,
        promptExtend = promptExtend,
    )

    private class Recorded(
        val url: String,
        val method: String,
        val headers: Map<String, String>,
        val body: String,
    )

    private class FakeTransport(
        private val handler: (Request, Recorded) -> Response,
    ) {
        val recorded = CopyOnWriteArrayList<Recorded>()
        val client: OkHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                val buffer = Buffer()
                request.body?.writeTo(buffer)
                val rec = Recorded(
                    url = request.url.toString(),
                    method = request.method,
                    headers = request.headers.names().associateWith { name -> request.headers[name].orEmpty() },
                    body = buffer.readUtf8(),
                )
                recorded += rec
                handler(request, rec)
            }
            .build()
    }

    private fun response(request: Request, code: Int, body: String, contentType: String = "application/json"): Response =
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code in 200..299) "OK" else "Error")
            .body(body.toResponseBody(contentType.toMediaType()))
            .build()

    private fun okJson(body: String) = FakeTransport { req, _ -> response(req, 200, body) }

    private fun jsonObject(text: String): JsonObject = json.parseToJsonElement(text).jsonObject

    @Test
    fun geminiInteractionsBuildsRequestWithReferencesAndParsesFinalImagesOnly() {
        val transport = okJson(
            "{\"steps\":[{\"type\":\"thought\",\"content\":[{\"type\":\"image\",\"data\":\"dGhvdWdodA==\"}]}," +
                "{\"type\":\"model_output\",\"content\":[{\"type\":\"text\",\"text\":\"done\"},{\"type\":\"image\",\"mime_type\":\"image/png\",\"data\":\"$samplePngBase64\"}]}]}",
        )
        val cfg = config(
            ImageGenBackend.GEMINI,
            "gemini-nano-banana-2.1",
            "https://generativelanguage.googleapis.com/v1beta",
            headers = listOf(ProviderCustomHeader("X-Custom", "value")),
        )
        val out = ImageGenClient.generate(
            cfg,
            ImageGenRequest("A cozy cafe", ImageGenAspectRatio.RATIO_16_9, ImageGenResolution.R_4K, referenceImages = listOf(ref)),
            httpClient = transport.client,
        )
        assertEquals(1, out.size)
        assertEquals("image/png", out.first().mimeType)
        assertTrue(out.first().bytes.contentEquals(samplePngBytes))
        assertEquals(1, transport.recorded.size)
        val req = transport.recorded.first()
        assertEquals("https://generativelanguage.googleapis.com/v1beta/interactions", req.url)
        assertEquals("test-key", req.headers["x-goog-api-key"] ?: req.headers["X-Goog-Api-Key"])
        assertEquals("value", req.headers["X-Custom"] ?: req.headers["x-custom"])
        val body = jsonObject(req.body)
        assertEquals("gemini-nano-banana-2.1", body["model"]!!.jsonPrimitive.content)
        assertEquals(false, body["store"]!!.jsonPrimitive.booleanOrNull)
        val format = body["response_format"]!!.jsonObject
        assertEquals("4K", format["image_size"]!!.jsonPrimitive.content)
        assertEquals("16:9", format["aspect_ratio"]!!.jsonPrimitive.content)
        val input = body["input"]!!.jsonArray
        val imagePart = input[1].jsonObject
        assertEquals("image", imagePart["type"]!!.jsonPrimitive.content)
        assertEquals(samplePngBase64, imagePart["data"]!!.jsonPrimitive.content)
        assertEquals("image/png", imagePart["mime_type"]!!.jsonPrimitive.content)
    }

    @Test
    fun geminiVertexAndLiteCapabilityClamp() {
        val legacyBody = ImageGenClient.buildGeminiVertexBody(
            config(ImageGenBackend.GEMINI, "gemini-2.5-flash-image", ImageGenGeminiEndpoint.DEFAULT_VERTEX_BASE_URL, endpointMode = ImageGenGeminiEndpoint.VERTEX_AI),
            ImageGenRequest("cat", resolution = ImageGenResolution.R_2K),
        )
        assertFalse(legacyBody["generationConfig"]!!.jsonObject.containsKey("imageConfig"))
        val liteBody = ImageGenClient.buildGeminiVertexBody(
            config(ImageGenBackend.GEMINI, "gemini-3.1-flash-lite-image", ImageGenGeminiEndpoint.DEFAULT_VERTEX_BASE_URL, endpointMode = ImageGenGeminiEndpoint.VERTEX_AI),
            ImageGenRequest("cat", resolution = ImageGenResolution.R_4K),
        )
        assertEquals("1K", liteBody["generationConfig"]!!.jsonObject["imageConfig"]!!.jsonObject["imageSize"]!!.jsonPrimitive.content)
        val express = ImageGenClient.buildGeminiVertexBody(
            config(ImageGenBackend.GEMINI, "gemini-3.1-flash-image", ImageGenGeminiEndpoint.DEFAULT_VERTEX_BASE_URL, endpointMode = ImageGenGeminiEndpoint.VERTEX_AI),
            ImageGenRequest("cat"),
        )
        assertTrue(express["contents"]!!.jsonArray[0].jsonObject["parts"]!!.jsonArray[0].jsonObject.containsKey("text"))
        assertEquals(
            "https://aiplatform.googleapis.com/v1beta1/publishers/google/models/gemini-2.5-flash-image:generateContent",
            ImageGenUrls.resolveVertexImageUrl(config(ImageGenBackend.GEMINI, "gemini-2.5-flash-image", ImageGenGeminiEndpoint.DEFAULT_VERTEX_BASE_URL, endpointMode = ImageGenGeminiEndpoint.VERTEX_AI)),
        )
        assertEquals(
            "https://us-central1-aiplatform.googleapis.com/v1beta1/projects/proj/locations/us-central1/publishers/google/models/gemini-3.1-flash-image:generateContent",
            ImageGenUrls.resolveVertexImageUrl(config(ImageGenBackend.GEMINI, "gemini-3.1-flash-image", ImageGenGeminiEndpoint.DEFAULT_VERTEX_BASE_URL, endpointMode = ImageGenGeminiEndpoint.VERTEX_AI, vertexProject = "proj", vertexLocation = "us-central1")),
        )
        val transport = okJson("{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"x\"},{\"inlineData\":{\"mimeType\":\"image/png\",\"data\":\"$samplePngBase64\"}}]}}]}")
        val out = ImageGenClient.generate(
            config(ImageGenBackend.GEMINI, "gemini-3.1-flash-image", ImageGenGeminiEndpoint.DEFAULT_VERTEX_BASE_URL, endpointMode = ImageGenGeminiEndpoint.VERTEX_AI, vertexProject = "proj"),
            ImageGenRequest("cat"),
            httpClient = transport.client,
        )
        assertEquals(1, out.size)
        assertTrue(transport.recorded.single().url.contains("/projects/proj/locations/global/publishers/google/models/gemini-3.1-flash-image:generateContent"))
        assertFalse(jsonObject(transport.recorded.single().body)["generationConfig"]!!.jsonObject["imageConfig"]!!.jsonObject.containsKey("aspectRatio"))
    }

    @Test
    fun openAiGenerationsAndEditsMapQualityAndReferences() {
        val transport = okJson("{\"data\":[{\"b64_json\":\"$samplePngBase64\",\"revised_prompt\":\"A nicer cat\"}]}")
        val cfg = config(
            ImageGenBackend.OPENAI_COMPATIBLE,
            "gpt-image-2.6-flare",
            "https://api.openai.com/v1",
            apiKey = "sk-test",
            resolution = ImageGenResolution.R_1K,
        )
        val gen = ImageGenClient.generate(
            cfg,
            ImageGenRequest("cat", ImageGenAspectRatio.RATIO_16_9, ImageGenResolution.R_2K, count = 2),
            httpClient = transport.client,
        )
        assertEquals(1, gen.size)
        assertEquals("A nicer cat", gen.first().revisedPrompt)
        val genBody = jsonObject(transport.recorded.single().body)
        assertEquals("1536x1024", genBody["size"]!!.jsonPrimitive.content)
        assertEquals(2, genBody["n"]!!.jsonPrimitive.intOrNull)
        assertEquals("high", genBody["quality"]!!.jsonPrimitive.content)
        assertEquals("Bearer sk-test", transport.recorded.single().headers["Authorization"] ?: transport.recorded.single().headers["authorization"])
        assertTrue(transport.recorded.single().url.endsWith("/images/generations"))

        val editMultipart = ImageGenClient.buildOpenAiEditsMultipart(
            cfg.copy(openAiQuality = "medium"),
            ImageGenRequest(
                prompt = "Add sunglasses",
                aspectRatio = ImageGenAspectRatio.RATIO_16_9,
                resolution = ImageGenResolution.R_1K,
                referenceImages = listOf(ref, ImageGenInputImage(sampleJpegBytes, "image/jpeg", 640, 480)),
            ),
        )
        val partHeaders = editMultipart.parts.mapNotNull { it.headers?.get("Content-Disposition") }
        assertTrue(partHeaders.any { it.contains("name=\"quality\"") })
        assertTrue(partHeaders.any { it.contains("name=\"size\"") })
        assertEquals(2, partHeaders.count { it.contains("name=\"image[]\"") })
        assertTrue(partHeaders.any { it.contains("ref_1.jpg") })
        val editTransport = okJson("{\"data\":[{\"b64_json\":\"$samplePngBase64\"}]}")
        ImageGenClient.generate(
            cfg,
            ImageGenRequest("Add sunglasses", referenceImages = listOf(ref)),
            httpClient = editTransport.client,
        )
        val editReq = editTransport.recorded.single()
        assertTrue(editReq.url.endsWith("/images/edits"))
        assertEquals("POST", editReq.method)
        assertTrue(editReq.body.contains("name=\"image\""))
        assertTrue(editReq.body.contains("ref_0.png"))
        // 非 gpt-image 兼容模型发送 response_format，且不发送 quality。
        val compatBody = ImageGenClient.buildOpenAiGenerationsBody(
            config(ImageGenBackend.OPENAI_COMPATIBLE, "dall-e-3", "https://relay.example.com/v1"),
            ImageGenRequest("cat", ImageGenAspectRatio.RATIO_16_9, ImageGenResolution.R_2K),
        )
        assertEquals("b64_json", compatBody["response_format"]!!.jsonPrimitive.content)
        assertFalse(compatBody.containsKey("quality"))
        assertEquals("1792x1024", compatBody["size"]!!.jsonPrimitive.content)
    }

    @Test
    fun xaiBuildsDedicatedBodiesAndParsesUrlOutput() {
        val transport = FakeTransport { req, rec ->
            if (rec.url.contains("cdn.example.com")) response(req, 200, samplePngBytes.toString(Charsets.ISO_8859_1), "image/png")
            else response(req, 200, "{\"data\":[{\"url\":\"https://cdn.example.com/a.png\"}]}")
        }
        val cfg = config(ImageGenBackend.XAI, "grok-imagine-image-2.0", "https://api.x.ai/v1")
        val gen = ImageGenClient.generate(
            cfg,
            ImageGenRequest("Neon street", ImageGenAspectRatio.RATIO_16_9, ImageGenResolution.R_2K),
            httpClient = transport.client,
        )
        assertEquals(1, gen.size)
        assertEquals("image/png", gen.first().mimeType)
        assertEquals(2, transport.recorded.size)
        val genBody = jsonObject(transport.recorded.first().body)
        assertEquals("2k", genBody["resolution"]!!.jsonPrimitive.content)
        assertEquals("16:9", genBody["aspect_ratio"]!!.jsonPrimitive.content)
        assertTrue(transport.recorded.first().url.endsWith("/images/generations"))
        val editBody = ImageGenClient.buildXaiEditsBody(
            cfg,
            ImageGenRequest("Sketch", resolution = ImageGenResolution.R_2K, referenceImages = listOf(ref, ref)),
        )
        assertEquals("2k", editBody["resolution"]!!.jsonPrimitive.content)
        assertEquals(2, editBody["images"]!!.jsonArray.size)
        assertTrue(editBody["images"]!!.jsonArray[0].jsonObject["url"]!!.jsonPrimitive.content.startsWith("data:image/png;base64,"))
        val single = ImageGenClient.buildXaiEditsBody(cfg, ImageGenRequest("Sketch", referenceImages = listOf(ref)))
        assertEquals("image_url", single["image"]!!.jsonObject["type"]!!.jsonPrimitive.content)
    }

    @Test
    fun siliconFlowMapsSizesReferencesAndSequentialCount() {
        val transport = okJson("{\"images\":[{\"url\":\"https://cdn.sf.example/out.png\"}]}")
        val cfg = config(ImageGenBackend.SILICONFLOW, "Qwen/Qwen-Image", "https://api.siliconflow.cn/v1")
        val body = ImageGenClient.buildSiliconFlowBody(cfg, ImageGenRequest("Chinese garden", ImageGenAspectRatio.RATIO_16_9, ImageGenResolution.R_1K))
        assertEquals("1280x720", body["image_size"]!!.jsonPrimitive.content)
        assertFalse(body.containsKey("batch_size"))
        assertFalse(body.containsKey("size"))
        val schnell = ImageGenClient.buildSiliconFlowBody(
            cfg.copy(model = "black-forest-labs/FLUX.1-schnell"),
            ImageGenRequest("fast", ImageGenAspectRatio.RATIO_16_9, ImageGenResolution.R_2K),
        )
        assertEquals("1024x576", schnell["image_size"]!!.jsonPrimitive.content)
        // FLUX.1-schnell 不支持参考图编辑，客户端在发起请求前拒绝。
        val unsupported = assertFailsWith<ImageGenException> {
            ImageGenClient.generate(cfg.copy(model = "black-forest-labs/FLUX.1-schnell"), ImageGenRequest("edit", referenceImages = listOf(ref)), httpClient = transport.client)
        }
        assertEquals("IMAGE_GEN_EDIT_UNSUPPORTED", unsupported.code)
        assertTrue(transport.recorded.isEmpty())

        val editRef = okJson("{\"images\":[{\"url\":\"https://cdn.sf.example/out.png\"}]}")
        val editCfg = cfg.copy(model = "Qwen/Qwen-Image-Edit-2509")
        val editBody = ImageGenClient.buildSiliconFlowBody(editCfg, ImageGenRequest("edit", referenceImages = listOf(ref)))
        assertTrue(editBody["image"]!!.jsonPrimitive.content.startsWith("data:image/png;base64,"))
        assertEquals("1024x1024", editBody["image_size"]!!.jsonPrimitive.content)
    }

    @Test
    fun siliconFlowCountRepeatsSequentialRequestsAndCancellationStopsFurtherCalls() {
        var remaining = 2
        val transport = FakeTransport { req, _ ->
            remaining -= 1
            if (req.url.toString().contains("cdn.sf.example")) response(req, 200, samplePngBytes.toString(Charsets.ISO_8859_1), "image/png")
            else response(req, 200, "{\"images\":[{\"url\":\"https://cdn.sf.example/out.png\"}]}")
        }
        val cfg = config(ImageGenBackend.SILICONFLOW, "Qwen/Qwen-Image", "https://api.siliconflow.cn/v1")
        val out = ImageGenClient.generate(cfg, ImageGenRequest("garden", count = 2), httpClient = transport.client)
        assertEquals(2, out.size)
        assertEquals(2, transport.recorded.count { it.url.endsWith("/images/generations") })
        assertEquals(2, transport.recorded.count { it.url.contains("cdn.sf.example") })

        var calls = 0
        val cancelling = FakeTransport { req, _ ->
            calls += 1
            response(req, 200, "{\"images\":[{\"url\":\"https://cdn.sf.example/out.png\"}]}")
        }
        var cancelFlag = false
        val cancelled = assertFailsWith<ImageGenCancelledException> {
            ImageGenClient.generate(
                cfg,
                ImageGenRequest("garden", count = 2),
                cancel = ImageGenCancelScope(
                    isCancelled = { cancelFlag },
                    onCallFinished = { cancelFlag = true },
                ),
                httpClient = cancelling.client,
            )
        }
        assertNotNull(cancelled)
        assertEquals(1, calls)
    }

    @Test
    fun doubaoBuildsWatermarkAndMultipleImagesAndDownloadsResults() {
        val transport = FakeTransport { req, rec ->
            if (rec.url.contains("cdn.volc.example")) response(req, 200, samplePngBytes.toString(Charsets.ISO_8859_1), "image/png")
            else response(req, 200, "{\"data\":[{\"url\":\"https://cdn.volc.example/a.png\"}]}")
        }
        val cfg = config(ImageGenBackend.DOUBAO, "doubao-seedream-5-5-261028", "https://ark.cn-beijing.volces.com/api/v3", watermark = true)
        val gen = ImageGenClient.generate(
            cfg,
            ImageGenRequest("poster", ImageGenAspectRatio.RATIO_3_4, ImageGenResolution.R_2K, count = 2, referenceImages = listOf(ref, ref)),
            httpClient = transport.client,
        )
        assertEquals(2, gen.size)
        val body = jsonObject(transport.recorded.first().body)
        assertEquals("1776x2368", body["size"]!!.jsonPrimitive.content)
        assertEquals(true, body["watermark"]!!.jsonPrimitive.booleanOrNull)
        assertEquals("url", body["response_format"]!!.jsonPrimitive.content)
        assertEquals(2, body["image"]!!.jsonArray.size)
        assertEquals(2, transport.recorded.count { it.url.endsWith("/images/generations") })
        val singleRef = ImageGenClient.buildDoubaoBody(cfg.copy(watermark = false), ImageGenRequest("poster", referenceImages = listOf(ref)))
        assertTrue(singleRef["image"] is JsonPrimitive)
        assertEquals(false, singleRef["watermark"]!!.jsonPrimitive.booleanOrNull)
        assertEquals("1K", ImageGenClient.buildDoubaoBody(cfg, ImageGenRequest("poster")).let { it["size"]!!.jsonPrimitive.content })
    }

    @Test
    fun qwenBuildsMultimodalBodyAndParsesChoices() {
        val transport = FakeTransport { req, rec ->
            if (rec.url.contains("cdn.qwen.example")) response(req, 200, samplePngBytes.toString(Charsets.ISO_8859_1), "image/png")
            else response(req, 200, "{\"output\":{\"choices\":[{\"message\":{\"content\":[{\"image\":\"https://cdn.qwen.example/a.png\"}]}}]},\"request_id\":\"req-1\"}")
        }
        val cfg = config(ImageGenBackend.QWEN, "qwen-image-2.0-pro", "https://dashscope-intl.aliyuncs.com", promptExtend = false, watermark = true)
        val out = ImageGenClient.generate(
            cfg,
            ImageGenRequest("中式庭院", ImageGenAspectRatio.AUTO, ImageGenResolution.R_2K, referenceImages = listOf(ref.copy(width = 768, height = 1024))),
            httpClient = transport.client,
        )
        assertEquals(1, out.size)
        assertEquals("image/png", out.first().mimeType)
        val apiCall = transport.recorded.first()
        assertEquals("https://dashscope-intl.aliyuncs.com/api/v1/services/aigc/multimodal-generation/generation", apiCall.url)
        val body = jsonObject(apiCall.body)
        val content = body["input"]!!.jsonObject["messages"]!!.jsonArray[0].jsonObject["content"]!!.jsonArray
        assertTrue(content[0].jsonObject["image"]!!.jsonPrimitive.content.startsWith("data:image/png;base64,"))
        assertEquals("中式庭院", content[1].jsonObject["text"]!!.jsonPrimitive.content)
        val params = body["parameters"]!!.jsonObject
        assertEquals(false, params["prompt_extend"]!!.jsonPrimitive.booleanOrNull)
        assertEquals(true, params["watermark"]!!.jsonPrimitive.booleanOrNull)
        assertEquals(1, params["n"]!!.jsonPrimitive.intOrNull)
        val size = params["size"]!!.jsonPrimitive.content
        val (w, h) = size.split("*").map(String::toInt)
        assertTrue(w < h && w % 16 == 0 && h % 16 == 0)
        assertTrue(w.toLong() * h.toLong() <= 2048L * 2048L)
        // 自动比例 1K 编辑省略 size；非编辑模式映射到比例枚举。
        val auto1k = ImageGenClient.buildQwenBody(cfg, ImageGenRequest("edit", referenceImages = listOf(ref)))
        assertFalse(auto1k["parameters"]!!.jsonObject.containsKey("size"))
        val textOnly = ImageGenClient.buildQwenBody(cfg, ImageGenRequest("draw", ImageGenAspectRatio.RATIO_16_9, ImageGenResolution.R_2K))
        assertEquals("2688*1536", textOnly["parameters"]!!.jsonObject["size"]!!.jsonPrimitive.content)
        val textPart = textOnly["input"]!!.jsonObject["messages"]!!.jsonArray[0].jsonObject["content"]!!.jsonArray[0].jsonObject
        assertTrue(textPart.containsKey("text"))
    }

    @Test
    fun errorsAreClassifiedSanitizedAndRedirectsAreBlocked() {
        val secretBody = "{\"error\":{\"code\":\"invalid_api_key\",\"message\":\"Incorrect API key provided: sk-live-secret\"},\"request_id\":\"req_123\"}"
        val cfg = config(ImageGenBackend.OPENAI_COMPATIBLE, "gpt-image-2.6-flare", "https://api.openai.com/v1", apiKey = "sk-live-secret")
        val unauthorized = FakeTransport { req, _ -> response(req, 401, secretBody) }
        val error = assertFailsWith<ImageGenException> {
            ImageGenClient.generate(cfg, ImageGenRequest("cat"), httpClient = unauthorized.client)
        }
        assertEquals("HTTP_401_invalid_api_key", error.code)
        assertEquals(401, error.httpCode)
        assertTrue(error.message.contains("API Key 无效或未授权"))
        assertTrue(error.message.contains("[req=req_123]"))
        assertFalse(error.message.contains("sk-live-secret"))
        assertFalse(error.message.contains("Incorrect API key"))

        val forbidden = ImageGenClient.buildSafeHttpError("Test", 403, "{\"error\":{\"code\":\"bad code!\"}}")
        assertEquals("HTTP_403", forbidden.first)
        assertFalse(forbidden.second.contains("bad code"))
        assertEquals("HTTP_429", ImageGenClient.buildSafeHttpError("Test", 429, "gateway html").first)
        assertTrue(ImageGenClient.buildSafeHttpError("Test", 503, "").second.contains("暂时异常"))

        val qwenError = FakeTransport { req, _ -> response(req, 400, "{\"code\":\"InvalidParameter\",\"message\":\"bad size\",\"request_id\":\"rid-9\"}") }
        val qwenCfg = config(ImageGenBackend.QWEN, "qwen-image-2.0", "https://dashscope.aliyuncs.com")
        val qwenException = assertFailsWith<ImageGenException> {
            ImageGenClient.generate(qwenCfg, ImageGenRequest("cat"), httpClient = qwenError.client)
        }
        assertEquals("QWEN_InvalidParameter", qwenException.code)
        assertTrue(qwenException.message.contains("rid-9"))
        assertFalse(qwenException.message.contains("bad size"))

        val redirect = FakeTransport { req, _ ->
            Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(302).message("Found")
                .header("Location", "https://evil.example.com/steal")
                .body("redirecting".toResponseBody("text/plain".toMediaType())).build()
        }
        val redirectError = assertFailsWith<ImageGenException> {
            ImageGenClient.generate(cfg, ImageGenRequest("cat"), httpClient = redirect.client)
        }
        assertTrue(redirectError.code.contains("REDIRECT_BLOCKED"))
        assertEquals(1, redirect.recorded.size)
        assertTrue(redirectError.message.contains("重定向"))

        val missingArray = FakeTransport { req, _ -> response(req, 200, "{\"foo\":[]}") }
        val emptyError = assertFailsWith<ImageGenException> {
            ImageGenClient.generate(cfg, ImageGenRequest("cat"), httpClient = missingArray.client)
        }
        assertEquals("IMAGE_GEN_EMPTY_OUTPUT", emptyError.code)

        val downloadFailure = FakeTransport { req, rec ->
            if (rec.url.contains("cdn.fail.example")) response(req, 500, "boom")
            else response(req, 200, "{\"data\":[{\"url\":\"https://cdn.fail.example/a.png\"}]}")
        }
        val downloadError = assertFailsWith<ImageGenException> {
            ImageGenClient.generate(cfg, ImageGenRequest("cat"), httpClient = downloadFailure.client)
        }
        assertEquals("IMAGE_DOWNLOAD_FAILED", downloadError.code)
        assertTrue(downloadFailure.recorded.any { it.url.contains("cdn.fail.example") && it.headers["Authorization"] == null })
    }

    @Test
    fun validationRejectsMissingKeyBlankPromptAndTooManyReferences() {
        val noKey = config(ImageGenBackend.GEMINI, "gemini-nano-banana-2.1", "https://generativelanguage.googleapis.com/v1beta", apiKey = "")
        assertEquals("IMAGE_GEN_MISSING_API_KEY", assertFailsWith<ImageGenException> { ImageGenClient.generate(noKey, ImageGenRequest("cat")) }.code)
        val cfg = noKey.copy(apiKey = "k")
        assertEquals("IMAGE_GEN_EMPTY_PROMPT", assertFailsWith<ImageGenException> { ImageGenClient.generate(cfg, ImageGenRequest("   ")) }.code)
        val plainHttp = cfg.copy(baseUrl = "http://api.example.com/v1")
        assertEquals("IMAGE_GEN_INVALID_URL", assertFailsWith<ImageGenException> { ImageGenClient.generate(plainHttp, ImageGenRequest("cat")) }.code)
        val tooMany = cfg.copy(model = "gemini-3.1-flash-lite-image")
        assertEquals(
            "TOO_MANY_REFERENCE_IMAGES",
            assertFailsWith<ImageGenException> { ImageGenClient.generate(tooMany, ImageGenRequest("cat", referenceImages = listOf(ref, ref))) }.code,
        )
    }

    @Test
    fun referencePreparerRulesRejectInvalidBoundsAndSampleLargeImages() {
        assertFalse(AndroidImageGenReferencePreparer.isValidImageBounds(0, 100, "image/png"))
        assertFalse(AndroidImageGenReferencePreparer.isValidImageBounds(100, 100, "application/pdf"))
        assertTrue(AndroidImageGenReferencePreparer.isValidImageBounds(100, 100, "image/jpeg"))
        assertEquals(1, AndroidImageGenReferencePreparer.sampleSizeFor(2048, 1024))
        assertEquals(2, AndroidImageGenReferencePreparer.sampleSizeFor(4096, 2048))
        assertEquals(8, AndroidImageGenReferencePreparer.sampleSizeFor(9000, 100))
        assertEquals("jpg", GeneratedImageFileStore.extensionForMime("image/jpeg"))
        assertEquals("image/jpeg", ImageGenClient.normalizeMimeType("image/jpg", byteArrayOf(1, 2)))
        assertEquals("image/png", ImageGenClient.normalizeMimeType("image/png", samplePngBytes))
    }

    @Test
    fun payloadRoundTripsAndInitialFromArguments() {
        val initial = GeneratedImageActivityPayload.initialFromArguments(
            "{\"prompt\":\"garden\",\"aspect_ratio\":\"16:9\",\"count\":2,\"resolution\":\"2K\",\"reference_images\":[\"img_1\"]}",
        )
        assertNotNull(initial)
        assertEquals("garden", initial.prompt)
        assertEquals("16:9", initial.aspectRatio)
        assertEquals(2, initial.requestedCount)
        assertEquals(1, initial.referenceCount)
        val completed = initial.copy(
            model = "gpt-image-2.6-flare",
            backend = "openai_compatible",
            images = listOf(GeneratedImageActivityPayload.GeneratedImageItem(id = "img_1", filePath = "/tmp/img_1.png", width = 1920, height = 1080)),
        )
        assertEquals(completed, GeneratedImageActivityPayload.decode(completed.encode()))
        assertEquals(null, GeneratedImageActivityPayload.decode("not json"))
        assertEquals(null, GeneratedImageActivityPayload.decode(null))
    }
}