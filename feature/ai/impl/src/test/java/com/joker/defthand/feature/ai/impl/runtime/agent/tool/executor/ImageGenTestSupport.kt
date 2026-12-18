package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import android.net.Uri
import com.joker.defthand.feature.ai.api.datastore.ImageGenCredentials
import com.joker.defthand.feature.ai.api.datastore.ImageGenCredentialsStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.ImageGenSettings
import com.joker.defthand.feature.ai.api.datastore.ImageGenSettingsStoreDataSource
import com.joker.defthand.feature.ai.impl.model.AiComposerAttachment
import com.joker.defthand.feature.ai.impl.runtime.imagegen.GeneratedImageBatchInput
import com.joker.defthand.feature.ai.impl.runtime.imagegen.GeneratedImageRecord
import com.joker.defthand.feature.ai.impl.runtime.imagegen.GeneratedImageRepository
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.ProviderModel
import com.joker.defthand.feature.ai.api.repository.AiProviderConfigRepository
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** 生图设置数据源内存假实现。 */
internal class FakeImageGenSettingsStore(
    var stored: ImageGenSettings? = null,
) : ImageGenSettingsStoreDataSource {
    override suspend fun readSettings(): ImageGenSettings? = stored
    override suspend fun writeSettings(settings: ImageGenSettings): Result<Unit> { stored = settings; return Result.success(Unit) }
}

/** 生图凭据数据源内存假实现。 */
internal class FakeImageGenCredentialsStore(
    var stored: ImageGenCredentials = ImageGenCredentials(),
) : ImageGenCredentialsStoreDataSource {
    override suspend fun readCredentials(): ImageGenCredentials = stored
    override suspend fun writeCredentials(credentials: ImageGenCredentials): Result<Unit> { stored = credentials; return Result.success(Unit) }
}

/** 受管生成图片仓库内存假实现。 */
internal class FakeGeneratedImageRepository : GeneratedImageRepository {
    val records = mutableListOf<GeneratedImageRecord>()
    val savedInputs = mutableListOf<List<GeneratedImageBatchInput>>()
    var failSave: Boolean = false
    private var latest: String? = null

    override fun listRecords(): List<GeneratedImageRecord> = records.toList()

    override fun saveGeneratedImagesBatch(inputs: List<GeneratedImageBatchInput>, sessionKey: String?, beforeCommit: () -> Unit): List<GeneratedImageRecord> {
        if (failSave) error("save failed")
        savedInputs += inputs
        val created = inputs.mapIndexed { index, input ->
            beforeCommit()
            GeneratedImageRecord(
                id = "img_${records.size + index}_${System.nanoTime()}",
                filePath = "/managed/generated/${records.size + index}.png",
                mimeType = input.mimeType,
                width = 1024,
                height = 1024,
                bytes = input.bytes.size.toLong(),
                prompt = input.prompt,
                model = input.model,
                backend = input.backend,
            )
        }
        records.addAll(0, created)
        if (!sessionKey.isNullOrBlank()) latest = created.lastOrNull()?.id
        return created
    }

    override fun saveGeneratedImage(bytes: ByteArray, mimeType: String, prompt: String, model: String, backend: String): GeneratedImageRecord =
        saveGeneratedImagesBatch(listOf(GeneratedImageBatchInput(bytes, mimeType, prompt, model, backend))).single()

    override fun findById(id: String): GeneratedImageRecord? = records.firstOrNull { it.id == id }

    override fun deleteRecord(filePath: String): Boolean = records.removeAll { it.filePath == filePath }

    override fun clearAll(): Int { val count = records.size; records.clear(); return count }

    override fun totalStorageBytes(): Long = records.sumOf { it.bytes }

    override fun isManagedFile(file: File): Boolean = records.any { it.filePath == file.absolutePath }

    override fun latestGeneratedId(sessionKey: String?): String? = latest

    override fun saveToSystemGallery(source: String): Result<Uri> = Result.failure(UnsupportedOperationException())

    override fun shareImage(source: String): Result<Unit> = Result.failure(UnsupportedOperationException())

    override fun toComposerAttachment(record: GeneratedImageRecord): AiComposerAttachment.Image? = null
}

/** 供应商配置仓库内存假实现。 */
internal class FakeAiProviderConfigRepository(
    providers: List<AiProviderConfig> = emptyList(),
) : AiProviderConfigRepository {
    private val _configs = MutableStateFlow(providers)
    override val configs: StateFlow<List<AiProviderConfig>> = _configs
    override val selectedConfigId: StateFlow<String> = MutableStateFlow(providers.firstOrNull()?.configId.orEmpty())
    override val selectedConfig: StateFlow<AiProviderConfig?> = MutableStateFlow(providers.firstOrNull())
    override val config: StateFlow<AiProviderConfig> = MutableStateFlow(providers.firstOrNull() ?: AiProviderConfig())
    override suspend fun addConfig(config: AiProviderConfig): Result<AiProviderConfig> = Result.success(config)
    override suspend fun updateConfig(config: AiProviderConfig): Result<Unit> = Result.success(Unit)
    override suspend fun deleteConfig(configId: String): Result<Unit> = Result.success(Unit)
    override suspend fun selectConfig(configId: String): Result<Unit> = Result.success(Unit)
    override suspend fun restoreDefault(): Result<Unit> = Result.success(Unit)
    override suspend fun reload(): Result<List<AiProviderConfig>> = Result.success(_configs.value)
    override suspend fun saveModel(configId: String, model: ProviderModel, select: Boolean): Result<Unit> = Result.success(Unit)
    override suspend fun deleteModel(configId: String, modelKey: String): Result<Unit> = Result.success(Unit)
    override suspend fun importModels(configId: String, models: List<ProviderModel>, selectFirst: Boolean): Result<Int> = Result.success(models.size)
    override suspend fun selectModel(configId: String, modelKey: String): Result<Unit> = Result.success(Unit)
    override suspend fun setModelEnabled(configId: String, modelKey: String, enabled: Boolean): Result<Unit> = Result.success(Unit)
}
