package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.datastore.AiProviderConfigStoreDataSource
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfigEntries
import com.joker.defthand.feature.ai.api.model.agent.BuiltinProviders
import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthModes
import com.joker.defthand.feature.ai.api.model.agent.ProviderModel
import com.joker.defthand.feature.ai.api.model.agent.ProviderSourceRegistry
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 模型供应商配置仓库实现。
 *
 * 配置的唯一持久化来源是 [AiProviderConfigStoreDataSource]；内存状态 [_entries] 同时承载配置列表
 * 与当前选中项，对外以四个只读状态流下发，读取完成前保持空集合。运行期使用的 [config] 取当前
 * 选中项，没有任何用户配置时回落到内置服务商目录首项，使首次使用阶段仍有可解析的接口地址。
 *
 * 写入串行化：并发保存通过互斥锁排队，内存状态与最后落库的内容保持一致；写入失败时不更新内存
 * 状态，避免界面显示未持久化的配置。日志只记录操作与异常，不记录配置内容。
 *
 * @param aiProviderConfigStoreDataSource 供应商配置本地数据源
 * @param applicationScope 应用级协程作用域
 * @author Joker.X
 */
@Singleton
class AiProviderConfigRepositoryImpl @Inject constructor(
    private val aiProviderConfigStoreDataSource: AiProviderConfigStoreDataSource,
    private val modelCatalog: ProviderModelCatalog,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) : AiProviderConfigRepository {

    /** 写入互斥锁，串行化新增、更新、删除与切换选中。 */
    private val mutex = Mutex()

    /** 内存中的配置集合与选中项。 */
    private val _entries = MutableStateFlow(AiProviderConfigEntries())

    /** 对外暴露的只读配置列表。 */
    override val configs: StateFlow<List<AiProviderConfig>> = _entries
        .map { entries -> entries.configs }
        .stateIn(
            scope = applicationScope,
            started = SharingStarted.Eagerly,
            initialValue = _entries.value.configs,
        )

    /** 对外暴露的只读选中项标识。 */
    override val selectedConfigId: StateFlow<String> = _entries
        .map { entries -> entries.selectedConfigId }
        .stateIn(
            scope = applicationScope,
            started = SharingStarted.Eagerly,
            initialValue = _entries.value.selectedConfigId,
        )

    /** 对外暴露的只读选中配置。 */
    override val selectedConfig: StateFlow<AiProviderConfig?> = _entries
        .map { entries -> entries.selectedConfig }
        .stateIn(
            scope = applicationScope,
            started = SharingStarted.Eagerly,
            initialValue = _entries.value.selectedConfig,
        )

    /** 对外暴露的运行期配置：选中项可用时取选中项，否则取首个启用项，都没有时回落内置默认值。 */
    override val config: StateFlow<AiProviderConfig> = _entries
        .map { entries -> entries.runtimeConfig() ?: defaultConfig() }
        .stateIn(
            scope = applicationScope,
            started = SharingStarted.Eagerly,
            initialValue = _entries.value.runtimeConfig() ?: defaultConfig(),
        )

    init {
        applicationScope.launch {
            val loaded = reload().getOrNull()
            // 进程刚启动时存储可能尚未完成初始化，空结果延迟重读一次，避免首屏只看到端侧模型。
            if (loaded.isNullOrEmpty()) {
                delay(250)
                reload()
            }
        }
    }

    override suspend fun addConfig(config: AiProviderConfig): Result<AiProviderConfig> = mutex.withLock {
        val normalized = config.normalized()
        // 缺少标识的新条目由仓库分配稳定标识，保证列表项与选中项可被引用。
        val target = normalized.copy(
            configId = normalized.configId.ifEmpty { UUID.randomUUID().toString() },
        )
        val seeded = seedModelCatalogIfEmpty(target)
        mutate { entries ->
            val remaining = entries.configs.filterNot { item -> item.configId == target.configId }
            AiProviderConfigEntries(
                configs = remaining + seeded,
                // 停用的新配置不接管当前选中项，避免对话页突然失去可用配置。
                selectedConfigId = if (target.enabled) target.configId else entries.selectedConfigId,
            )
        }.map { seeded }
    }

    override suspend fun updateConfig(config: AiProviderConfig): Result<Unit> = mutex.withLock {
        val normalized = config.normalized()
        mutate { entries ->
            if (normalized.configId.isEmpty()) return@mutate entries
            val exists = entries.configs.any { item -> item.configId == normalized.configId }
            // 标识已存在时原位替换，标识缺失时按新增处理，均保持当前选中项不变。
            val updated = if (exists) {
                entries.configs.map { item ->
                    if (item.configId == normalized.configId) seedModelCatalogIfEmpty(normalized) else item
                }
            } else {
                entries.configs + normalized
            }
            AiProviderConfigEntries(
                configs = updated,
                selectedConfigId = entries.selectedConfigId,
            )
        }.map { }
    }

    override suspend fun deleteConfig(configId: String): Result<Unit> = mutex.withLock {
        mutate { entries ->
            val index = entries.configs.indexOfFirst { item -> item.configId == configId }
            if (index < 0) return@mutate entries
            val remaining = entries.configs.filterNot { item -> item.configId == configId }
            // 删除选中项时选中最接近的一条，避免运行期配置突然落空。
            val selection = if (entries.selectedConfigId == configId) {
                remaining.getOrNull(index.coerceAtMost(remaining.lastIndex))?.configId.orEmpty()
            } else {
                entries.selectedConfigId
            }
            AiProviderConfigEntries(configs = remaining, selectedConfigId = selection)
        }.map { }
    }

    override suspend fun selectConfig(configId: String): Result<Unit> = mutex.withLock {
        val entries = _entries.value
        if (entries.configs.none { item -> item.configId == configId }) {
            return@withLock Result.failure(NoSuchElementException("配置不存在"))
        }
        mutate { current ->
            AiProviderConfigEntries(
                configs = current.configs,
                selectedConfigId = configId,
            )
        }.map { }
    }

    /**
     * 为首次出现的连接补齐官方目录模型。
     *
     * 只对内置或官方域名识别的服务商生效，且仅补齐启用的目录项；已有模型条目的连接保持原样。
     *
     * @param config 待保存配置
     * @return 带初始模型目录的配置
     */
    private fun seedModelCatalogIfEmpty(config: AiProviderConfig): AiProviderConfig {
        if (config.models.isNotEmpty() || config.model.isNotBlank()) return config
        if (ProviderAuthModes.isOAuth(config.authMode)) return config
        val candidates = modelCatalog.modelsForProvider(config).filter { it.enabled }
        if (candidates.isEmpty()) return config
        return config.copy(models = candidates, selectedModelKey = candidates.first().modelKey)
    }

    override suspend fun saveModel(configId: String, model: ProviderModel, select: Boolean): Result<Unit> = mutex.withLock {
        mutate { entries ->
            entries.copy(configs = entries.configs.map { config ->
                if (config.configId != configId) return@map config
                val normalized = model.normalized().let { item ->
                    if (item.modelKey.isEmpty()) item.copy(modelKey = "model-" + java.util.UUID.randomUUID()) else item
                }
                if (normalized.modelId.isEmpty()) return@map config
                val exists = config.models.any { it.modelKey == normalized.modelKey }
                val models = if (exists) {
                    config.models.map { if (it.modelKey == normalized.modelKey) normalized else it }
                } else {
                    config.models + normalized.copy(sortOrder = (config.models.maxOfOrNull { it.sortOrder } ?: -1) + 1)
                }
                val activeKey = when {
                    select -> normalized.modelKey
                    config.selectedModelKey.isEmpty() -> normalized.modelKey
                    else -> config.selectedModelKey
                }
                val active = models.firstOrNull { it.modelKey == activeKey } ?: config.activeModel
                config.copy(models = models, selectedModelKey = active?.modelKey.orEmpty(), model = active?.modelId.orEmpty())
            })
        }.map { }
    }

    override suspend fun deleteModel(configId: String, modelKey: String): Result<Unit> = mutex.withLock {
        mutate { entries ->
            entries.copy(configs = entries.configs.map { config ->
                if (config.configId != configId) return@map config
                val remaining = config.models.filterNot { it.modelKey == modelKey }
                val selected = config.selectedModelKey.takeIf { key -> remaining.any { it.modelKey == key } }
                    ?: remaining.firstOrNull { it.enabled }?.modelKey
                    ?: remaining.firstOrNull()?.modelKey.orEmpty()
                val active = remaining.firstOrNull { it.modelKey == selected }
                config.copy(models = remaining, selectedModelKey = selected, model = active?.modelId.orEmpty())
            })
        }.map { }
    }

    override suspend fun importModels(configId: String, models: List<ProviderModel>, selectFirst: Boolean): Result<Int> = mutex.withLock {
        var imported = 0
        mutate { entries ->
            entries.copy(configs = entries.configs.map { config ->
                if (config.configId != configId) return@map config
                val merged = config.models.toMutableList()
                models.forEach { incoming ->
                    val normalized = incoming.normalized()
                    if (normalized.modelId.isEmpty()) return@forEach
                    val index = merged.indexOfFirst { it.modelId.equals(normalized.modelId, ignoreCase = true) }
                    if (index >= 0) {
                        // 已存在的同模型标识条目更新元数据并保留用户覆写与身份。
                        val stored = merged[index]
                        merged[index] = normalized.copy(
                            modelKey = stored.modelKey,
                            enabled = stored.enabled,
                            isBuiltIn = stored.isBuiltIn || normalized.isBuiltIn,
                            contextWindowOverride = stored.contextWindowOverride ?: normalized.contextWindowOverride,
                            maxOutputTokens = normalized.maxOutputTokens ?: stored.maxOutputTokens,
                            maxOutputTokensOverride = stored.maxOutputTokensOverride,
                            reasoningOverride = stored.reasoningOverride,
                            reasoningCapabilitiesOverride = stored.reasoningCapabilitiesOverride,
                            apiProtocolOverride = stored.apiProtocolOverride,
                            baseUrlOverride = stored.baseUrlOverride,
                            customHeaders = stored.customHeaders,
                            customBody = stored.customBody,
                            source = if (stored.source == "MANUAL") "MANUAL" else normalized.source,
                            createdAt = stored.createdAt,
                            sortOrder = stored.sortOrder,
                        )
                        imported += 1
                    } else {
                        val key = normalized.modelKey.ifEmpty { "model-" + java.util.UUID.randomUUID() }
                        if (merged.none { it.modelKey == key }) {
                            merged += normalized.copy(
                                modelKey = key,
                                sortOrder = (merged.maxOfOrNull { it.sortOrder } ?: -1) + 1,
                                createdAt = System.currentTimeMillis(),
                            )
                            imported += 1
                        }
                    }
                }
                val firstEnable = merged.firstOrNull { it.enabled } ?: merged.firstOrNull()
                val activeKey = if (selectFirst && firstEnable != null) firstEnable.modelKey else config.selectedModelKey
                val active = merged.firstOrNull { it.modelKey == activeKey } ?: firstEnable
                config.copy(models = merged, selectedModelKey = active?.modelKey.orEmpty(), model = active?.modelId.orEmpty())
            })
        }.map { imported }
    }

    override suspend fun selectModel(configId: String, modelKey: String): Result<Unit> = mutex.withLock {
        mutate { entries ->
            entries.copy(configs = entries.configs.map { config ->
                if (config.configId != configId) return@map config
                val target = config.models.firstOrNull { it.modelKey == modelKey } ?: return@map config
                config.copy(selectedModelKey = target.modelKey, model = target.modelId)
            })
        }.map { }
    }

    override suspend fun setModelEnabled(configId: String, modelKey: String, enabled: Boolean): Result<Unit> = mutex.withLock {
        mutate { entries ->
            entries.copy(configs = entries.configs.map { config ->
                if (config.configId != configId) return@map config
                val models = config.models.map { if (it.modelKey == modelKey) it.copy(enabled = enabled) else it }
                val activeKey = config.selectedModelKey.takeIf { key -> models.any { it.modelKey == key && it.enabled } }
                    ?: models.firstOrNull { it.enabled }?.modelKey
                    ?: config.selectedModelKey
                val active = models.firstOrNull { it.modelKey == activeKey } ?: config.activeModel
                config.copy(models = models, selectedModelKey = active?.modelKey.orEmpty(), model = active?.modelId.orEmpty())
            })
        }.map { }
    }

    override suspend fun restoreDefault(): Result<Unit> = mutex.withLock {
        val result = aiProviderConfigStoreDataSource.clearEntries()
        result.onSuccess { _entries.value = AiProviderConfigEntries() }
        result.onFailure { logFailure("清除", it) }
        result
    }

    override suspend fun reload(): Result<List<AiProviderConfig>> = mutex.withLock {
        runCatching { aiProviderConfigStoreDataSource.readEntries() }
            .map { stored -> stored ?: AiProviderConfigEntries() }
            .onSuccess { resolved ->
                // 旧配置缺失模型目录或新增字段时由目录补齐，已有模型与用户覆写保持原样。
                _entries.value = resolved.normalized().let { entries ->
                    entries.copy(configs = entries.configs.map(::seedModelCatalogIfEmpty)).normalized()
                }
            }
            .onFailure { logFailure("读取", it) }
            .map { entries -> entries.configs }
    }

    /**
     * 持久化变换后的配置集合，成功后同步内存状态。
     *
     * 变换结果与当前状态一致时不产生写入，避免无改动的重复落库。
     *
     * @param transform 由当前集合生成新集合的变换
     * @return 保存结果，成功时携带收敛后的集合
     * @author Joker.X
     */
    private suspend fun mutate(
        transform: (AiProviderConfigEntries) -> AiProviderConfigEntries,
    ): Result<AiProviderConfigEntries> {
        val current = _entries.value
        // 收敛非法取值后再比较，保证内存状态与存储内容一致。
        val target = transform(current).normalized()
        if (target == current) return Result.success(target)
        val result = aiProviderConfigStoreDataSource.writeEntries(target)
        result.onSuccess { _entries.value = target }
        result.onFailure { logFailure("保存", it) }
        return result.map { target }
    }

    /**
     * 记录存储操作失败。
     *
     * @param operation 操作名称
     * @param throwable 异常
     * @author Joker.X
     */
    private fun logFailure(operation: String, throwable: Throwable) {
        // 只记录操作与异常，API Key 等配置内容不进入日志。
        AppLogger.e("AI 服务商配置", operation, "失败", throwable)
    }
}

/**
 * 解析运行期使用的配置。
 *
 * 选中项停用时回落到首个启用项，全部停用时返回 null，由调用方回落到内置服务商默认值。
 *
 * @return 可用的运行期配置，没有任何启用配置时为 null
 * @author Joker.X
 */
private fun AiProviderConfigEntries.runtimeConfig(): AiProviderConfig? =
    selectedConfig?.takeIf { it.hasSelectableModel } ?: configs.firstOrNull { it.hasSelectableModel }

/**
 * 构造首次使用的默认配置。
 *
 * 取内置服务商目录首项作为预填来源，目录为空时使用字段默认值。
 *
 * @return 默认供应商配置
 * @author Joker.X
 */
private fun defaultConfig(): AiProviderConfig = BuiltinProviders.defaultConfig()