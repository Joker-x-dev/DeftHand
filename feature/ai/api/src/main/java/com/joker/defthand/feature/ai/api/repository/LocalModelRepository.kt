package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.model.LocalModel
import com.joker.defthand.feature.ai.api.model.LocalModelConfig
import com.joker.defthand.feature.ai.api.model.LocalModelStatus
import com.joker.defthand.feature.ai.api.model.ModelDownloadNotifier
import com.joker.defthand.feature.ai.api.database.AiLocalModelDataSource
import com.joker.defthand.core.network.annotation.ExternalApi
import com.joker.defthand.core.network.exception.HttpFailureException
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import com.joker.defthand.feature.ai.api.R as AiRes

/**
 * 端侧本地模型下载与存储仓库（库驱动）。
 *
 * 本地模型的唯一事实来源是 `ai_local_model` 表：用户点击下载时写入该条记录并开始下载，
 * 手动导入时也写入该表；后端可下载清单只走网络，不落库。删除时同时删文件与记录。
 *
 * 模型下载地址由模型清单提供，属外部端点，因此复用外部端点共享客户端，
 * 不在仓库内新建客户端。
 *
 * @param scope 应用级协程作用域
 * @param localModelDataSource 本地模型本地数据源
 * @param localModelConfigStoreRepository 端侧模型个性化设置仓库，删除模型时清理其覆盖值
 * @param externalOkHttpClient 外部端点共享客户端，仅用于派生下载客户端
 * @author Joker.X
 */
@Singleton
class LocalModelRepository @Inject constructor(
    @ApplicationScope private val scope: CoroutineScope,
    private val localModelDataSource: AiLocalModelDataSource,
    private val localModelConfigStoreRepository: LocalModelConfigStoreRepository,
    @ExternalApi externalOkHttpClient: OkHttpClient,
) {

    /**
     * 下载客户端。
     *
     * 大文件慢速下载不能有读取超时，因此在外部端点共享客户端基础上单独放宽；
     * 连接池、调度器与日志拦截器仍复用同一实例。
     */
    private val client: OkHttpClient = externalOkHttpClient.newBuilder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    /** 各模型进行中的下载状态。 */
    private val _statuses = MutableStateFlow<Map<String, LocalModelStatus>>(emptyMap())

    /** 对外暴露的只读下载状态流。 */
    val statuses: StateFlow<Map<String, LocalModelStatus>> = _statuses.asStateFlow()

    /** 已下载与已导入的本地模型，来自 `ai_local_model` 表。 */
    private val _models = MutableStateFlow<List<LocalModel>>(emptyList())

    /** 对外暴露的只读本地模型列表。 */
    val models: StateFlow<List<LocalModel>> = _models.asStateFlow()

    /** 进行中的下载任务。 */
    private val jobs = ConcurrentHashMap<String, Job>()

    init {
        // 本地模型表变化时刷新列表与安装状态。
        scope.launch {
            localModelDataSource.observeAll().collect { list ->
                _models.value = list
                rescanStatuses(list)
            }
        }
    }

    /**
     * 按当前本地模型重算安装状态，保留进行中的下载状态。
     *
     * @param localModels 本地模型列表
     * @author Joker.X
     */
    private fun rescanStatuses(localModels: List<LocalModel>) {
        _statuses.update { current ->
            val result = current.filterValues { it.downloading }.toMutableMap()
            localModels.forEach { model ->
                if (result[model.id]?.downloading != true) {
                    result[model.id] = LocalModelStatus(installed = true)
                }
            }
            result
        }
    }

    /**
     * 从系统文件选择器导入模型文件。
     *
     * 复制所选文件到导入目录，成功后按用户配置写入 `ai_local_model` 表。在 IO 线程执行，避免阻塞。
     *
     * @param uri 所选文件的 content URI
     * @param displayName 用户设置的展示名称，为空时回落到文件名
     * @param config 默认推理参数（上下文长度、Top-K、Top-P、温度）
     * @param supportVision 是否支持图片输入
     * @param speculativeDecoding 是否支持投机解码
     * @param accelerators 兼容的加速器集合，如 ["gpu","cpu"]
     * @return 导入成功时为 true
     * @author Joker.X
     */
    suspend fun importModel(
        uri: android.net.Uri,
        displayName: String,
        config: LocalModelConfig,
        supportVision: Boolean,
        speculativeDecoding: Boolean,
        accelerators: List<String>,
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = AppRuntimeContext.application.contentResolver
            val name = displayNameOf(uri) ?: "imported_${System.currentTimeMillis()}$MODEL_EXTENSION"
            val dir = importedDir()
            if (!dir.exists()) dir.mkdirs()
            val target = File(dir, name)
            resolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: error("无法读取所选文件")
            localModelDataSource.upsert(
                LocalModel(
                    id = name,
                    displayName = displayName.ifBlank { name.substringBeforeLast('.') },
                    modelId = "",
                    fileName = name,
                    commitHash = "",
                    sizeBytes = target.length(),
                    minRamGb = 0,
                    supportVision = supportVision,
                    description = AppRuntimeContext.application.getString(AiRes.string.ai_model_desc_imported),
                    defaultMaxTokens = config.maxNumTokens,
                    defaultTopK = config.topK,
                    defaultTopP = config.topP,
                    defaultTemperature = config.temperature,
                    accelerators = accelerators,
                    speculativeDecoding = speculativeDecoding,
                    imported = true,
                )
            )
            true
        }.getOrElse { error ->
            false
        }
    }

    /**
     * 读取所选文件的显示名。
     *
     * @param uri 文件 URI
     * @return 文件名，读取失败时为 null
     * @author Joker.X
     */
    fun displayNameOf(uri: android.net.Uri): String? = runCatching {
        val resolver = AppRuntimeContext.application.contentResolver
        resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }.getOrNull()

    /**
     * 模型文件的本地路径。
     *
     * @param model 模型
     * @return 目标文件
     * @author Joker.X
     */
    fun modelFile(model: LocalModel): File = if (model.imported) {
        File(importedDir(), model.fileName)
    } else {
        File(modelsDir(), "${model.id}/${model.fileName}")
    }

    /**
     * 判断模型文件是否已安装。
     *
     * @param model 模型
     * @return 已安装时为 true
     * @author Joker.X
     */
    fun isInstalled(model: LocalModel): Boolean = modelFile(model).let { it.isFile && it.length() > 0L }

    /**
     * 按标识查找本地模型。
     *
     * @param id 模型标识
     * @return 模型，未找到时为 null
     * @author Joker.X
     */
    fun find(id: String): LocalModel? = _models.value.firstOrNull { it.id == id }

    /**
     * 用网络模型清单刷新已安装模型的能力声明与默认参数。
     *
     * 后端清单只在下载弹层与模型页拉取，不落库；已安装模型的能力（思考、Agent、视觉、音频、
     * 投机解码）与上下文默认值以网络清单为准，避免升级后旧记录仍按旧能力运行。
     * 只更新已存在的记录，保留安装状态与用户个性化设置。
     *
     * @param catalog 网络模型转换后的运行时描述
     * @author Joker.X
     */
    fun syncCapabilities(catalog: List<LocalModel>) {
        if (catalog.isEmpty()) return
        val installed = _models.value.associateBy { model -> model.id }
        val updates = catalog.mapNotNull { incoming ->
            val existing = installed[incoming.id] ?: return@mapNotNull null
            if (existing.supportThinking == incoming.supportThinking &&
                existing.supportAgent == incoming.supportAgent &&
                existing.supportVision == incoming.supportVision &&
                existing.supportAudio == incoming.supportAudio &&
                existing.speculativeDecoding == incoming.speculativeDecoding &&
                existing.maxContextLength == incoming.maxContextLength &&
                existing.defaultMaxTokens == incoming.defaultMaxTokens
            ) {
                return@mapNotNull null
            }
            existing.copy(
                supportThinking = incoming.supportThinking,
                supportAgent = incoming.supportAgent,
                supportVision = incoming.supportVision,
                supportAudio = incoming.supportAudio,
                speculativeDecoding = incoming.speculativeDecoding,
                maxContextLength = incoming.maxContextLength.takeIf { it > 0 } ?: existing.maxContextLength,
                defaultMaxTokens = incoming.defaultMaxTokens.takeIf { it > 0 } ?: existing.defaultMaxTokens,
            )
        }
        if (updates.isEmpty()) return
        scope.launch {
            updates.forEach { model -> localModelDataSource.upsert(model) }
        }
    }

    /**
     * 下载并安装模型。
     *
     * 点击即写入 `ai_local_model` 记录并开始下载；下载写入 `.part` 临时文件，完成后重命名，
     * 失败或取消时删除临时文件与记录。已在进行中时忽略重复请求。
     *
     * @param model 模型
     * @author Joker.X
     */
    fun download(model: LocalModel) {
        if (jobs.containsKey(model.id)) return
        val target = modelFile(model)
        target.parentFile?.mkdirs()
        val part = File(target.parentFile, "${target.name}.part")
        _statuses.update {
            it + (model.id to LocalModelStatus(downloading = true, totalBytes = model.sizeBytes))
        }
        // 点击即落库，作为「本地模型」的基线记录。
        scope.launch { localModelDataSource.upsert(model) }
        // 通知栏展示下载进度。
        ModelDownloadNotifier.update(model.displayName, 0)
        val job = scope.launch(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder().url(downloadUrl(model)).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw HttpFailureException(response.code, request.url.toString())
                    }
                    val body = response.body
                    val total = body.contentLength().takeIf { it > 0L } ?: model.sizeBytes
                    body.byteStream().use { input ->
                        part.outputStream().use { output ->
                            val buffer = ByteArray(BUFFER_SIZE)
                            var received = 0L
                            var lastPercent = -1
                            var lastUpdateMs = 0L
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                received += read
                                // 通知栏进度按整百分点刷新，避免高频重建通知。
                                val percent = if (total > 0L) ((received * 100) / total).toInt() else 0
                                // 界面状态流按时间间隔刷新，避免每个 IO 块都触发 GC。
                                val now = System.currentTimeMillis()
                                if (now - lastUpdateMs >= STATUS_UPDATE_INTERVAL_MS || percent != lastPercent) {
                                    lastUpdateMs = now
                                    _statuses.update {
                                        it + (
                                            model.id to LocalModelStatus(
                                                downloading = true,
                                                receivedBytes = received,
                                                totalBytes = total,
                                            )
                                            )
                                    }
                                    if (percent != lastPercent) {
                                        lastPercent = percent
                                        ModelDownloadNotifier.update(model.displayName, percent)
                                    }
                                }
                            }
                        }
                    }
                }
                if (!part.renameTo(target)) {
                    part.copyTo(target, overwrite = true)
                    part.delete()
                }
            }.onSuccess {
                _statuses.update { it + (model.id to LocalModelStatus(installed = true)) }
            }.onFailure { error ->
                part.delete()
                // 失败或取消时回滚记录，避免留下无文件的条目。
                localModelDataSource.delete(model.id)
                if (error is CancellationException) {
                    _statuses.update { it - model.id }
                } else {
                    _statuses.update {
                        it + (model.id to LocalModelStatus(error = error.message ?: "下载失败"))
                    }
                }
            }
            jobs.remove(model.id)
            // 全部下载结束或失败后移除进度通知。
            if (jobs.isEmpty()) ModelDownloadNotifier.cancel()
        }
        jobs[model.id] = job
    }

    /**
     * 取消下载。
     *
     * @param model 模型
     * @author Joker.X
     */
    fun cancel(model: LocalModel) {
        jobs.remove(model.id)?.cancel()
    }

    /**
     * 删除本地模型及其文件，并移除记录与个性化设置。
     *
     * @param model 模型
     * @author Joker.X
     */
    fun delete(model: LocalModel) {
        jobs.remove(model.id)?.cancel()
        runCatching { modelFile(model).delete() }
        // 非导入模型清理已空的模型目录。
        if (!model.imported) {
            runCatching { modelFile(model).parentFile?.takeIf { it.list()?.isEmpty() == true }?.delete() }
        }
        scope.launch {
            localModelDataSource.delete(model.id)
            // 同步清理该模型的性能调节覆盖值，避免留下孤儿记录。
            localModelConfigStoreRepository.reset(model.id)
        }
        _statuses.update { it - model.id }
    }

    /**
     * 模型根目录。
     *
     * @return 模型存储目录
     * @author Joker.X
     */
    private fun modelsDir(): File = File(AppRuntimeContext.application.filesDir, MODELS_DIR)

    /**
     * 导入模型目录。
     *
     * @return 导入目录
     * @author Joker.X
     */
    private fun importedDir(): File = File(modelsDir(), IMPORTS_DIR)

    /**
     * 构建模型下载地址。
     *
     * 优先使用后端下发的 downloadUrl，为空时按国内镜像主机与仓库字段拼接。
     *
     * @param model 模型
     * @return 下载地址
     * @author Joker.X
     */
    private fun downloadUrl(model: LocalModel): String {
        return model.downloadUrl?.takeIf { it.isNotBlank() }
            ?: "$MIRROR_HOST/${model.modelId}/resolve/${model.commitHash}/${model.fileName}?download=true"
    }

    private companion object {
        /** HuggingFace 国内镜像主机。 */
        const val MIRROR_HOST = "https://hf-mirror.com"
        /** 模型存储子目录。 */
        const val MODELS_DIR = "ai_models"

        /** 导入模型子目录。 */
        const val IMPORTS_DIR = "_imports"

        /** 支持的模型文件扩展名。 */
        const val MODEL_EXTENSION = ".litertlm"

        /** 下载缓冲区大小。 */
        const val BUFFER_SIZE = 128 * 1024

        /** 界面状态流刷新间隔，避免每个 IO 块都触发 StateFlow 更新加剧 GC。 */
        const val STATUS_UPDATE_INTERVAL_MS = 500L
    }
}
