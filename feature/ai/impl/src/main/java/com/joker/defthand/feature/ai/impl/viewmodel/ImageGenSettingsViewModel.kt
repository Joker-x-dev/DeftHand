package com.joker.defthand.feature.ai.impl.viewmodel

import android.content.Context
import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseFormViewModel
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.core.ui.component.form.showFormFeedback
import com.joker.defthand.feature.ai.api.datastore.ImageGenAspectRatio
import com.joker.defthand.feature.ai.api.datastore.ImageGenBackend
import com.joker.defthand.feature.ai.api.datastore.ImageGenCredentials
import com.joker.defthand.feature.ai.api.datastore.ImageGenCredentialsUnavailable
import com.joker.defthand.feature.ai.api.datastore.ImageGenResolution
import com.joker.defthand.feature.ai.api.datastore.ImageGenSettings
import com.joker.defthand.feature.ai.api.model.imagegen.ImageGenModelCapability
import com.joker.defthand.feature.ai.api.model.imagegen.ImageGenRuntimeConfig
import com.joker.defthand.feature.ai.api.repository.AiProviderConfigRepository
import com.joker.defthand.feature.ai.api.repository.ImageGenSettingsRepository
import com.joker.defthand.feature.ai.api.repository.LinkedImageProviderOption
import com.joker.defthand.feature.ai.impl.R as ImplRes
import com.joker.defthand.feature.ai.impl.runtime.imagegen.GeneratedImageRepository
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenCancelledException
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenException
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenTrialRunner
import com.joker.defthand.feature.ai.impl.state.AiImageGenSettingsState
import com.joker.defthand.feature.ai.impl.state.ImageGenSettingsFeedback
import com.joker.defthand.feature.ai.impl.state.ImageGenSettingsUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * AI 生图图库容量摘要。
 *
 * @param count 本地图片数量
 * @param totalBytes 本地图片占用字节数
 * @author Joker.X
 */
internal data class ImageGenGallerySummary(
    val count: Int = 0,
    val totalBytes: Long = 0L,
)

/**
 * AI 生图表单草稿。
 *
 * @param settings 生图设置
 * @param credentials 独立渠道凭据
 * @author Joker.X
 */
internal data class ImageGenSettingsDraft(
    val settings: ImageGenSettings = ImageGenSettings(),
    val credentials: ImageGenCredentials = ImageGenCredentials(),
)

/** 生图表单可定位的配置项。 */
internal enum class ImageGenField {
    /** 模型标识。 */
    Model,
    /** 服务地址。 */
    Endpoint,
    /** 独立或关联凭据。 */
    Key,
}

/**
 * 校验最终生效的配置，默认值与关联来源由仓库统一解析。
 * @param resolved 生效配置
 * @return 按界面顺序排列的字段错误资源
 */
internal fun imageGenErrors(resolved: ImageGenRuntimeConfig): Map<ImageGenField, Int> = buildMap {
    if (!resolved.enabled) return@buildMap
    if (resolved.model.isBlank()) put(ImageGenField.Model, ImplRes.string.imagegen_error_model_id_empty)
    if (ImageGenSettingsRepository.validateEndpointFormat(resolved.baseUrl) != null) {
        put(ImageGenField.Endpoint, ImplRes.string.imagegen_error_endpoint)
    }
    if (resolved.apiKey.isBlank()) put(ImageGenField.Key, ImplRes.string.imagegen_error_enable_requires_api_key)
}

/**
 * 写入前必须取得可恢复的凭据快照，避免解密失败时覆盖其他渠道。
 * @param credentials 表单凭据
 * @param read 读取持久化凭据
 * @param write 写入整组凭据
 * @param saveSettings 写入生图偏好，失败时抛出异常
 */
internal suspend fun saveImageGenDraft(
    credentials: ImageGenCredentials,
    read: suspend () -> ImageGenCredentials,
    write: suspend (ImageGenCredentials) -> Result<Unit>,
    saveSettings: suspend () -> Unit,
) {
    val previous = read()
    if (previous == credentials) return saveSettings()
    // 两处存储无法共享事务，写入开始后保证执行到提交或回滚。
    withContext(NonCancellable) {
        write(credentials).getOrThrow()
        try {
            saveSettings()
        } catch (failure: Exception) {
            write(previous).exceptionOrNull()?.let(failure::addSuppressed)
            throw failure
        }
    }
}

/** 后台主机校验失败。 */
private class InvalidImageEndpoint : IllegalArgumentException()

/**
 * AI 生图设置页 ViewModel。
 *
 * 草稿设置与独立凭据在保存前只存在于内存状态；保存与试画都通过仓库解析带凭据的运行时配置，
 * 页面只读取独立状态流并转发事件。草稿、未保存标记、保存锁与返回确认由 [BaseFormViewModel] 管理。
 *
 * @param settingsRepository 生图设置仓库
 * @param settingsState 生图设置全局状态
 * @param providerConfigRepository 模型供应商配置仓库
 * @param generatedImageRepository 受管生成图片仓库
 * @param trialRunner 试画执行器
 * @param context 应用上下文
 * @author Joker.X
 */
@HiltViewModel
internal class ImageGenSettingsViewModel @Inject constructor(
    private val settingsRepository: ImageGenSettingsRepository,
    private val settingsState: AiImageGenSettingsState,
    providerConfigRepository: AiProviderConfigRepository,
    private val generatedImageRepository: GeneratedImageRepository,
    private val trialRunner: ImageGenTrialRunner,
    @param:ApplicationContext private val context: Context,
) : BaseFormViewModel<ImageGenSettingsDraft, ImageGenField, Int>(
    initial = ImageGenSettingsDraft(),
    validator = { draft ->
        imageGenErrors(
            ImageGenSettingsRepository.resolveRuntimeConfigPure(
                draft.settings, draft.credentials, providerConfigRepository.configs.value,
            ),
        )
    },
) {

    /** 设置页阶段可变状态源。 */
    private val _uiState = MutableStateFlow<ImageGenSettingsUiState>(ImageGenSettingsUiState.Loading)

    /** 页面阶段。 */
    val uiState: StateFlow<ImageGenSettingsUiState> = _uiState.asStateFlow()

    /** 试画进行中与最近一次预览。 */
    private val _feedback = MutableStateFlow(ImageGenSettingsFeedback())

    /** 试画反馈。 */
    val feedback: StateFlow<ImageGenSettingsFeedback> = _feedback.asStateFlow()

    /** 图库容量摘要可变状态源。 */
    private val _gallerySummary = MutableStateFlow(ImageGenGallerySummary())

    /** 本地图库容量摘要。 */
    val gallerySummary: StateFlow<ImageGenGallerySummary> = _gallerySummary.asStateFlow()

    /** 各生图渠道可关联的已有服务商。 */
    val linkedProviders: StateFlow<Map<ImageGenBackend, List<LinkedImageProviderOption>>> =
        providerConfigRepository.configs.map { providers ->
            ImageGenBackend.entries.associateWith { backend ->
                settingsRepository.availableLinkedProviders(backend, providers)
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = ImageGenBackend.entries.associateWith { emptyList() },
        )

    init {
        load()
    }

    /** 读取已保存设置、凭据与图库容量。 */
    fun onRetry() = load()

    private fun load() {
        viewModelScope.launch {
            _uiState.value = ImageGenSettingsUiState.Loading
            runCatching {
                settingsState.awaitLoaded()
                val saved = settingsState.settings.value
                saved to settingsRepository.credentials()
            }.onSuccess { (saved, loadedCredentials) ->
                form.load(ImageGenSettingsDraft(saved, loadedCredentials))
                _feedback.value = ImageGenSettingsFeedback()
                _uiState.value = ImageGenSettingsUiState.Success
                refreshGallerySummary()
            }.onFailure {
                if (it is CancellationException) throw it
                if (it is ImageGenCredentialsUnavailable) AppSnackbar.show(ImplRes.string.imagegen_error_decrypt_failed)
                _uiState.value = ImageGenSettingsUiState.Error
            }
        }
    }

    /** 刷新本地图库容量摘要；读取失败时保留上次摘要。 */
    fun refreshGallerySummary() {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    ImageGenGallerySummary(
                        count = generatedImageRepository.listRecords().size,
                        totalBytes = generatedImageRepository.totalStorageBytes(),
                    )
                }
            }.onSuccess { summary -> _gallerySummary.value = summary }
        }
    }

    /**
     * 修改草稿设置。
     *
     * @param transform 设置变换
     * @author Joker.X
     */
    fun editSettings(transform: (ImageGenSettings) -> ImageGenSettings) {
        if (actionRunning.value || saving.value) return
        form.update(draft.value.copy(settings = transform(draft.value.settings)))
    }

    /**
     * 修改指定渠道的独立 API Key。
     *
     * @param backend 生图渠道
     * @param value 密钥文本
     * @author Joker.X
     */
    fun editApiKey(backend: ImageGenBackend, value: String) {
        if (actionRunning.value || saving.value) return
        form.update(draft.value.copy(credentials = draft.value.credentials.withValue(backend, value)))
    }

    /**
     * 切换关联服务商；切换回关联模式时清空该渠道的独立 Key。
     *
     * @param backend 生图渠道
     * @param providerId 关联标识，空字符串为自动匹配，或独立配置标识
     * @author Joker.X
     */
    fun selectLinkedProvider(backend: ImageGenBackend, providerId: String) {
        if (actionRunning.value || saving.value) return
        if (providerId != ImageGenSettings.STANDALONE_LINK_ID) {
            form.update(draft.value.copy(credentials = draft.value.credentials.clear(backend)))
        }
        editSettings { settings -> settings.withLinkedProviderId(backend, providerId) }
    }

    /**
     * 切换渠道并收敛默认清晰度到新模型支持的档位。
     *
     * @param backend 目标渠道
     * @author Joker.X
     */
    fun selectBackend(backend: ImageGenBackend) {
        editSettings { settings ->
            val nextModel = settings.model(backend)
            val nextCapability = ImageGenModelCapability.resolve(backend, nextModel)
            settings.copy(backend = backend, defaultResolution = nextCapability.clampResolution(settings.defaultResolution))
        }
    }

    /**
     * 选择模型预设并收敛默认清晰度。
     *
     * @param backend 生图渠道
     * @param model 模型标识
     * @author Joker.X
     */
    fun selectModel(backend: ImageGenBackend, model: String) {
        editSettings { settings ->
            val nextCapability = ImageGenModelCapability.resolve(backend, model)
            settings.withModel(backend, model).copy(
                defaultResolution = nextCapability.clampResolution(settings.defaultResolution),
            )
        }
    }

    /**
     * 选择默认宽高比。
     *
     * @param ratio 宽高比
     * @author Joker.X
     */
    fun selectAspectRatio(ratio: ImageGenAspectRatio) {
        editSettings { settings -> settings.copy(defaultAspectRatio = ratio) }
    }

    /**
     * 选择默认清晰度。
     *
     * @param resolution 清晰度档位
     * @author Joker.X
     */
    fun selectResolution(resolution: ImageGenResolution) {
        editSettings { settings -> settings.copy(defaultResolution = resolution) }
    }

    /**
     * 保存前收敛配置、校验必填项并写入设置与独立凭据。
     * @param snapshot 表单提交快照
     * @return 实际保存的表单基准
     */
    override suspend fun persist(snapshot: ImageGenSettingsDraft): ImageGenSettingsDraft {
        check(uiState.value == ImageGenSettingsUiState.Success)
        val resolved = settingsRepository.resolveRuntimeConfig(
            settingsOverride = snapshot.settings,
            credentialsOverride = snapshot.credentials,
        )
        val normalizedSettings = snapshot.settings.copy(defaultResolution = resolved.effectiveDefaultResolution)
        if (normalizedSettings.enabled) {
            val issue = withContext(Dispatchers.IO) { ImageGenSettingsRepository.validateEndpointUrl(resolved.baseUrl) }
            if (issue != null) throw InvalidImageEndpoint()
            check(resolved.apiKey.isNotBlank() && resolved.model.isNotBlank())
        }
        saveImageGenDraft(
            credentials = snapshot.credentials,
            read = settingsRepository::credentials,
            write = settingsRepository::saveCredentials,
            saveSettings = { settingsState.save(normalizedSettings).getOrThrow() },
        )
        return ImageGenSettingsDraft(normalizedSettings, snapshot.credentials)
    }

    /**
     * 通过一次性提示反馈保存结果。
     * @param result 保存结果
     */
    override fun onResult(result: Result<ImageGenSettingsDraft>) {
        val failure = when (result.exceptionOrNull()) {
            is ImageGenCredentialsUnavailable -> ImplRes.string.imagegen_error_decrypt_failed
            is InvalidImageEndpoint -> ImplRes.string.imagegen_error_endpoint
            else -> ImplRes.string.imagegen_error_save_failed
        }
        showFormFeedback(
            result,
            if (result.getOrNull()?.settings?.enabled == true) ImplRes.string.imagegen_status_saved_enabled
            else ImplRes.string.imagegen_status_saved,
            failure,
        )
    }

    /** 使用当前草稿执行试画，不写入配置。 */
    fun testGenerate() {
        launchFormAction {
            val task = currentCoroutineContext().job
            val snapshot = draft.value
            _feedback.value = ImageGenSettingsFeedback()
            try {
                val record = trialRunner.runTrial(
                    settings = snapshot.settings,
                    credentials = snapshot.credentials,
                    prompt = TEST_PROMPT,
                    savedPrompt = context.getString(ImplRes.string.imagegen_test_saved_prompt),
                    isCancelled = { !task.isActive },
                )
                task.ensureActive()
                _feedback.value = _feedback.value.copy(previewRecord = record)
                AppSnackbar.show(context.getString(ImplRes.string.imagegen_status_test_success, record.width, record.height))
                refreshGallerySummary()
            } catch (_: ImageGenCancelledException) {
                // 页面离开或主动取消时不展示错误。
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: ImageGenException) {
                task.ensureActive()
                AppSnackbar.show(message = error.message)
            } catch (error: Exception) {
                task.ensureActive()
                AppSnackbar.show(context.getString(ImplRes.string.imagegen_error_test_failed, error.javaClass.simpleName))
            }
        }
    }

    /** 恢复保存基准并清理试画预览。 */
    override fun restore() {
        super.restore()
        _feedback.value = ImageGenSettingsFeedback()
    }

    private companion object {
        /** 试画提示词，同时保存为预览图片的标题。 */
        const val TEST_PROMPT = "A cute minimal flat illustration of a happy orange cat wearing a blue scarf, clean white background"
    }
}
