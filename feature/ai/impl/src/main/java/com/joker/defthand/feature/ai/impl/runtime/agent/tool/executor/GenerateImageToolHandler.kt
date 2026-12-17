package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.api.database.entity.AiMessageEntity
import com.joker.defthand.feature.ai.api.database.entity.AiMessageTypes
import com.joker.defthand.feature.ai.api.datastore.ImageGenAspectRatio
import com.joker.defthand.feature.ai.api.datastore.ImageGenResolution
import com.joker.defthand.feature.ai.api.model.imagegen.ImageGenRuntimeConfig
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenConversationHistory
import com.joker.defthand.feature.ai.api.repository.ImageGenSettingsRepository
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.model.AiChatImageJson
import com.joker.defthand.feature.ai.impl.runtime.imagegen.AndroidImageGenReferencePreparer
import com.joker.defthand.feature.ai.impl.runtime.imagegen.GeneratedImageActivityPayload
import com.joker.defthand.feature.ai.impl.runtime.imagegen.GeneratedImageBatchInput
import com.joker.defthand.feature.ai.impl.runtime.imagegen.GeneratedImageRecord
import com.joker.defthand.feature.ai.impl.runtime.imagegen.GeneratedImageRepository
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenCancelScope
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenCancelledException
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenClient
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenException
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenHttpClients
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenInputImage
import com.joker.defthand.feature.ai.api.model.imagegen.ImageGenModelCapability
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenReferencePreparer
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenRequest
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenRunContext
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenRunContextHolder
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenToolCatalog
import com.joker.defthand.feature.ai.impl.runtime.imagegen.GeneratedImageStore
import java.io.File
import java.util.Collections
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * generate_image 工具参数。
 *
 * @param prompt 图像生成或编辑提示词
 * @param aspectRatio 画面宽高比，省略时遵循用户默认设置
 * @param resolution 清晰度档位，省略时遵循用户有效默认档位
 * @param count 生成张数，按接口约束收敛到 1~4
 * @param referenceImages 参考图引用列表，支持会话图片、受管图片标识与本地路径
 * @author Joker.X
 */
@Serializable
internal data class GenerateImageArguments(
    val prompt: String = "",
    @SerialName("aspect_ratio") val aspectRatio: String? = null,
    val resolution: String? = null,
    val count: Int? = null,
    @SerialName("reference_images") val referenceImages: List<String>? = null,
)

/**
 * 生成图片工具执行器。
 *
 * 依次读取生图配置、校验能力约束、解析参考图、调用对应渠道客户端并整批保存生成结果，
 * 最终把结构化图片负载通过工具结果的 command 通道交给聊天界面直接渲染。
 * 失败结果同时保留稳定原因码与可展示的失败载荷。
 *
 * @param settingsRepository 生图设置仓库
 * @param generatedImageRepository 受管生成图片仓库
 * @param messageRepository 对话消息仓库，用于定位当前会话的最近用户图片与最近生成结果
 * @param runContextHolder 当前运行上下文
 * @param httpClients 生图 HTTP 客户端
 * @param referencePreparer 参考图预处理器
 * @author Joker.X
 */
internal class GenerateImageToolHandler(
    private val settingsRepository: ImageGenSettingsRepository,
    private val generatedImageRepository: GeneratedImageRepository,
    private val messageRepository: ImageGenConversationHistory,
    private val runContextHolder: ImageGenRunContextHolder,
    private val httpClients: ImageGenHttpClients,
    private val referencePreparer: ImageGenReferencePreparer = AndroidImageGenReferencePreparer(),
) : AgentToolHandler<GenerateImageArguments>(
    name = ImageGenToolCatalog.TOOL_NAME,
    argumentsSerializer = GenerateImageArguments.serializer(),
) {

    override suspend fun invoke(arguments: GenerateImageArguments): AgentToolOutcome = withContext(Dispatchers.IO) {
        val runContext = runContextHolder.current() ?: ImageGenRunContext()
        val prompt = arguments.prompt.trim()
        if (prompt.isEmpty()) return@withContext failure("EMPTY_PROMPT", "缺少 prompt 提示词参数")
        val requestedRatio = ImageGenAspectRatio.fromWireValue(arguments.aspectRatio)
        val requestedCount = (arguments.count ?: 1).coerceIn(1, 4)

        val config = settingsRepository.resolveRuntimeConfig()
        if (!config.enabled) {
            return@withContext failure("IMAGE_GEN_DISABLED", "AI 生图功能尚未启用，请前往「设置 → AI 生图」开启")
        }
        if (config.apiKey.isBlank()) {
            return@withContext failure(
                "IMAGE_GEN_MISSING_API_KEY",
                "AI 生图尚未配置 API Key，请前往「设置 → AI 生图」填写或关联已有服务商",
            )
        }

        val capability = config.capability
        val rawResolution = arguments.resolution?.trim()?.takeIf { it.isNotEmpty() }
            ?.let(ImageGenResolution::fromWireValue)
            ?: config.effectiveDefaultResolution
        val resolution = capability.clampResolution(rawResolution)
        val aspectRatio = if (requestedRatio == ImageGenAspectRatio.AUTO) config.defaultAspectRatio else requestedRatio
        val rawRefs = arguments.referenceImages.orEmpty()

        val refList = try {
            resolveReferenceImages(rawRefs, capability, runContext)
        } catch (error: ImageGenException) {
            return@withContext failure(
                code = error.code,
                message = error.message,
                payload = failurePayload(config, prompt, aspectRatio, resolution, requestedCount, rawRefs.size, error.message),
            )
        }

        try {
            throwIfCancelled(runContext)
            val generated = runGeneration(
                config = config,
                request = ImageGenRequest(
                    prompt = prompt,
                    aspectRatio = aspectRatio,
                    resolution = resolution,
                    count = requestedCount,
                    referenceImages = refList,
                ),
                runContext = runContext,
            )
            throwIfCancelled(runContext)
            val savedRecords = generatedImageRepository.saveGeneratedImagesBatch(
                inputs = generated.map { output ->
                    GeneratedImageBatchInput(
                        bytes = output.bytes,
                        mimeType = output.mimeType,
                        prompt = output.revisedPrompt ?: prompt,
                        model = config.model,
                        backend = config.backend.wireValue,
                    )
                },
                sessionKey = runContext.sessionKey,
                beforeCommit = { throwIfCancelled(runContext) },
            )
            val payload = successPayload(config, prompt, aspectRatio, resolution, requestedCount, refList.size, savedRecords)
            AgentToolOutcome(
                payload = resultJson(config, savedRecords),
                command = payload.encode(),
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (cancelled: ImageGenCancelledException) {
            throw CancellationException("生图已取消")
        } catch (error: ImageGenException) {
            failure(
                code = error.code,
                message = error.message,
                payload = failurePayload(config, prompt, aspectRatio, resolution, requestedCount, refList.size, error.message),
            )
        } catch (throwable: Exception) {
            if (runContext.isCancelled()) throw CancellationException("生图已取消")
            val message = "生图执行失败（${throwable.javaClass.simpleName}）"
            failure(
                code = "IMAGE_GEN_ERROR",
                message = message,
                payload = failurePayload(config, prompt, aspectRatio, resolution, requestedCount, refList.size, message),
            )
        }
    }

    /** 在可取消的作用域内执行阻塞式 HTTP 生图调用。 */
    private suspend fun runGeneration(
        config: ImageGenRuntimeConfig,
        request: ImageGenRequest,
        runContext: ImageGenRunContext,
    ) = coroutineScope {
        val activeCalls = Collections.synchronizedSet(mutableSetOf<okhttp3.Call>())
        val watchdog = launch(Dispatchers.Default) {
            while (isActive) {
                if (runContext.isCancelled()) {
                    activeCalls.toList().forEach { call -> runCatching { call.cancel() } }
                    break
                }
                delay(CANCEL_POLL_INTERVAL_MS)
            }
        }
        try {
            withContext(Dispatchers.IO) {
                ImageGenClient.generate(
                    config = config,
                    request = request,
                    cancel = ImageGenCancelScope(
                        isCancelled = { runContext.isCancelled() },
                        onCall = { call -> activeCalls += call },
                        onCallFinished = { call -> activeCalls -= call },
                    ),
                    httpClient = httpClients.authClient,
                    imageDownloadClient = httpClients.downloadClient,
                )
            }
        } finally {
            watchdog.cancel()
        }
    }

    /** 校验运行取消状态。 */
    private fun throwIfCancelled(runContext: ImageGenRunContext) {
        if (runContext.isCancelled()) throw ImageGenCancelledException()
    }

    /** 解析参考图引用为经过校验与压缩的输入图片。 */
    private suspend fun resolveReferenceImages(
        rawRefs: List<String>,
        capability: ImageGenModelCapability,
        runContext: ImageGenRunContext,
    ): List<ImageGenInputImage> {
        if (rawRefs.isEmpty()) return emptyList()
        if (!capability.supportsEdit) {
            throw ImageGenException("IMAGE_GEN_EDIT_UNSUPPORTED", "当前生图模型不支持图生图编辑，无法使用参考图")
        }
        val resolved = mutableListOf<ImageGenInputImage>()
        for (rawValue in rawRefs) {
            throwIfCancelled(runContext)
            val raw = rawValue.trim()
            if (raw.isEmpty()) continue
            if (raw.startsWith("data:", ignoreCase = true)) {
                throw ImageGenException("UNSUPPORTED_REFERENCE_FORMAT", "参考图请传 latest_user_image、latest_generated_image、图片 ID 或有效本地路径，不要内联 data URL")
            }
            when (raw.lowercase()) {
                "latest_user_image", "user_image", "latest_user_images" -> {
                    val userImages = loadLatestConversationUserImages(runContext)
                    if (userImages.isEmpty()) {
                        throw ImageGenException("REFERENCE_IMAGE_NOT_FOUND", "当前会话中未找到用户发送的图片，请先发送图片后再编辑")
                    }
                    resolved += userImages
                }

                "latest_generated_image", "previous_generated_image", "last_generated_image" -> {
                    val record = loadLatestConversationGeneratedRecord(runContext)
                        ?: throw ImageGenException("REFERENCE_IMAGE_NOT_FOUND", "当前会话中未找到最近生成的图片，先生成图片或指定图片 ID")
                    resolved += decodeAllowedLocalImage(record.filePath)
                }

                else -> {
                    val targetPath = if (raw.startsWith("img_")) {
                        generatedImageRepository.findById(raw)?.filePath
                            ?: throw ImageGenException("REFERENCE_IMAGE_NOT_FOUND", "找不到指定的生成图片资产（$raw）")
                    } else {
                        raw
                    }
                    resolved += decodeAllowedLocalImage(targetPath)
                }
            }
            if (resolved.size > capability.maxReferenceImages) {
                throw ImageGenException(
                    "TOO_MANY_REFERENCE_IMAGES",
                    "当前生图模型最多支持 ${capability.maxReferenceImages} 张参考图，请减少参考图数量",
                )
            }
        }
        if (resolved.isEmpty()) {
            throw ImageGenException("REFERENCE_IMAGE_NOT_FOUND", "未能解析到有效的参考图片")
        }
        return resolved
    }

    /** 查找当前会话最近一条带图用户消息中的图片。 */
    private suspend fun loadLatestConversationUserImages(runContext: ImageGenRunContext): List<ImageGenInputImage> {
        if (runContext.currentTurnUserImages.isNotEmpty()) {
            return runContext.currentTurnUserImages.mapNotNull { reference ->
                val trimmed = reference.trim()
                if (trimmed.startsWith("data:image/", ignoreCase = true)) {
                    val decoded = GeneratedImageStore.decodeSourceBytes(trimmed)
                    decoded?.let { (bytes, mime) -> referencePreparer.prepare(bytes, mime) }
                } else {
                    runCatching { decodeAllowedLocalImage(trimmed) }.getOrNull()
                }
            }
        }
        val conversationId = runContext.conversationId?.takeIf { it.isNotBlank() } ?: return emptyList()
        val messages = readConversationMessages(conversationId)
        val latestUserWithImages = messages.lastOrNull { row ->
            row.type == AiMessageTypes.USER && AiChatImageJson.decode(row.imagesJson).isNotEmpty()
        } ?: return emptyList()
        val out = mutableListOf<ImageGenInputImage>()
        for (reference in AiChatImageJson.decode(latestUserWithImages.imagesJson)) {
            if (reference.startsWith("data:image/", ignoreCase = true)) {
                val decoded = GeneratedImageStore.decodeSourceBytes(reference) ?: continue
                out += referencePreparer.prepare(decoded.first, decoded.second)
            } else {
                // 历史非 data URL 引用必须经过受管目录或公共存储白名单校验，避免伪造路径被读取。
                runCatching { decodeAllowedLocalImage(reference) }.getOrNull()?.let { out += it }
            }
        }
        return out
    }

    /** 查找当前会话最近一次成功生成的受管图片记录。 */
    private suspend fun loadLatestConversationGeneratedRecord(runContext: ImageGenRunContext): GeneratedImageRecord? {
        val conversationId = runContext.conversationId?.takeIf { it.isNotBlank() }
        if (conversationId != null) {
            val latestTool = readConversationMessages(conversationId)
                .lastOrNull { row ->
                    row.type == AiMessageTypes.TOOL && row.toolName == ImageGenToolCatalog.TOOL_NAME &&
                        row.toolStatus == TOOL_STATUS_SUCCEEDED
                } ?: return null
            val payload = GeneratedImageActivityPayload.decode(latestTool.content) ?: return null
            for (item in payload.images.asReversed()) {
                val managed = generatedImageRepository.findById(item.id)
                if (managed != null) return managed
            }
            return null
        }
        val sessionLatestId = generatedImageRepository.latestGeneratedId(runContext.sessionKey) ?: return null
        return generatedImageRepository.findById(sessionLatestId)
    }

    /** 读取会话消息，读取失败按空历史处理。 */
    private suspend fun readConversationMessages(conversationId: String): List<AiMessageEntity> =
        runCatching { messageRepository.messages(conversationId) }.getOrDefault(emptyList())

    /** 读取并校验本地参考图片路径，仅允许受管生成图目录或公共共享存储中的图片文件。 */
    private fun decodeAllowedLocalImage(path: String): ImageGenInputImage {
        val file = File(path.removePrefix("file://").trim())
        if (!file.isFile || !file.canRead()) {
            throw ImageGenException("REFERENCE_IMAGE_NOT_FOUND", "找不到指定的参考图片文件")
        }
        val canonical = runCatching { file.canonicalFile }.getOrNull()
            ?: throw ImageGenException("REFERENCE_IMAGE_NOT_FOUND", "参考图片路径无效")
        val managed = generatedImageRepository.isManagedFile(canonical)
        val inPublicStorage = isPublicSharedStoragePath(canonical.path)
        if (!managed && !inPublicStorage) {
            throw ImageGenException("REFERENCE_PATH_FORBIDDEN", "出于隐私保护，不允许将应用私有目录文件作为参考图上传")
        }
        if (canonical.length() <= 0L || canonical.length() > MAX_LOCAL_REF_BYTES) {
            throw ImageGenException("REFERENCE_IMAGE_TOO_LARGE", "参考图片体积超出限制（最大 20MB）")
        }
        val bytes = runCatching { canonical.readBytes() }.getOrNull()
            ?: throw ImageGenException("REFERENCE_IMAGE_UNREADABLE", "读取参考图片失败")
        return referencePreparer.prepare(bytes, "image/png")
    }

    /** 判断路径是否位于公共共享存储。 */
    private fun isPublicSharedStoragePath(canonicalPath: String): Boolean {
        val normalized = canonicalPath.trim()
        if (normalized.startsWith("/data/") || normalized.startsWith("/proc/") || normalized.startsWith("/sys/")) {
            return false
        }
        return normalized.startsWith("/storage/emulated/") ||
            normalized.startsWith("/sdcard/") ||
            normalized.startsWith("/mnt/sdcard/")
    }

    /** 构造成功的展示负载。 */
    private fun successPayload(
        config: ImageGenRuntimeConfig,
        prompt: String,
        aspectRatio: ImageGenAspectRatio,
        resolution: ImageGenResolution,
        requestedCount: Int,
        referenceCount: Int,
        savedRecords: List<GeneratedImageRecord>,
    ): GeneratedImageActivityPayload = GeneratedImageActivityPayload(
        prompt = prompt.take(GeneratedImageActivityPayload.PROMPT_LIMIT),
        aspectRatio = aspectRatio.wireValue,
        resolution = resolution.wireValue,
        model = config.model,
        backend = config.backend.wireValue,
        requestedCount = requestedCount,
        referenceCount = referenceCount,
        images = savedRecords.map { rec ->
            GeneratedImageActivityPayload.GeneratedImageItem(
                id = rec.id,
                filePath = rec.filePath,
                mimeType = rec.mimeType,
                width = rec.width,
                height = rec.height,
            )
        },
    )

    /** 构造失败的展示负载。 */
    private fun failurePayload(
        config: ImageGenRuntimeConfig,
        prompt: String,
        aspectRatio: ImageGenAspectRatio,
        resolution: ImageGenResolution,
        requestedCount: Int,
        referenceCount: Int,
        errorMessage: String,
    ): GeneratedImageActivityPayload = GeneratedImageActivityPayload(
        prompt = prompt.take(GeneratedImageActivityPayload.PROMPT_LIMIT),
        aspectRatio = aspectRatio.wireValue,
        resolution = resolution.wireValue,
        model = config.model,
        backend = config.backend.wireValue,
        requestedCount = requestedCount,
        referenceCount = referenceCount,
        errorMessage = errorMessage,
    )

    /** 构造回填给模型的精简结果，只包含图片元信息与规格。 */
    private fun resultJson(config: ImageGenRuntimeConfig, savedRecords: List<GeneratedImageRecord>): kotlinx.serialization.json.JsonObject =
        buildJsonObject {
            put("ok", true)
            put("count", savedRecords.size)
            put("model", config.model)
            put("backend", config.backend.wireValue)
            put("images", buildJsonArray {
                savedRecords.forEach { rec ->
                    add(buildJsonObject {
                        put("id", rec.id)
                        put("width", rec.width)
                        put("height", rec.height)
                        put("mime_type", rec.mimeType)
                    })
                }
            })
            put("display_note", "图片已直接渲染在用户聊天界面中，无需输出 Markdown 图片链接或本地路径；如需继续改图请传 reference_images=[\"latest_generated_image\"] 或具体图片 id。")
        }

    /** 构造带展示负载的失败结果。 */
    private fun failure(
        code: String,
        message: String,
        payload: GeneratedImageActivityPayload? = null,
    ): AgentToolOutcome = AgentToolOutcome(
        payload = buildJsonObject {
            put("ok", false)
            put("code", code)
            put("message", message)
        },
        command = payload?.encode(),
    )

    private companion object {
        /** 参考图本地文件体积上限：20MB。 */
        const val MAX_LOCAL_REF_BYTES = 20L * 1024L * 1024L

        /** 用户取消检查的轮询间隔。 */
        const val CANCEL_POLL_INTERVAL_MS = 50L

        /** 成功工具消息的状态取值。 */
        const val TOOL_STATUS_SUCCEEDED = "succeeded"
    }
}