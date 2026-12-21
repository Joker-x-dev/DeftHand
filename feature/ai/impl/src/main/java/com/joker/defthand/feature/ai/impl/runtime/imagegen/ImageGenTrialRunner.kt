package com.joker.defthand.feature.ai.impl.runtime.imagegen

import com.joker.defthand.feature.ai.api.datastore.ImageGenAspectRatio
import com.joker.defthand.feature.ai.api.datastore.ImageGenCredentials
import com.joker.defthand.feature.ai.api.datastore.ImageGenSettings
import com.joker.defthand.feature.ai.api.repository.ImageGenSettingsRepository
import java.util.Collections
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call

/**
 * AI 生图设置页试画执行器。
 *
 * 用草稿设置与独立凭据解析运行时配置，发起一次真实生图请求并把结果保存到受管图库，
 * 让 ViewModel 只协调页面状态，不直接访问 HTTP 客户端。
 *
 * @param settingsRepository 生图设置仓库
 * @param generatedImageRepository 受管生成图片仓库
 * @param httpClients 生图 HTTP 客户端
 * @author Joker.X
 */
@Singleton
internal class ImageGenTrialRunner @Inject constructor(
    private val settingsRepository: ImageGenSettingsRepository,
    private val generatedImageRepository: GeneratedImageRepository,
    private val httpClients: ImageGenHttpClients,
) {
    /**
     * 按草稿配置试画一张并保存到图库。
     *
     * @param settings 草稿设置
     * @param credentials 草稿独立凭据
     * @param prompt 试画提示词
     * @param savedPrompt 图库记录保存的标题
     * @param isCancelled 是否已取消
     * @return 新保存的图片记录
     * @author Joker.X
     */
    suspend fun runTrial(
        settings: ImageGenSettings,
        credentials: ImageGenCredentials,
        prompt: String,
        savedPrompt: String,
        isCancelled: () -> Boolean,
    ): GeneratedImageRecord = coroutineScope {
        val activeCalls = Collections.synchronizedSet(mutableSetOf<Call>())
        val watchdog = launch(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) {
            try {
                while (isActive && !isCancelled()) delay(CANCEL_POLL_INTERVAL_MS)
            } finally {
                // 父任务取消时轮询同时终止，阻塞中的请求仍须显式中断。
                synchronized(activeCalls) { activeCalls.toList() }.forEach { it.cancel() }
            }
        }
        try {
            withContext(Dispatchers.IO) {
                val resolved = settingsRepository.resolveRuntimeConfig(
                    settingsOverride = settings.copy(enabled = true),
                    credentialsOverride = credentials,
                )
                if (resolved.apiKey.isBlank()) {
                    throw ImageGenException("IMAGE_GEN_MISSING_API_KEY", "请先填写 API Key 或关联已有提供商后再试画")
                }
                ImageGenSettingsRepository.validateEndpointUrl(resolved.baseUrl)?.let { err ->
                    throw ImageGenException("IMAGE_GEN_INVALID_URL", err)
                }
                val output = ImageGenClient.generate(
                    config = resolved,
                    request = ImageGenRequest(
                        prompt = prompt,
                        aspectRatio = ImageGenAspectRatio.RATIO_1_1,
                        // 试画采用有效默认分辨率，提前暴露高分辨率档位与模型的不兼容。
                        resolution = resolved.effectiveDefaultResolution,
                        count = 1,
                    ),
                    cancel = ImageGenCancelScope(
                        isCancelled = isCancelled,
                        onCall = { call ->
                            activeCalls += call
                            if (isCancelled() || !isActive) call.cancel()
                        },
                        onCallFinished = { call -> activeCalls -= call },
                    ),
                    httpClient = httpClients.authClient,
                    imageDownloadClient = httpClients.downloadClient,
                )
                ensureActive()
                val first = output.firstOrNull() ?: throw ImageGenException("IMAGE_GEN_EMPTY_OUTPUT", "试画未返回图片")
                generatedImageRepository.saveGeneratedImage(
                    bytes = first.bytes,
                    mimeType = first.mimeType,
                    prompt = savedPrompt,
                    model = resolved.model,
                    backend = resolved.backend.wireValue,
                )
            }
        } finally {
            watchdog.cancel()
        }
    }

    private companion object {
        /** 试画取消检查的轮询间隔（毫秒）。 */
        const val CANCEL_POLL_INTERVAL_MS = 50L
    }
}
