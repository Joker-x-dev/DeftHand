package com.joker.defthand.feature.ai.impl.viewmodel

import android.content.Context
import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.ai.api.datastore.ImageGenAspectRatio
import com.joker.defthand.feature.ai.api.datastore.ImageGenBackend
import com.joker.defthand.feature.ai.api.datastore.ImageGenCredentials
import com.joker.defthand.feature.ai.api.datastore.ImageGenCredentialsUnavailable
import com.joker.defthand.feature.ai.api.datastore.ImageGenSettings
import com.joker.defthand.feature.ai.api.model.imagegen.ImageGenModelCapability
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
import kotlinx.coroutines.Job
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
 * AI 生图设置页 ViewModel。
 *
 * 草稿设置与独立凭据在保存前只存在于内存状态；保存与试画都通过仓库解析带凭据的运行时配置，
 * 页面只读取独立状态流并转发事件。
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
) : BaseViewModel() {

    /** 设置页阶段可变状态源。 */
    private val _uiState = MutableStateFlow<ImageGenSettingsUiState>(ImageGenSettingsUiState.Loading)

    /** 页面阶段。 */
    val uiState: StateFlow<ImageGenSettingsUiState> = _uiState.asStateFlow()

    /** 草稿设置可变状态源。 */
    private val _settings = MutableStateFlow(ImageGenSettings())

    /** 草稿生图设置。 */
    val settings: StateFlow<ImageGenSettings> = _settings.asStateFlow()

    /** 草稿独立凭据可变状态源。 */
    private val _credentials = MutableStateFlow(ImageGenCredentials())

    /** 草稿独立凭据，输出已脱敏。 */
    val credentials: StateFlow<ImageGenCredentials> = _credentials.asStateFlow()

    /** 保存与试画反馈可变状态源。 */
    private val _feedback = MutableStateFlow(ImageGenSettingsFeedback())

    /** 保存与试画反馈。 */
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

    /** 试画取消标记与进行中的任务。 */
    /** 最近一次试画是否收到取消请求。 */
    @Volatile
    private var activeTestCancelled: Boolean = false

    /** 当前进行中的试画任务。 */
    private var activeTestJob: Job? = null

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
                val loadedCredentials = try {
                    settingsRepository.credentials()
                } catch (_: ImageGenCredentialsUnavailable) {
                    _feedback.value = _feedback.value.copy(
                        errorMessage = context.getString(ImplRes.string.imagegen_error_decrypt_failed),
                    )
                    ImageGenCredentials()
                }
                saved to loadedCredentials
            }.onSuccess { (saved, loadedCredentials) ->
                _settings.value = saved
                _credentials.value = loadedCredentials
                _uiState.value = ImageGenSettingsUiState.Success
                refreshGallerySummary()
            }.onFailure {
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
     * 修改草稿设置并清除旧反馈。
     *
     * @param transform 设置变换
     * @author Joker.X
     */
    fun editSettings(transform: (ImageGenSettings) -> ImageGenSettings) {
        _settings.value = transform(_settings.value)
        _feedback.value = _feedback.value.copy(statusMessage = null, errorMessage = null)
    }

    /**
     * 修改指定渠道的独立 API Key。
     *
     * @param backend 生图渠道
     * @param value 密钥文本
     * @author Joker.X
     */
    fun editApiKey(backend: ImageGenBackend, value: String) {
        _credentials.value = _credentials.value.withValue(backend, value)
        _feedback.value = _feedback.value.copy(statusMessage = null, errorMessage = null)
    }

    /**
     * 切换关联服务商；切换回关联模式时清空该渠道的独立 Key。
     *
     * @param backend 生图渠道
     * @param providerId 关联标识，空字符串为自动匹配，或独立配置标识
     * @author Joker.X
     */
    fun selectLinkedProvider(backend: ImageGenBackend, providerId: String) {
        if (providerId != ImageGenSettings.STANDALONE_LINK_ID) {
            _credentials.value = _credentials.value.clear(backend)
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
    fun selectResolution(resolution: com.joker.defthand.feature.ai.api.datastore.ImageGenResolution) {
        editSettings { settings -> settings.copy(defaultResolution = resolution) }
    }

    /** 校验并保存草稿设置与独立凭据。 */
    fun save() {
        if (_feedback.value.saving) return
        val draftSettings = _settings.value
        val draftCredentials = _credentials.value
        viewModelScope.launch {
            _feedback.value = _feedback.value.copy(saving = true, statusMessage = null, errorMessage = null)
            val previousCredentials = runCatching { settingsRepository.credentials() }.getOrNull()
            try {
                val resolved = settingsRepository.resolveRuntimeConfig(
                    settingsOverride = draftSettings,
                    credentialsOverride = draftCredentials,
                )
                val normalizedSettings = draftSettings.copy(defaultResolution = resolved.effectiveDefaultResolution)
                if (draftSettings.enabled) {
                    val validation = validate(resolved)
                    if (validation != null) {
                        _feedback.value = _feedback.value.copy(errorMessage = validation)
                        return@launch
                    }
                }
                settingsRepository.saveCredentials(draftCredentials).getOrThrow()
                runCatching { settingsState.save(normalizedSettings).getOrThrow() }.onFailure {
                    // 设置写入失败时还原独立凭据，避免页面草稿与持久化配置不一致。
                    if (previousCredentials != null) settingsRepository.saveCredentials(previousCredentials)
                    throw it
                }
                _settings.value = normalizedSettings
                _feedback.value = _feedback.value.copy(
                    statusMessage = context.getString(
                        if (normalizedSettings.enabled) ImplRes.string.imagegen_status_saved_enabled
                        else ImplRes.string.imagegen_status_saved,
                    ),
                )
            } catch (throwable: Throwable) {
                _feedback.value = _feedback.value.copy(
                    errorMessage = throwable.message ?: context.getString(ImplRes.string.imagegen_error_save_failed),
                )
            } finally {
                _feedback.value = _feedback.value.copy(saving = false)
            }
        }
    }

    /** 取消进行中的试画请求并恢复空闲状态。 */
    fun cancelTest() {
        activeTestCancelled = true
        activeTestJob?.cancel()
        activeTestJob = null
        _feedback.value = _feedback.value.copy(testing = false)
    }

    /** 使用当前草稿配置试画一张并保存到本地图库。 */
    fun testGenerate() {
        if (_feedback.value.testing) return
        val draftSettings = _settings.value
        val draftCredentials = _credentials.value
        activeTestCancelled = false
        activeTestJob = viewModelScope.launch {
            _feedback.value = _feedback.value.copy(
                testing = true,
                statusMessage = null,
                errorMessage = null,
                previewRecord = null,
            )
            try {
                val record = trialRunner.runTrial(
                    settings = draftSettings,
                    credentials = draftCredentials,
                    prompt = TEST_PROMPT,
                    savedPrompt = context.getString(ImplRes.string.imagegen_test_saved_prompt),
                    isCancelled = { activeTestCancelled },
                )
                _feedback.value = _feedback.value.copy(
                    previewRecord = record,
                    statusMessage = context.getString(ImplRes.string.imagegen_status_test_success, record.width, record.height),
                )
                refreshGallerySummary()
            } catch (_: ImageGenCancelledException) {
                // 页面离开或主动取消时不展示错误。
            } catch (_: CancellationException) {
                // 协程取消按主动取消处理。
            } catch (error: ImageGenException) {
                _feedback.value = _feedback.value.copy(errorMessage = error.message)
            } catch (throwable: Throwable) {
                if (!activeTestCancelled) {
                    _feedback.value = _feedback.value.copy(
                        errorMessage = context.getString(ImplRes.string.imagegen_error_test_failed, throwable.javaClass.simpleName),
                    )
                }
            } finally {
                _feedback.value = _feedback.value.copy(testing = false)
            }
        }
    }

    /**
     * 校验即将生效的运行时配置。
     *
     * @param resolved 解析后的运行时配置
     * @return 首个校验失败的提示文案，通过时为 null
     * @author Joker.X
     */
    private fun validate(resolved: com.joker.defthand.feature.ai.api.model.imagegen.ImageGenRuntimeConfig): String? = when {
        resolved.apiKey.isBlank() -> context.getString(ImplRes.string.imagegen_error_enable_requires_api_key)
        resolved.model.isBlank() -> context.getString(ImplRes.string.imagegen_error_model_id_empty)
        else -> ImageGenSettingsRepository.validateEndpointUrl(resolved.baseUrl)
    }

    /** 清理页面时终止试画任务，避免离开页面后继续消耗额度。 */
    override fun onCleared() {
        activeTestCancelled = true
        activeTestJob?.cancel()
        super.onCleared()
    }

    private companion object {
        /** 试画提示词，同时保存为预览图片的标题。 */
        const val TEST_PROMPT = "A cute minimal flat illustration of a happy orange cat wearing a blue scarf, clean white background"
    }
}