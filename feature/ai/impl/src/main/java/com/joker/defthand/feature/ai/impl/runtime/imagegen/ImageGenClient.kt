package com.joker.defthand.feature.ai.impl.runtime.imagegen

import com.joker.defthand.feature.ai.api.datastore.ImageGenAspectRatio
import com.joker.defthand.feature.ai.api.datastore.ImageGenBackend
import com.joker.defthand.feature.ai.api.datastore.ImageGenGeminiEndpoint
import com.joker.defthand.feature.ai.api.model.imagegen.ImageGenRuntimeConfig
import com.joker.defthand.feature.ai.api.model.imagegen.ImageGenSizeMapper
import com.joker.defthand.feature.ai.api.repository.ImageGenSettingsRepository
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.CustomHeaderFilter
import com.joker.defthand.core.network.annotation.ExternalApi
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/**
 * 各生图渠道的协议分发与请求解析。
 *
 * 支持 Gemini Interactions 与 Vertex generateContent、OpenAI 兼容图片接口、xAI 图片接口、
 * 豆包 Seedream、千问多模态接口与硅基流动图片接口；认证请求禁止重定向，错误信息只保留受控码与
 * 校验后的请求 ID，不透传上游原始正文。
 *
 * @author Joker.X
 */
internal object ImageGenClient {

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private const val GEMINI_API_REVISION = "2026-05-20"
    private const val IMAGE_READ_TIMEOUT_MS = 180_000L
    private const val WRITE_TIMEOUT_MS = 60_000L
    private const val MAX_ERROR_BODY_BYTES = 16 * 1024
    private const val MAX_JSON_RESPONSE_BYTES = 48 * 1024 * 1024
    private const val MAX_DOWNLOAD_BYTES = 32 * 1024 * 1024
    private const val MAX_BATCH_OUTPUT_BYTES = 48 * 1024 * 1024
    private val EXTRA_BLOCKED_HEADERS = setOf("api-revision", "content-type")
    private val SAFE_TOKEN_REGEX = Regex("[A-Za-z0-9._:-]{1,48}")

    /**
     * 构造带认证的生图请求客户端。
     *
     * @param baseClient 共享外部端点客户端
     * @return 禁用重定向与连接失败重试的生图客户端
     * @author Joker.X
     */
    fun buildAuthClient(baseClient: OkHttpClient): OkHttpClient = baseClient.newBuilder()
        .readTimeout(IMAGE_READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .writeTimeout(WRITE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .build()

    /**
     * 构造无认证图片下载客户端。
     *
     * @param baseClient 共享外部端点客户端
     * @return 允许同安全级别重定向且禁止 HTTPS 降级的下载客户端
     * @author Joker.X
     */
    fun buildDownloadClient(baseClient: OkHttpClient): OkHttpClient = baseClient.newBuilder()
        .readTimeout(IMAGE_READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .build()

    /** 默认认证请求客户端，供不经过依赖注入的调用复用。 */
    val authHttpClient: OkHttpClient by lazy { buildAuthClient(OkHttpClient()) }

    /** 默认无认证图片下载客户端。 */
    val downloadHttpClient: OkHttpClient by lazy { buildDownloadClient(OkHttpClient()) }

    /**
     * 发起一次生图请求。
     *
     * @param config 合并凭据后的运行时配置
     * @param request 生图请求
     * @param cancel 运行取消观察入口
     * @param httpClient 认证请求客户端
     * @param imageDownloadClient 图片下载客户端
     * @return 生成或编辑得到的图片列表
     * @throws ImageGenException 参数、接口或解析失败时
     * @throws ImageGenCancelledException 运行取消时
     * @author Joker.X
     */
    fun generate(
        config: ImageGenRuntimeConfig,
        request: ImageGenRequest,
        cancel: ImageGenCancelScope = ImageGenCancelScope(),
        httpClient: OkHttpClient = authHttpClient,
        imageDownloadClient: OkHttpClient = if (httpClient === authHttpClient) downloadHttpClient else httpClient,
    ): List<ImageGenOutputImage> {
        cancel.throwIfCancelled()
        if (config.apiKey.isBlank()) {
            throw ImageGenException(
                "IMAGE_GEN_MISSING_API_KEY",
                "未配置 AI 生图 API Key，请前往「设置 → AI 生图」填写或关联已有服务商",
            )
        }
        if (config.model.isBlank()) {
            throw ImageGenException(
                "IMAGE_GEN_MISSING_MODEL",
                "未配置生图模型 ID，请前往「设置 → AI 生图」检查模型设置",
            )
        }
        ImageGenSettingsRepository.validateEndpointUrl(config.baseUrl)?.let { err ->
            throw ImageGenException("IMAGE_GEN_INVALID_URL", err)
        }
        val normalizedPrompt = request.prompt.trim()
        if (normalizedPrompt.isEmpty()) {
            throw ImageGenException("IMAGE_GEN_EMPTY_PROMPT", "生图提示词不能为空")
        }
        val capability = config.capability
        if (request.referenceImages.isNotEmpty() && !capability.supportsEdit) {
            throw ImageGenException(
                "IMAGE_GEN_EDIT_UNSUPPORTED",
                "当前生图模型（${config.model}）不支持图生图编辑，请切换支持图像编辑的模型",
            )
        }
        if (request.referenceImages.size > capability.maxReferenceImages) {
            throw ImageGenException(
                "TOO_MANY_REFERENCE_IMAGES",
                "当前模型（${config.model}）最多支持 ${capability.maxReferenceImages} 张参考图，本次传入了 ${request.referenceImages.size} 张",
            )
        }
        val normalizedRequest = request.copy(
            prompt = normalizedPrompt,
            count = request.count.coerceIn(1, 4),
            aspectRatio = if (request.aspectRatio == ImageGenAspectRatio.AUTO) config.defaultAspectRatio else request.aspectRatio,
            resolution = capability.clampResolution(request.resolution),
        )
        return when (config.backend) {
            ImageGenBackend.GEMINI -> generateGemini(config, normalizedRequest, cancel, httpClient)
            ImageGenBackend.OPENAI_COMPATIBLE -> generateOpenAiCompatible(config, normalizedRequest, cancel, httpClient, imageDownloadClient)
            ImageGenBackend.XAI -> generateXai(config, normalizedRequest, cancel, httpClient, imageDownloadClient)
            ImageGenBackend.DOUBAO -> generateDoubao(config, normalizedRequest, cancel, httpClient, imageDownloadClient)
            ImageGenBackend.QWEN -> generateQwen(config, normalizedRequest, cancel, httpClient, imageDownloadClient)
            ImageGenBackend.SILICONFLOW -> generateSiliconFlow(config, normalizedRequest, cancel, httpClient, imageDownloadClient)
        }
    }

    private fun generateGemini(
        config: ImageGenRuntimeConfig,
        request: ImageGenRequest,
        cancel: ImageGenCancelScope,
        httpClient: OkHttpClient,
    ): List<ImageGenOutputImage> {
        val useVertex = ImageGenGeminiEndpoint.normalize(config.geminiEndpointMode) == ImageGenGeminiEndpoint.VERTEX_AI
        val results = mutableListOf<ImageGenOutputImage>()
        var totalBytes = 0L
        repeat(request.count) {
            cancel.throwIfCancelled()
            val batch = if (useVertex) {
                callGeminiVertex(config, request, cancel, httpClient)
            } else {
                callGeminiAiStudioInteractions(config, request, cancel, httpClient)
            }
            totalBytes = accumulateBatchBudget(totalBytes, batch)
            results += batch
        }
        if (results.isEmpty()) {
            throw ImageGenException("IMAGE_GEN_EMPTY_OUTPUT", "Gemini 未返回图像数据，请检查模型是否支持生图或调整提示词")
        }
        return results
    }

    /**
     * 构造 Gemini Interactions 请求体。
     *
     * @param config 运行时配置
     * @param request 生图请求
     * @return 请求 JSON
     * @author Joker.X
     */
    internal fun buildGeminiInteractionsBody(config: ImageGenRuntimeConfig, request: ImageGenRequest): JsonObject {
        val capability = config.capability
        val responseFormat = buildJsonObject {
            put("type", "image")
            if (capability.sendsResolutionParam) {
                put("image_size", capability.clampResolution(request.resolution).wireValue)
            }
            if (request.aspectRatio != ImageGenAspectRatio.AUTO) {
                put("aspect_ratio", request.aspectRatio.wireValue)
            }
        }
        return buildJsonObject {
            put("model", config.model)
            put("input", buildJsonArray {
                add(buildJsonObject { put("type", "text"); put("text", request.prompt) })
                request.referenceImages.forEach { ref ->
                    add(buildJsonObject {
                        put("type", "image")
                        put("mime_type", ref.mimeType)
                        put("data", ref.toBase64())
                    })
                }
            })
            put("response_format", responseFormat)
            // 单轮无状态生图显式关闭服务端交互留存。
            put("store", false)
        }
    }

    /**
     * 构造 Vertex AI generateContent 请求体。
     *
     * @param config 运行时配置
     * @param request 生图请求
     * @return 请求 JSON
     * @author Joker.X
     */
    internal fun buildGeminiVertexBody(config: ImageGenRuntimeConfig, request: ImageGenRequest): JsonObject {
        val capability = config.capability
        return buildJsonObject {
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", request.prompt) })
                        request.referenceImages.forEach { ref ->
                            add(buildJsonObject {
                                put("inlineData", buildJsonObject {
                                    put("mimeType", ref.mimeType)
                                    put("data", ref.toBase64())
                                })
                            })
                        }
                    })
                })
            })
            put("generationConfig", buildJsonObject {
                put("responseModalities", buildJsonArray { add("IMAGE"); add("TEXT") })
                val imageConfig = buildJsonObject {
                    if (capability.sendsResolutionParam) {
                        put("imageSize", capability.clampResolution(request.resolution).wireValue)
                    }
                    if (request.aspectRatio != ImageGenAspectRatio.AUTO) {
                        put("aspectRatio", request.aspectRatio.wireValue)
                    }
                }
                if (imageConfig.isNotEmpty()) put("imageConfig", imageConfig)
            })
        }
    }

    private fun callGeminiAiStudioInteractions(
        config: ImageGenRuntimeConfig,
        request: ImageGenRequest,
        cancel: ImageGenCancelScope,
        httpClient: OkHttpClient,
    ): List<ImageGenOutputImage> {
        val bodyJson = buildGeminiInteractionsBody(config, request).toString()
        val httpReq = Request.Builder()
            .url(ImageGenUrls.geminiInteractionsUrl(config.baseUrl))
            .applyCustomHeaders(config)
            .header("x-goog-api-key", config.apiKey)
            .header("Api-Revision", GEMINI_API_REVISION)
            .header("Content-Type", "application/json")
            .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val responseText = executeForJsonBody(httpReq, "Gemini", cancel, httpClient)
        return parseGeminiInteractionsResponse(responseText)
    }

    private fun callGeminiVertex(
        config: ImageGenRuntimeConfig,
        request: ImageGenRequest,
        cancel: ImageGenCancelScope,
        httpClient: OkHttpClient,
    ): List<ImageGenOutputImage> {
        val bodyJson = buildGeminiVertexBody(config, request).toString()
        val httpReq = Request.Builder()
            .url(ImageGenUrls.resolveVertexImageUrl(config))
            .applyCustomHeaders(config)
            .header("x-goog-api-key", config.apiKey)
            .header("Content-Type", "application/json")
            .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val responseText = executeForJsonBody(httpReq, "Vertex AI", cancel, httpClient)
        return parseGeminiGenerateContentResponse(responseText)
    }

    /**
     * 解析 Gemini Interactions 响应。
     *
     * 依次兼容官方 steps[].model_output.content[]、代理 outputs[]、顶层 output_image 与 generateContent 的 candidates[]，
     * 过滤思考步骤与思考图片。
     *
     * @param rawJson 响应正文
     * @return 图片列表
     * @author Joker.X
     */
    internal fun parseGeminiInteractionsResponse(rawJson: String): List<ImageGenOutputImage> {
        val root = json.parseToJsonElement(rawJson).objOrNull() ?: return emptyList()
        val outputs = mutableListOf<ImageGenOutputImage>()

        fun extractImageObj(obj: JsonObject?) {
            if (obj == null) return
            if (obj.bool("thought")) return
            val data = obj.str("data").trim()
            if (data.isEmpty()) return
            val mime = obj.str("mime_type").ifBlank { obj.str("mimeType").ifBlank { "image/png" } }
            val bytes = decodeBase64Safely(data) ?: return
            outputs += ImageGenOutputImage(bytes = bytes, mimeType = normalizeMimeType(mime, bytes))
        }

        fun extractFromSteps(steps: JsonArray?) {
            if (steps == null) return
            for (element in steps) {
                val step = element.objOrNull() ?: continue
                if (step.bool("thought")) continue
                val stepType = step.str("type").trim().lowercase()
                if (stepType == "thought" || stepType == "thinking") continue
                val content = step.arr("content")
                if (content != null) {
                    if (stepType.isEmpty() || stepType == "model_output" || stepType == "output") {
                        for (itemElement in content) {
                            val item = itemElement.objOrNull() ?: continue
                            if (item.bool("thought")) continue
                            val itemType = item.str("type").trim().lowercase()
                            if (itemType == "image") extractImageObj(item)
                        }
                    }
                } else if (stepType == "image") {
                    extractImageObj(step)
                }
            }
        }

        extractFromSteps(root.arr("steps"))
        if (outputs.isEmpty()) extractFromSteps(root.obj("interaction")?.arr("steps"))

        if (outputs.isEmpty()) {
            root.arr("outputs")?.forEach { element ->
                val item = element.objOrNull() ?: return@forEach
                if (item.bool("thought")) return@forEach
                if (item.str("type").equals("image", ignoreCase = true)) extractImageObj(item)
            }
        }
        if (outputs.isEmpty()) extractImageObj(root.obj("output_image"))
        if (outputs.isEmpty()) extractImageObj(root.obj("interaction")?.obj("output_image"))
        if (outputs.isEmpty() && root.containsKey("candidates")) {
            return parseGeminiGenerateContentResponse(rawJson)
        }
        return outputs
    }

    /**
     * 解析 Gemini generateContent 响应中的图片。
     *
     * @param rawJson 响应正文
     * @return 图片列表
     * @author Joker.X
     */
    internal fun parseGeminiGenerateContentResponse(rawJson: String): List<ImageGenOutputImage> {
        val root = json.parseToJsonElement(rawJson).objOrNull() ?: return emptyList()
        val outputs = mutableListOf<ImageGenOutputImage>()
        val candidates = root.arr("candidates") ?: return outputs
        for (candidateElement in candidates) {
            val parts = candidateElement.objOrNull()?.obj("content")?.arr("parts") ?: continue
            for (partElement in parts) {
                val part = partElement.objOrNull() ?: continue
                if (part.bool("thought")) continue
                val inline = part.obj("inlineData") ?: part.obj("inline_data") ?: continue
                val data = inline.str("data").trim()
                if (data.isEmpty()) continue
                val mime = inline.str("mimeType").ifBlank { inline.str("mime_type").ifBlank { "image/png" } }
                val bytes = decodeBase64Safely(data) ?: continue
                outputs += ImageGenOutputImage(bytes = bytes, mimeType = normalizeMimeType(mime, bytes))
            }
        }
        return outputs
    }

    private fun generateOpenAiCompatible(
        config: ImageGenRuntimeConfig,
        request: ImageGenRequest,
        cancel: ImageGenCancelScope,
        httpClient: OkHttpClient,
        imageDownloadClient: OkHttpClient,
    ): List<ImageGenOutputImage> {
        val httpReq = if (request.referenceImages.isEmpty()) {
            val body = buildOpenAiGenerationsBody(config, request)
            Request.Builder()
                .url(ImageGenUrls.openAiImagesGenerationsUrl(config.baseUrl))
                .applyCustomHeaders(config)
                .header("Authorization", "Bearer ${config.apiKey}")
                .header("Content-Type", "application/json")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
        } else {
            val multipart = buildOpenAiEditsMultipart(config, request)
            Request.Builder()
                .url(ImageGenUrls.openAiImagesEditsUrl(config.baseUrl))
                .applyCustomHeaders(config)
                .header("Authorization", "Bearer ${config.apiKey}")
                .post(multipart)
                .build()
        }
        val responseText = executeForJsonBody(httpReq, "OpenAI 生图", cancel, httpClient)
        return parseOpenAiImageResponse(responseText, cancel, imageDownloadClient)
    }

    /**
     * 构造 OpenAI 兼容图片生成请求体。
     *
     * @param config 运行时配置
     * @param request 生图请求
     * @return 请求 JSON
     * @author Joker.X
     */
    internal fun buildOpenAiGenerationsBody(config: ImageGenRuntimeConfig, request: ImageGenRequest): JsonObject {
        val isGptImage = config.model.trim().lowercase().startsWith("gpt-image")
        return buildJsonObject {
            put("model", config.model)
            put("prompt", request.prompt)
            put("n", request.count)
            put("size", ImageGenSizeMapper.openAiSize(request.aspectRatio, config.model))
            if (isGptImage) {
                ImageGenSizeMapper.openAiQuality(config.openAiQuality, request.resolution)?.let { put("quality", it) }
            } else {
                put("response_format", "b64_json")
            }
        }
    }

    /**
     * 构造 OpenAI 兼容图片编辑 multipart 请求体。
     *
     * @param config 运行时配置
     * @param request 生图请求
     * @return multipart 请求体
     * @author Joker.X
     */
    internal fun buildOpenAiEditsMultipart(config: ImageGenRuntimeConfig, request: ImageGenRequest): MultipartBody {
        val builder = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("model", config.model)
            .addFormDataPart("prompt", request.prompt)
            .addFormDataPart("n", request.count.toString())
        val size = ImageGenSizeMapper.openAiSize(request.aspectRatio, config.model)
        if (size != "auto") builder.addFormDataPart("size", size)
        if (config.model.trim().lowercase().startsWith("gpt-image")) {
            ImageGenSizeMapper.openAiQuality(config.openAiQuality, request.resolution)?.let { quality ->
                builder.addFormDataPart("quality", quality)
            }
        }
        val fieldName = if (request.referenceImages.size > 1) "image[]" else "image"
        request.referenceImages.forEachIndexed { index, ref ->
            val ext = when (ref.mimeType.lowercase()) {
                "image/jpeg" -> "jpg"
                "image/webp" -> "webp"
                else -> "png"
            }
            builder.addFormDataPart(
                fieldName,
                "ref_$index.$ext",
                ref.bytes.toRequestBody(ref.mimeType.toMediaType()),
            )
        }
        return builder.build()
    }

    private fun generateXai(
        config: ImageGenRuntimeConfig,
        request: ImageGenRequest,
        cancel: ImageGenCancelScope,
        httpClient: OkHttpClient,
        imageDownloadClient: OkHttpClient,
    ): List<ImageGenOutputImage> {
        val (url, body) = if (request.referenceImages.isEmpty()) {
            ImageGenUrls.openAiImagesGenerationsUrl(config.baseUrl) to buildXaiGenerationsBody(config, request)
        } else {
            ImageGenUrls.openAiImagesEditsUrl(config.baseUrl) to buildXaiEditsBody(config, request)
        }
        val httpReq = Request.Builder()
            .url(url)
            .applyCustomHeaders(config)
            .header("Authorization", "Bearer ${config.apiKey}")
            .header("Content-Type", "application/json")
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val responseText = executeForJsonBody(httpReq, "xAI Grok Imagine", cancel, httpClient)
        return parseOpenAiImageResponse(responseText, cancel, imageDownloadClient)
    }

    /**
     * 构造 xAI 文生图请求体。
     *
     * @param config 运行时配置
     * @param request 生图请求
     * @return 请求 JSON
     * @author Joker.X
     */
    internal fun buildXaiGenerationsBody(config: ImageGenRuntimeConfig, request: ImageGenRequest): JsonObject =
        buildJsonObject {
            put("model", config.model)
            put("prompt", request.prompt)
            put("n", request.count)
            put("resolution", ImageGenSizeMapper.xaiResolution(request.resolution))
            put("response_format", "b64_json")
            if (request.aspectRatio != ImageGenAspectRatio.AUTO) put("aspect_ratio", request.aspectRatio.wireValue)
        }

    /**
     * 构造 xAI 参考图编辑请求体。
     *
     * @param config 运行时配置
     * @param request 生图请求
     * @return 请求 JSON
     * @author Joker.X
     */
    internal fun buildXaiEditsBody(config: ImageGenRuntimeConfig, request: ImageGenRequest): JsonObject =
        buildJsonObject {
            put("model", config.model)
            put("prompt", request.prompt)
            put("n", request.count)
            put("resolution", ImageGenSizeMapper.xaiResolution(request.resolution))
            put("response_format", "b64_json")
            if (request.aspectRatio != ImageGenAspectRatio.AUTO) put("aspect_ratio", request.aspectRatio.wireValue)
            if (request.referenceImages.size == 1) {
                put("image", buildJsonObject {
                    put("url", request.referenceImages.first().toDataUrl())
                    put("type", "image_url")
                })
            } else {
                put("images", buildJsonArray {
                    request.referenceImages.forEach { ref ->
                        add(buildJsonObject {
                            put("url", ref.toDataUrl())
                            put("type", "image_url")
                        })
                    }
                })
            }
        }

    private fun generateSiliconFlow(
        config: ImageGenRuntimeConfig,
        request: ImageGenRequest,
        cancel: ImageGenCancelScope,
        httpClient: OkHttpClient,
        imageDownloadClient: OkHttpClient,
    ): List<ImageGenOutputImage> {
        val results = mutableListOf<ImageGenOutputImage>()
        var totalBytes = 0L
        // 当前硅基流动接口不接受批量张数参数，多张通过顺序多次请求完成。
        repeat(request.count) {
            cancel.throwIfCancelled()
            val body = buildSiliconFlowBody(config, request)
            val httpReq = Request.Builder()
                .url(ImageGenUrls.openAiImagesGenerationsUrl(config.baseUrl))
                .applyCustomHeaders(config)
                .header("Authorization", "Bearer ${config.apiKey}")
                .header("Content-Type", "application/json")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
            val responseText = executeForJsonBody(httpReq, "硅基流动生图", cancel, httpClient)
            val batch = parseOpenAiImageResponse(responseText, cancel, imageDownloadClient)
            totalBytes = accumulateBatchBudget(totalBytes, batch)
            results += batch
        }
        return results
    }

    /**
     * 构造硅基流动生图请求体。
     *
     * @param config 运行时配置
     * @param request 生图请求
     * @return 请求 JSON
     * @author Joker.X
     */
    internal fun buildSiliconFlowBody(config: ImageGenRuntimeConfig, request: ImageGenRequest): JsonObject =
        buildJsonObject {
            put("model", config.model)
            put("prompt", request.prompt)
            put("image_size", ImageGenSizeMapper.siliconFlowImageSize(config.model, request.aspectRatio, request.resolution))
            if (request.referenceImages.isNotEmpty()) put("image", request.referenceImages.first().toDataUrl())
        }

    /**
     * 解析 OpenAI、xAI、豆包（data[]）与硅基流动（images[]）图片响应。
     *
     * @param rawJson 响应正文
     * @param cancel 运行取消观察入口
     * @param httpClient 图片下载客户端
     * @return 图片列表
     * @author Joker.X
     */
    internal fun parseOpenAiImageResponse(
        rawJson: String,
        cancel: ImageGenCancelScope,
        httpClient: OkHttpClient,
    ): List<ImageGenOutputImage> {
        val root = json.parseToJsonElement(rawJson).objOrNull()
        val array = root?.arr("data") ?: root?.arr("images")
            ?: throw ImageGenException("IMAGE_GEN_EMPTY_OUTPUT", "接口未返回图像数组（data / images）")
        val results = mutableListOf<ImageGenOutputImage>()
        for (element in array) {
            cancel.throwIfCancelled()
            val item = element.objOrNull() ?: continue
            val revised = item.str("revised_prompt").trim().takeIf { it.isNotEmpty() }
            val b64 = item.str("b64_json").trim()
            if (b64.isNotEmpty()) {
                val bytes = decodeBase64Safely(b64) ?: continue
                results += ImageGenOutputImage(
                    bytes = bytes,
                    mimeType = normalizeMimeType("image/png", bytes),
                    revisedPrompt = revised,
                )
            } else {
                val url = item.str("url").trim()
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    val (bytes, mime) = downloadImageBytes(url, cancel, httpClient)
                    results += ImageGenOutputImage(bytes = bytes, mimeType = mime, revisedPrompt = revised)
                }
            }
        }
        if (results.isEmpty()) {
            throw ImageGenException("IMAGE_GEN_EMPTY_OUTPUT", "生图接口未返回有效图片")
        }
        return results
    }

    private fun generateDoubao(
        config: ImageGenRuntimeConfig,
        request: ImageGenRequest,
        cancel: ImageGenCancelScope,
        httpClient: OkHttpClient,
        imageDownloadClient: OkHttpClient,
    ): List<ImageGenOutputImage> {
        val results = mutableListOf<ImageGenOutputImage>()
        var totalBytes = 0L
        repeat(request.count) {
            cancel.throwIfCancelled()
            val body = buildDoubaoBody(config, request)
            val httpReq = Request.Builder()
                .url(ImageGenUrls.openAiImagesGenerationsUrl(config.baseUrl))
                .applyCustomHeaders(config)
                .header("Authorization", "Bearer ${config.apiKey}")
                .header("Content-Type", "application/json")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
            val responseText = executeForJsonBody(httpReq, "豆包 Seedream", cancel, httpClient)
            val batch = parseOpenAiImageResponse(responseText, cancel, imageDownloadClient)
            totalBytes = accumulateBatchBudget(totalBytes, batch)
            results += batch
        }
        return results
    }

    /**
     * 构造豆包 Seedream 生图请求体。
     *
     * @param config 运行时配置
     * @param request 生图请求
     * @return 请求 JSON
     * @author Joker.X
     */
    internal fun buildDoubaoBody(config: ImageGenRuntimeConfig, request: ImageGenRequest): JsonObject =
        buildJsonObject {
            put("model", config.model)
            put("prompt", request.prompt)
            put("size", ImageGenSizeMapper.doubaoSize(request.aspectRatio, request.resolution, config.model))
            put("response_format", "url")
            put("watermark", config.watermark)
            if (request.referenceImages.size == 1) {
                put("image", request.referenceImages.first().toDataUrl())
            } else if (request.referenceImages.size > 1) {
                put("image", buildJsonArray {
                    request.referenceImages.forEach { ref -> add(ref.toDataUrl()) }
                })
            }
        }

    private fun generateQwen(
        config: ImageGenRuntimeConfig,
        request: ImageGenRequest,
        cancel: ImageGenCancelScope,
        httpClient: OkHttpClient,
        imageDownloadClient: OkHttpClient,
    ): List<ImageGenOutputImage> {
        val body = buildQwenBody(config, request)
        val httpReq = Request.Builder()
            .url(ImageGenUrls.qwenMultimodalGenerationUrl(config.baseUrl))
            .applyCustomHeaders(config)
            .header("Authorization", "Bearer ${config.apiKey}")
            .header("Content-Type", "application/json")
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val responseText = executeForJsonBody(httpReq, "千问 Qwen-Image", cancel, httpClient, isDashScope = true)
        return parseQwenResponse(responseText, cancel, imageDownloadClient)
    }

    /**
     * 构造千问多模态生图请求体。
     *
     * @param config 运行时配置
     * @param request 生图请求
     * @return 请求 JSON
     * @author Joker.X
     */
    internal fun buildQwenBody(config: ImageGenRuntimeConfig, request: ImageGenRequest): JsonObject =
        buildJsonObject {
            put("model", config.model)
            put("input", buildJsonObject {
                put("messages", buildJsonArray {
                    add(buildJsonObject {
                        put("role", "user")
                        put("content", buildJsonArray {
                            request.referenceImages.forEach { ref ->
                                add(buildJsonObject { put("image", ref.toDataUrl()) })
                            }
                            add(buildJsonObject { put("text", request.prompt) })
                        })
                    })
                })
            })
            put("parameters", buildJsonObject {
                put("n", request.count.coerceIn(1, 6))
                put("prompt_extend", config.promptExtend)
                put("watermark", config.watermark)
                val size = ImageGenSizeMapper.qwenSize(
                    aspectRatio = request.aspectRatio,
                    resolution = request.resolution,
                    isEdit = request.referenceImages.isNotEmpty(),
                    // 多图编辑以最后一张参考图的宽高比为准。
                    referenceAspectRatio = request.referenceImages.lastOrNull()?.aspectRatio,
                )
                if (!size.isNullOrBlank()) put("size", size)
            })
        }

    /**
     * 解析千问多模态生图响应。
     *
     * @param rawJson 响应正文
     * @param cancel 运行取消观察入口
     * @param httpClient 图片下载客户端
     * @return 图片列表
     * @author Joker.X
     */
    internal fun parseQwenResponse(
        rawJson: String,
        cancel: ImageGenCancelScope,
        httpClient: OkHttpClient,
    ): List<ImageGenOutputImage> {
        val root = json.parseToJsonElement(rawJson).objOrNull()
            ?: throw ImageGenException("IMAGE_GEN_EMPTY_OUTPUT", "千问接口未返回有效响应")
        val errCode = root.str("code").trim()
        if (errCode.isNotEmpty()) {
            val safeCode = sanitizeToken(errCode) ?: "ERROR"
            val reqId = sanitizeToken(root.str("request_id"))
            val detail = buildString {
                append("千问生图失败（").append(safeCode).append("）")
                if (reqId != null) append(" [req=").append(reqId).append("]")
            }
            throw ImageGenException("QWEN_$safeCode", detail)
        }
        val choices = root.obj("output")?.arr("choices")
            ?: throw ImageGenException("IMAGE_GEN_EMPTY_OUTPUT", "千问接口未返回 output.choices")
        val results = mutableListOf<ImageGenOutputImage>()
        for (choiceElement in choices) {
            val content = choiceElement.objOrNull()?.obj("message")?.arr("content") ?: continue
            for (partElement in content) {
                cancel.throwIfCancelled()
                val part = partElement.objOrNull() ?: continue
                val url = part.str("image").trim()
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    val (bytes, mime) = downloadImageBytes(url, cancel, httpClient)
                    results += ImageGenOutputImage(bytes = bytes, mimeType = mime)
                }
            }
        }
        if (results.isEmpty()) {
            throw ImageGenException("IMAGE_GEN_EMPTY_OUTPUT", "千问接口未返回有效图片 URL")
        }
        return results
    }

    private fun executeForJsonBody(
        request: Request,
        label: String,
        cancel: ImageGenCancelScope,
        httpClient: OkHttpClient,
        isDashScope: Boolean = false,
    ): String {
        val call = httpClient.newCall(request)
        cancel.onCall(call)
        try {
            call.execute().use { response ->
                if (response.isRedirect) {
                    throw ImageGenException(
                        code = "HTTP_${response.code}_REDIRECT_BLOCKED",
                        message = "$label 接口返回重定向（HTTP ${response.code}），出于凭据安全已拦截，请检查 Base URL 是否准确",
                        httpCode = response.code,
                    )
                }
                if (!response.isSuccessful) {
                    val errorBody = readBoundedText(response, MAX_ERROR_BODY_BYTES, cancel)
                    val (code, message) = buildSafeHttpError(label, response.code, errorBody, isDashScope)
                    throw ImageGenException(code = code, message = message, httpCode = response.code)
                }
                val rawBody = readBoundedText(response, MAX_JSON_RESPONSE_BYTES, cancel)
                if (rawBody.isBlank()) {
                    throw ImageGenException("IMAGE_GEN_EMPTY_BODY", "$label 返回了空响应")
                }
                return rawBody
            }
        } catch (e: IOException) {
            if (cancel.isCancelled()) throw ImageGenCancelledException()
            throw ImageGenException("IMAGE_GEN_NETWORK_ERROR", "$label 请求失败：网络连接异常或超时")
        } finally {
            cancel.onCallFinished(call)
        }
    }

    private fun downloadImageBytes(
        url: String,
        cancel: ImageGenCancelScope,
        httpClient: OkHttpClient,
    ): Pair<ByteArray, String> {
        val request = Request.Builder().url(url).get().build()
        val call = httpClient.newCall(request)
        cancel.onCall(call)
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    throw ImageGenException(
                        "IMAGE_DOWNLOAD_FAILED",
                        "下载生成图片失败（HTTP ${response.code}）",
                        response.code,
                    )
                }
                val body = response.body ?: throw ImageGenException("IMAGE_DOWNLOAD_EMPTY", "下载的图片内容为空")
                val contentLength = body.contentLength()
                if (contentLength > MAX_DOWNLOAD_BYTES) {
                    throw ImageGenException("IMAGE_TOO_LARGE", "生成的图片体积过大，超过本地缓存限制")
                }
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                body.byteStream().use { input ->
                    while (true) {
                        cancel.throwIfCancelled()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        if (out.size() + read > MAX_DOWNLOAD_BYTES) {
                            throw ImageGenException("IMAGE_TOO_LARGE", "生成的图片体积过大，超过本地缓存限制")
                        }
                        out.write(buffer, 0, read)
                    }
                }
                val bytes = out.toByteArray()
                if (bytes.isEmpty()) throw ImageGenException("IMAGE_DOWNLOAD_EMPTY", "下载的图片内容为空")
                val headerMime = response.header("Content-Type")?.substringBefore(';')?.trim().orEmpty()
                return bytes to normalizeMimeType(headerMime, bytes)
            }
        } catch (e: IOException) {
            if (cancel.isCancelled()) throw ImageGenCancelledException()
            throw ImageGenException("IMAGE_DOWNLOAD_ERROR", "下载生成图片时发生网络错误")
        } finally {
            cancel.onCallFinished(call)
        }
    }

    private fun readBoundedText(response: Response, maxBytes: Int, cancel: ImageGenCancelScope): String {
        val body = response.body ?: return ""
        val declaredLength = body.contentLength()
        if (declaredLength > maxBytes) {
            throw ImageGenException("IMAGE_GEN_RESPONSE_TOO_LARGE", "服务端返回数据过大，超出本地安全限制")
        }
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        body.byteStream().use { input ->
            while (true) {
                cancel.throwIfCancelled()
                val read = input.read(buffer)
                if (read <= 0) break
                val remaining = maxBytes - out.size()
                if (remaining <= 0) {
                    if (maxBytes == MAX_ERROR_BODY_BYTES) break
                    throw ImageGenException("IMAGE_GEN_RESPONSE_TOO_LARGE", "服务端返回数据过大，超出本地安全限制")
                }
                val toWrite = minOf(read, remaining)
                out.write(buffer, 0, toWrite)
                if (toWrite < read) {
                    if (maxBytes == MAX_ERROR_BODY_BYTES) break
                    throw ImageGenException("IMAGE_GEN_RESPONSE_TOO_LARGE", "服务端返回数据过大，超出本地安全限制")
                }
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun accumulateBatchBudget(currentBytes: Long, batch: List<ImageGenOutputImage>): Long {
        val next = currentBytes + batch.sumOf { it.bytes.size.toLong() }
        if (next > MAX_BATCH_OUTPUT_BYTES) {
            throw ImageGenException(
                "IMAGE_BATCH_TOO_LARGE",
                "本次生成的图片总体积超出安全内存预算，请减少单次生成张数或降低分辨率",
            )
        }
        return next
    }

    /**
     * 构造脱敏后的 HTTP 错误码与提示文案。
     *
     * 只输出 HTTP 状态、白名单校验后的上游错误码与请求 ID，不透传上游原始错误正文。
     *
     * @param label 接口名称
     * @param httpCode HTTP 状态码
     * @param rawBody 上游错误响应正文
     * @param isDashScope 是否为百炼接口
     * @return 稳定错误码与提示文案
     * @author Joker.X
     */
    internal fun buildSafeHttpError(
        label: String,
        httpCode: Int,
        rawBody: String,
        isDashScope: Boolean = false,
    ): Pair<String, String> {
        val parsed = runCatching { json.parseToJsonElement(rawBody).objOrNull() }.getOrNull()
        val errObj = parsed?.obj("error")
        val rawUpstreamCode = errObj?.str("code")?.trim()?.takeIf { it.isNotEmpty() }
            ?: errObj?.str("status")?.trim()?.takeIf { it.isNotEmpty() }
            ?: errObj?.str("type")?.trim()?.takeIf { it.isNotEmpty() }
            ?: parsed?.str("code")?.trim()?.takeIf { it.isNotEmpty() }
        val safeCode = sanitizeToken(rawUpstreamCode)
        val safeRequestId = sanitizeToken(
            parsed?.str("request_id")?.trim()?.takeIf { it.isNotEmpty() }
                ?: parsed?.str("requestId")?.trim()?.takeIf { it.isNotEmpty() },
        )
        val stableCode = when {
            isDashScope && safeCode != null -> "QWEN_$safeCode"
            safeCode != null -> "HTTP_${httpCode}_$safeCode"
            else -> "HTTP_$httpCode"
        }
        val hint = when (httpCode) {
            400, 422 -> "请求参数、模型规格或提示词内容不受支持"
            401 -> "API Key 无效或未授权"
            403 -> "无权访问该生图模型或账号权限不足"
            404 -> "模型 ID 或接口路径不存在"
            429 -> "请求过于频繁或额度已用尽，请稍后重试"
            in 500..599 -> "上游生图服务暂时异常，请稍后重试"
            else -> "服务返回错误"
        }
        val summary = if (safeCode != null) {
            "${label}请求失败（HTTP $httpCode / $safeCode）：$hint"
        } else {
            "${label}请求失败（HTTP $httpCode）：$hint"
        }
        val text = if (safeRequestId != null) "$summary [req=$safeRequestId]" else summary
        return stableCode to text
    }

    private fun sanitizeToken(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        return trimmed.takeIf { SAFE_TOKEN_REGEX.matches(it) }
    }

    private fun decodeBase64Safely(data: String): ByteArray? =
        runCatching {
            val cleaned = data.substringAfter("base64,", data).replace(Regex("\\s+"), "")
            Base64.getDecoder().decode(cleaned)
        }.getOrNull()?.takeIf { it.isNotEmpty() }

    private fun Request.Builder.applyCustomHeaders(config: ImageGenRuntimeConfig): Request.Builder {
        CustomHeaderFilter.sanitize(config.customHeaders)
            .filterNot { it.name.trim().lowercase() in EXTRA_BLOCKED_HEADERS }
            .forEach { header -> header(header.name.trim(), header.value) }
        return this
    }

    /**
     * 按魔数判定图片真实类型，无法识别时回落到声明类型。
     *
     * @param mimeType 声明的 MIME 类型
     * @param bytes 图片字节
     * @return 规范化后的 MIME 类型
     * @author Joker.X
     */
    internal fun normalizeMimeType(mimeType: String, bytes: ByteArray): String {
        val sniffed = sniffMimeType(bytes)
        if (sniffed != null) return sniffed
        val lower = mimeType.trim().lowercase()
        return when {
            lower == "image/jpg" -> "image/jpeg"
            lower.startsWith("image/") -> lower
            else -> "image/png"
        }
    }

    private fun sniffMimeType(bytes: ByteArray): String? {
        if (bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        ) return "image/png"
        if (bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
        ) return "image/jpeg"
        if (bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        ) return "image/webp"
        return null
    }

    /** JSON 解析实例。 */
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** 把元素安全转换为 JSON 对象。 */
    private fun JsonElement.objOrNull(): JsonObject? = this as? JsonObject

    /** 读取字符串字段。 */
    private fun JsonObject.str(key: String): String =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull.orEmpty()

    /** 读取布尔字段。 */
    private fun JsonObject.bool(key: String): Boolean = (this[key] as? JsonPrimitive)?.booleanOrNull ?: false

    /** 读取数组字段。 */
    private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray

    /** 读取对象字段。 */
    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
}

/**
 * 生图客户端装配，复用外部端点共享客户端的连接池与调度器。
 *
 * @param baseClient 外部端点共享客户端
 * @author Joker.X
 */
@Singleton
internal class ImageGenHttpClients @Inject constructor(
    @param:ExternalApi baseClient: OkHttpClient,
) {
    /** 认证请求客户端，禁止重定向与连接失败重试。 */
    val authClient: OkHttpClient = ImageGenClient.buildAuthClient(baseClient)

    /** 无认证图片下载客户端，禁止 HTTPS 降级。 */
    val downloadClient: OkHttpClient = ImageGenClient.buildDownloadClient(baseClient)
}
