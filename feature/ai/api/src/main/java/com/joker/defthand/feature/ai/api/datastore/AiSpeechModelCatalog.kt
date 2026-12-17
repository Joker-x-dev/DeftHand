package com.joker.defthand.feature.ai.api.datastore

/**
 * 语音识别模型能力。
 *
 * @param streaming 是否由服务端流式断句
 * @param supportsModelSelection 是否允许选择模型
 * @param usesResourceId 模型字段是否为资源标识
 * @param supportsSubModel 是否支持独立子模型标识
 * @param requiresOss 是否依赖 OSS 临时存储
 * @param supportsQwenLanguage 是否使用千问识别语言字段
 * @param supportsMimoLanguage 是否使用 MiMo 识别语言字段
 * @param supportsOpenAiLanguage 是否使用 OpenAI 兼容识别语言字段
 * @param supportsPauseAutoSend 是否支持停顿后自动发送
 * @author Joker.X
 */
data class AiAsrCapabilities(
    val streaming: Boolean,
    val supportsModelSelection: Boolean,
    val usesResourceId: Boolean = false,
    val supportsSubModel: Boolean = false,
    val requiresOss: Boolean = false,
    val supportsQwenLanguage: Boolean = false,
    val supportsMimoLanguage: Boolean = false,
    val supportsOpenAiLanguage: Boolean = false,
    val supportsPauseAutoSend: Boolean = streaming,
)

/**
 * 识别模型预设。
 *
 * @param id 主模型标识或资源标识
 * @param provider 所属识别服务商
 * @param name 可读名称
 * @param summary 特点说明
 * @param subModelId 预设推荐的子模型标识
 * @author Joker.X
 */
data class AiAsrModelPreset(
    val id: String,
    val provider: AiAsrProvider,
    val name: String,
    val summary: String? = null,
    val subModelId: String? = null,
)

/**
 * 识别模型解析结果。
 *
 * @param provider 当前识别服务商
 * @param preset 命中的预设，未命中时为 null
 * @param modelId 实际发起请求使用的模型标识或资源标识
 * @param subModelId 实际子模型标识
 * @param capabilities 能力声明
 * @author Joker.X
 */
data class AiResolvedAsrModel(
    val provider: AiAsrProvider,
    val preset: AiAsrModelPreset?,
    val modelId: String,
    val subModelId: String?,
    val capabilities: AiAsrCapabilities,
)

/**
 * 语音播报模型能力。
 *
 * @param supportsModelSelection 是否需要展示模型选择
 * @param supportsSessionStream 是否支持整篇会话流式合成
 * @param usesResourceId 模型字段是否为资源标识
 * @param supportsSubModel 是否支持独立子模型标识
 * @param supportsStreamModelOverride 是否支持流式模型覆写
 * @param supportsStyle 是否支持朗读风格
 * @param supportsSpeed 是否支持语速参数
 * @param supportsFilterMarkdown 是否支持过滤 Markdown
 * @param supportsAccountVoices 是否支持在线拉取账号音色
 * @author Joker.X
 */
data class AiTtsCapabilities(
    val supportsModelSelection: Boolean,
    val supportsSessionStream: Boolean,
    val usesResourceId: Boolean = false,
    val supportsSubModel: Boolean = false,
    val supportsStreamModelOverride: Boolean = false,
    val supportsStyle: Boolean = false,
    val supportsSpeed: Boolean = false,
    val supportsFilterMarkdown: Boolean = false,
    val supportsAccountVoices: Boolean = false,
)

/**
 * 播报模型预设。
 *
 * @param id 主模型标识或资源标识
 * @param provider 所属播报服务商
 * @param name 可读名称
 * @param summary 特点说明
 * @param streamModelId 预设配对的实时模型标识
 * @param subModelId 预设推荐的子模型标识
 * @param voiceGroup 关联音色分组
 * @param capabilities 能力声明
 * @author Joker.X
 */
data class AiTtsModelPreset(
    val id: String,
    val provider: AiTtsProvider,
    val name: String,
    val summary: String? = null,
    val streamModelId: String? = null,
    val subModelId: String? = null,
    val voiceGroup: String,
    val capabilities: AiTtsCapabilities,
)

/**
 * 播报模型解析结果。
 *
 * @param provider 当前播报服务商
 * @param preset 命中的预设，未命中时为 null
 * @param modelId 实际发起请求使用的模型标识或资源标识
 * @param streamModelId 实际流式模型标识，无流式能力时为 null
 * @param subModelId 实际子模型标识
 * @param voiceGroup 关联音色分组
 * @param capabilities 能力声明
 * @author Joker.X
 */
data class AiResolvedTtsModel(
    val provider: AiTtsProvider,
    val preset: AiTtsModelPreset?,
    val modelId: String,
    val streamModelId: String?,
    val subModelId: String?,
    val voiceGroup: String,
    val capabilities: AiTtsCapabilities,
)

/**
 * 语音识别与播报的统一模型目录和能力事实源。
 *
 * 协议由识别与播报服务商枚举闭合维护，模型与资源标识按开放字符串配置；
 * 内置预设只提供推荐值、能力元数据与兼容音色分组，不限制用户填写新发布的同协议模型。
 * 表单显隐、保存校验与请求构造都以本目录的解析结果为准。
 *
 * @author Joker.X
 */
object AiSpeechModelCatalog {

    /** 千问实时识别默认模型。 */
    const val DEFAULT_QWEN_ASR_REALTIME_MODEL = "qwen3-asr-flash-realtime"

    /** 千问短音频识别默认模型。 */
    const val DEFAULT_QWEN_ASR_FLASH_MODEL = "qwen3-asr-flash"

    /** 千问文件转写默认模型。 */
    const val DEFAULT_QWEN_ASR_FILE_MODEL = "qwen3-asr-flash-filetrans"

    /** 豆包识别按时长计费资源标识。 */
    const val DEFAULT_DOUBAO_ASR_RESOURCE_ID = "volc.seedasr.sauc.duration"

    /** 豆包识别按并发计费资源标识。 */
    const val DOUBAO_ASR_CONCURRENT_RESOURCE_ID = "volc.seedasr.sauc.concurrent"

    /** 豆包识别默认子模型名。 */
    const val DEFAULT_DOUBAO_ASR_MODEL_NAME = "bigmodel"

    /** 千问播报默认模型。 */
    const val DEFAULT_QWEN_TTS_MODEL = "qwen3-tts-flash"

    /** 千问播报默认流式模型。 */
    const val DEFAULT_QWEN_TTS_STREAM_MODEL = "qwen3-tts-flash-realtime"

    /** 千问可指令播报模型。 */
    const val QWEN_TTS_INSTRUCT_MODEL = "qwen3-tts-instruct-flash"

    /** 千问可指令播报流式模型。 */
    const val QWEN_TTS_INSTRUCT_STREAM_MODEL = "qwen3-tts-instruct-flash-realtime"

    /** 豆包 2.0 播报资源标识。 */
    const val DEFAULT_DOUBAO_TTS_RESOURCE_ID = "seed-tts-2.0"

    /** 豆包 3.0 播报资源标识。 */
    const val DOUBAO_TTS_3_RESOURCE_ID = "seed-tts-3.0"

    /** 豆包声音复刻 2.0 资源标识。 */
    const val DOUBAO_TTS_ICL_2_RESOURCE_ID = "seed-icl-2.0"

    /** 各识别服务商的模型预设。 */
    private val asrPresetsByProvider: Map<AiAsrProvider, List<AiAsrModelPreset>> = mapOf(
        AiAsrProvider.SYSTEM to emptyList(),
        AiAsrProvider.QWEN_REALTIME to listOf(
            AiAsrModelPreset(
                id = DEFAULT_QWEN_ASR_REALTIME_MODEL,
                provider = AiAsrProvider.QWEN_REALTIME,
                name = "Qwen3 ASR Flash Realtime",
                summary = "WebSocket 实时流式",
            ),
        ),
        AiAsrProvider.QWEN_FLASH to listOf(
            AiAsrModelPreset(
                id = DEFAULT_QWEN_ASR_FLASH_MODEL,
                provider = AiAsrProvider.QWEN_FLASH,
                name = "Qwen3 ASR Flash",
                summary = "HTTP 短音频同步",
            ),
        ),
        AiAsrProvider.QWEN_FILE to listOf(
            AiAsrModelPreset(
                id = DEFAULT_QWEN_ASR_FILE_MODEL,
                provider = AiAsrProvider.QWEN_FILE,
                name = "Qwen3 ASR Flash Filetrans",
                summary = "OSS 异步文件转写",
            ),
        ),
        AiAsrProvider.DOUBAO to listOf(
            AiAsrModelPreset(
                id = DEFAULT_DOUBAO_ASR_RESOURCE_ID,
                provider = AiAsrProvider.DOUBAO,
                name = "流式识别 2.0 · 按时长计费",
                summary = "volc.seedasr.sauc.duration · 按时长计费",
                subModelId = DEFAULT_DOUBAO_ASR_MODEL_NAME,
            ),
            AiAsrModelPreset(
                id = DOUBAO_ASR_CONCURRENT_RESOURCE_ID,
                provider = AiAsrProvider.DOUBAO,
                name = "流式识别 2.0 · 按并发计费",
                summary = "volc.seedasr.sauc.concurrent · 按并发计费",
                subModelId = DEFAULT_DOUBAO_ASR_MODEL_NAME,
            ),
        ),
        AiAsrProvider.MIMO to listOf(
            AiAsrModelPreset(
                id = AiSpeechDefaults.MIMO_ASR_MODEL,
                provider = AiAsrProvider.MIMO,
                name = "MiMo V2.5 ASR",
            ),
        ),
        AiAsrProvider.DEEPSEEK to emptyList(),
        AiAsrProvider.OPENAI_COMPATIBLE to listOf(
            AiAsrModelPreset(
                id = AiSpeechDefaults.OPENAI_ASR_MODEL,
                provider = AiAsrProvider.OPENAI_COMPATIBLE,
                name = "GPT Transcribe",
                summary = "推荐 · 识别准确率更高",
            ),
            AiAsrModelPreset(
                id = "gpt-4o-mini-transcribe",
                provider = AiAsrProvider.OPENAI_COMPATIBLE,
                name = "GPT-4o Mini Transcribe",
                summary = "更低延迟",
            ),
            AiAsrModelPreset(
                id = "whisper-1",
                provider = AiAsrProvider.OPENAI_COMPATIBLE,
                name = "Whisper 1",
                summary = "第三方网关兼容性佳",
            ),
        ),
    )

    /** 各播报服务商的模型预设。 */
    private val ttsPresetsByProvider: Map<AiTtsProvider, List<AiTtsModelPreset>> = mapOf(
        AiTtsProvider.NONE to emptyList(),
        AiTtsProvider.SYSTEM to emptyList(),
        AiTtsProvider.QWEN to listOf(
            AiTtsModelPreset(
                id = DEFAULT_QWEN_TTS_MODEL,
                provider = AiTtsProvider.QWEN,
                name = "Qwen3 TTS Flash",
                summary = "支持实时会话与 HTTP 合成",
                streamModelId = DEFAULT_QWEN_TTS_STREAM_MODEL,
                voiceGroup = AiSpeechVoiceCatalog.GROUP_QWEN,
                capabilities = AiTtsCapabilities(
                    supportsModelSelection = true,
                    supportsSessionStream = true,
                    supportsStreamModelOverride = true,
                ),
            ),
            AiTtsModelPreset(
                id = QWEN_TTS_INSTRUCT_MODEL,
                provider = AiTtsProvider.QWEN,
                name = "Qwen3 TTS Instruct Flash",
                summary = "支持自然语言风格控制",
                streamModelId = QWEN_TTS_INSTRUCT_STREAM_MODEL,
                voiceGroup = AiSpeechVoiceCatalog.GROUP_QWEN,
                capabilities = AiTtsCapabilities(
                    supportsModelSelection = true,
                    supportsSessionStream = true,
                    supportsStreamModelOverride = true,
                ),
            ),
        ),
        AiTtsProvider.DOUBAO to listOf(
            AiTtsModelPreset(
                id = DEFAULT_DOUBAO_TTS_RESOURCE_ID,
                provider = AiTtsProvider.DOUBAO,
                name = "豆包语音合成 2.0",
                summary = "seed-tts-2.0 · 适配 2.0 音色",
                voiceGroup = AiSpeechVoiceCatalog.GROUP_DOUBAO_V2,
                capabilities = AiTtsCapabilities(
                    supportsModelSelection = true,
                    supportsSessionStream = true,
                    usesResourceId = true,
                    supportsSubModel = true,
                ),
            ),
            AiTtsModelPreset(
                id = DOUBAO_TTS_3_RESOURCE_ID,
                provider = AiTtsProvider.DOUBAO,
                name = "豆包语音合成 3.0",
                summary = "seed-tts-3.0 · 适配 3.0 多语种音色",
                voiceGroup = AiSpeechVoiceCatalog.GROUP_DOUBAO_V3,
                capabilities = AiTtsCapabilities(
                    supportsModelSelection = true,
                    supportsSessionStream = true,
                    usesResourceId = true,
                    supportsSubModel = true,
                ),
            ),
            AiTtsModelPreset(
                id = DOUBAO_TTS_ICL_2_RESOURCE_ID,
                provider = AiTtsProvider.DOUBAO,
                name = "豆包声音复刻 2.0",
                summary = "seed-icl-2.0 · 使用账号复刻音色 ID",
                voiceGroup = AiSpeechVoiceCatalog.GROUP_DOUBAO_ICL,
                capabilities = AiTtsCapabilities(
                    supportsModelSelection = true,
                    supportsSessionStream = true,
                    usesResourceId = true,
                    supportsSubModel = true,
                ),
            ),
        ),
        AiTtsProvider.GEMINI to listOf(
            AiTtsModelPreset(
                id = AiSpeechDefaults.GEMINI_TTS_MODEL,
                provider = AiTtsProvider.GEMINI,
                name = "Gemini 3.8 Flash · 品质优先",
                voiceGroup = AiSpeechVoiceCatalog.GROUP_GEMINI,
                capabilities = AiTtsCapabilities(
                    supportsModelSelection = true,
                    supportsSessionStream = false,
                    supportsStyle = true,
                    supportsAccountVoices = true,
                ),
            ),
            AiTtsModelPreset(
                id = AiSpeechDefaults.GEMINI_TTS_MODEL_LITE,
                provider = AiTtsProvider.GEMINI,
                name = "Gemini 3.8 Flash-Lite · 更低延迟",
                voiceGroup = AiSpeechVoiceCatalog.GROUP_GEMINI,
                capabilities = AiTtsCapabilities(
                    supportsModelSelection = true,
                    supportsSessionStream = false,
                    supportsStyle = true,
                    supportsAccountVoices = true,
                ),
            ),
        ),
        AiTtsProvider.MINIMAX to listOf(
            AiTtsModelPreset(
                id = AiSpeechDefaults.MINIMAX_TTS_MODEL,
                provider = AiTtsProvider.MINIMAX,
                name = "Speech 2.8 Turbo · 低延迟",
                voiceGroup = AiSpeechVoiceCatalog.GROUP_MINIMAX,
                capabilities = AiTtsCapabilities(
                    supportsModelSelection = true,
                    supportsSessionStream = false,
                    supportsSpeed = true,
                    supportsAccountVoices = true,
                ),
            ),
            AiTtsModelPreset(
                id = AiSpeechDefaults.MINIMAX_TTS_MODEL_HD,
                provider = AiTtsProvider.MINIMAX,
                name = "Speech 2.8 HD · 高保真",
                voiceGroup = AiSpeechVoiceCatalog.GROUP_MINIMAX,
                capabilities = AiTtsCapabilities(
                    supportsModelSelection = true,
                    supportsSessionStream = false,
                    supportsSpeed = true,
                    supportsAccountVoices = true,
                ),
            ),
            AiTtsModelPreset(
                id = "speech-2.6-turbo",
                provider = AiTtsProvider.MINIMAX,
                name = "Speech 2.6 Turbo · 响应更快",
                voiceGroup = AiSpeechVoiceCatalog.GROUP_MINIMAX,
                capabilities = AiTtsCapabilities(
                    supportsModelSelection = true,
                    supportsSessionStream = false,
                    supportsSpeed = true,
                    supportsAccountVoices = true,
                ),
            ),
            AiTtsModelPreset(
                id = "speech-2.6-hd",
                provider = AiTtsProvider.MINIMAX,
                name = "Speech 2.6 HD · 品质优先",
                voiceGroup = AiSpeechVoiceCatalog.GROUP_MINIMAX,
                capabilities = AiTtsCapabilities(
                    supportsModelSelection = true,
                    supportsSessionStream = false,
                    supportsSpeed = true,
                    supportsAccountVoices = true,
                ),
            ),
        ),
        AiTtsProvider.MIMO to listOf(
            AiTtsModelPreset(
                id = AiSpeechDefaults.MIMO_TTS_MODEL,
                provider = AiTtsProvider.MIMO,
                name = "MiMo V2.5 TTS",
                voiceGroup = AiSpeechVoiceCatalog.GROUP_MIMO,
                capabilities = AiTtsCapabilities(
                    supportsModelSelection = true,
                    supportsSessionStream = false,
                    supportsStyle = true,
                ),
            ),
        ),
        AiTtsProvider.DEEPSEEK to emptyList(),
        AiTtsProvider.OPENAI_COMPATIBLE to listOf(
            AiTtsModelPreset(
                id = AiSpeechDefaults.OPENAI_TTS_MODEL,
                provider = AiTtsProvider.OPENAI_COMPATIBLE,
                name = "GPT-4o Mini TTS",
                summary = "支持自然语言风格控制",
                voiceGroup = AiSpeechVoiceCatalog.GROUP_OPENAI,
                capabilities = AiTtsCapabilities(
                    supportsModelSelection = true,
                    supportsSessionStream = false,
                    supportsStyle = true,
                    supportsSpeed = true,
                ),
            ),
            AiTtsModelPreset(
                id = "tts-1",
                provider = AiTtsProvider.OPENAI_COMPATIBLE,
                name = "TTS-1",
                summary = "更低延迟",
                voiceGroup = AiSpeechVoiceCatalog.GROUP_OPENAI,
                capabilities = AiTtsCapabilities(
                    supportsModelSelection = true,
                    supportsSessionStream = false,
                    supportsSpeed = true,
                ),
            ),
            AiTtsModelPreset(
                id = "tts-1-hd",
                provider = AiTtsProvider.OPENAI_COMPATIBLE,
                name = "TTS-1 HD",
                summary = "更高音质",
                voiceGroup = AiSpeechVoiceCatalog.GROUP_OPENAI,
                capabilities = AiTtsCapabilities(
                    supportsModelSelection = true,
                    supportsSessionStream = false,
                    supportsSpeed = true,
                ),
            ),
        ),
    )

    /**
     * 读取指定识别服务商的模型预设。
     *
     * @param provider 识别服务商
     * @return 模型预设列表
     * @author Joker.X
     */
    fun asrPresets(provider: AiAsrProvider): List<AiAsrModelPreset> = asrPresetsByProvider[provider].orEmpty()

    /**
     * 读取指定播报服务商的模型预设。
     *
     * @param provider 播报服务商
     * @return 模型预设列表
     * @author Joker.X
     */
    fun ttsPresets(provider: AiTtsProvider): List<AiTtsModelPreset> = ttsPresetsByProvider[provider].orEmpty()

    /**
     * 读取识别服务商的固定能力。
     *
     * @param provider 识别服务商
     * @return 能力声明
     * @author Joker.X
     */
    fun asrCapabilities(provider: AiAsrProvider): AiAsrCapabilities = when (provider) {
        AiAsrProvider.SYSTEM -> AiAsrCapabilities(
            streaming = false,
            supportsModelSelection = false,
            supportsPauseAutoSend = true,
        )
        AiAsrProvider.QWEN_REALTIME -> AiAsrCapabilities(
            streaming = true,
            supportsModelSelection = true,
            supportsQwenLanguage = true,
        )
        AiAsrProvider.QWEN_FLASH -> AiAsrCapabilities(
            streaming = false,
            supportsModelSelection = true,
            supportsQwenLanguage = true,
        )
        AiAsrProvider.QWEN_FILE -> AiAsrCapabilities(
            streaming = false,
            supportsModelSelection = true,
            requiresOss = true,
            supportsQwenLanguage = true,
        )
        AiAsrProvider.DOUBAO -> AiAsrCapabilities(
            streaming = true,
            supportsModelSelection = true,
            usesResourceId = true,
            supportsSubModel = true,
        )
        AiAsrProvider.MIMO -> AiAsrCapabilities(
            streaming = false,
            supportsModelSelection = true,
            supportsMimoLanguage = true,
        )
        AiAsrProvider.DEEPSEEK -> AiAsrCapabilities(
            streaming = false,
            supportsModelSelection = false,
        )
        AiAsrProvider.OPENAI_COMPATIBLE -> AiAsrCapabilities(
            streaming = false,
            supportsModelSelection = true,
            supportsOpenAiLanguage = true,
        )
    }

    /**
     * 规范化 Gemini 播报模型标识，兼容旧版枚举名。
     *
     * @param value 已保存的模型标识
     * @return 模型标识
     * @author Joker.X
     */
    fun normalizeGeminiModelId(value: String): String = AiSpeechSettings.normalizeAiModelId(
        value,
        AiSpeechDefaults.GEMINI_TTS_MODEL,
        mapOf(
            "FLASH" to AiSpeechDefaults.GEMINI_TTS_MODEL,
            "FLASH_LITE" to AiSpeechDefaults.GEMINI_TTS_MODEL_LITE,
        ),
    )

    /**
     * 规范化 MiniMax 播报模型标识，兼容旧版枚举名。
     *
     * @param value 已保存的模型标识
     * @return 模型标识
     * @author Joker.X
     */
    fun normalizeMiniMaxModelId(value: String): String = AiSpeechSettings.normalizeAiModelId(
        value,
        AiSpeechDefaults.MINIMAX_TTS_MODEL,
        mapOf(
            "TURBO" to AiSpeechDefaults.MINIMAX_TTS_MODEL,
            "HD" to AiSpeechDefaults.MINIMAX_TTS_MODEL_HD,
        ),
    )

    /**
     * 解析当前识别配置实际使用的模型与能力。
     *
     * @param settings 语音设置
     * @return 识别模型解析结果
     * @author Joker.X
     */
    fun resolveAsr(settings: AiSpeechSettings): AiResolvedAsrModel {
        val capabilities = asrCapabilities(settings.asrProvider)
        val presets = asrPresets(settings.asrProvider)
        return when (settings.asrProvider) {
            AiAsrProvider.QWEN_REALTIME -> {
                val id = settings.qwenAsr.model.trim().ifEmpty { DEFAULT_QWEN_ASR_REALTIME_MODEL }
                AiResolvedAsrModel(settings.asrProvider, presets.firstOrNull { it.id == id }, id, null, capabilities)
            }
            AiAsrProvider.QWEN_FLASH -> {
                val id = settings.qwenAsr.flashModel.trim().ifEmpty { DEFAULT_QWEN_ASR_FLASH_MODEL }
                AiResolvedAsrModel(settings.asrProvider, presets.firstOrNull { it.id == id }, id, null, capabilities)
            }
            AiAsrProvider.QWEN_FILE -> {
                val id = settings.qwenAsr.fileModel.trim().ifEmpty { DEFAULT_QWEN_ASR_FILE_MODEL }
                AiResolvedAsrModel(settings.asrProvider, presets.firstOrNull { it.id == id }, id, null, capabilities)
            }
            AiAsrProvider.DOUBAO -> {
                val id = settings.doubaoAsr.resourceId.trim().ifEmpty { DEFAULT_DOUBAO_ASR_RESOURCE_ID }
                val sub = settings.doubaoAsr.model.trim().ifEmpty { DEFAULT_DOUBAO_ASR_MODEL_NAME }
                AiResolvedAsrModel(settings.asrProvider, presets.firstOrNull { it.id == id }, id, sub, capabilities)
            }
            AiAsrProvider.MIMO -> {
                val id = settings.mimoAsr.model.trim()
                AiResolvedAsrModel(settings.asrProvider, presets.firstOrNull { it.id == id }, id, null, capabilities)
            }
            AiAsrProvider.DEEPSEEK -> AiResolvedAsrModel(settings.asrProvider, null, "", null, capabilities)
            AiAsrProvider.OPENAI_COMPATIBLE -> {
                val id = settings.openaiAsr.model.trim()
                AiResolvedAsrModel(settings.asrProvider, presets.firstOrNull { it.id == id }, id, null, capabilities)
            }
            AiAsrProvider.SYSTEM -> AiResolvedAsrModel(settings.asrProvider, null, "", null, capabilities)
        }
    }

    /**
     * 解析当前播报配置实际使用的模型与能力。
     *
     * @param settings 语音设置
     * @return 播报模型解析结果
     * @author Joker.X
     */
    fun resolveTts(settings: AiSpeechSettings): AiResolvedTtsModel {
        val presets = ttsPresets(settings.ttsProvider)
        return when (settings.ttsProvider) {
            AiTtsProvider.NONE, AiTtsProvider.SYSTEM -> AiResolvedTtsModel(
                provider = settings.ttsProvider,
                preset = null,
                modelId = "",
                streamModelId = null,
                subModelId = null,
                voiceGroup = "",
                capabilities = AiTtsCapabilities(
                    supportsModelSelection = false,
                    supportsSessionStream = false,
                ),
            )
            AiTtsProvider.QWEN -> {
                val id = settings.qwen.model.trim().ifEmpty { DEFAULT_QWEN_TTS_MODEL }
                val preset = presets.firstOrNull { it.id == id }
                val explicitStream = settings.qwen.streamModel.trim()
                // 自定义非实时模型不回落旧版实时模型，避免使用与主模型不匹配的流式模型。
                val streamModel = when {
                    explicitStream.isNotEmpty() -> explicitStream
                    preset != null -> preset.streamModelId
                    id.endsWith("-realtime", ignoreCase = true) -> id
                    else -> null
                }
                val caps = AiTtsCapabilities(
                    supportsModelSelection = true,
                    supportsSessionStream = !streamModel.isNullOrBlank(),
                    supportsStreamModelOverride = true,
                )
                AiResolvedTtsModel(
                    provider = AiTtsProvider.QWEN,
                    preset = preset,
                    modelId = id,
                    streamModelId = streamModel,
                    subModelId = null,
                    voiceGroup = preset?.voiceGroup ?: AiSpeechVoiceCatalog.GROUP_QWEN,
                    capabilities = caps,
                )
            }
            AiTtsProvider.DOUBAO -> {
                val id = settings.doubao.resourceId.trim().ifEmpty { DEFAULT_DOUBAO_TTS_RESOURCE_ID }
                val preset = presets.firstOrNull { it.id == id }
                val sub = settings.doubao.model.trim().ifEmpty { null }
                val voiceGroup = preset?.voiceGroup ?: inferDoubaoVoiceGroup(id)
                val caps = preset?.capabilities ?: AiTtsCapabilities(
                    supportsModelSelection = true,
                    supportsSessionStream = true,
                    usesResourceId = true,
                    supportsSubModel = true,
                )
                AiResolvedTtsModel(
                    provider = AiTtsProvider.DOUBAO,
                    preset = preset,
                    modelId = id,
                    streamModelId = null,
                    subModelId = sub,
                    voiceGroup = voiceGroup,
                    capabilities = caps,
                )
            }
            AiTtsProvider.GEMINI -> {
                val id = normalizeGeminiModelId(settings.gemini.model)
                val preset = presets.firstOrNull { it.id == id }
                AiResolvedTtsModel(
                    provider = AiTtsProvider.GEMINI,
                    preset = preset,
                    modelId = id,
                    streamModelId = null,
                    subModelId = null,
                    voiceGroup = AiSpeechVoiceCatalog.GROUP_GEMINI,
                    capabilities = preset?.capabilities ?: AiTtsCapabilities(
                        supportsModelSelection = true,
                        supportsSessionStream = false,
                        supportsStyle = true,
                        supportsAccountVoices = true,
                    ),
                )
            }
            AiTtsProvider.MINIMAX -> {
                val id = normalizeMiniMaxModelId(settings.minimax.model)
                val preset = presets.firstOrNull { it.id == id }
                AiResolvedTtsModel(
                    provider = AiTtsProvider.MINIMAX,
                    preset = preset,
                    modelId = id,
                    streamModelId = null,
                    subModelId = null,
                    voiceGroup = AiSpeechVoiceCatalog.GROUP_MINIMAX,
                    capabilities = preset?.capabilities ?: AiTtsCapabilities(
                        supportsModelSelection = true,
                        supportsSessionStream = false,
                        supportsSpeed = true,
                        supportsAccountVoices = true,
                    ),
                )
            }
            AiTtsProvider.MIMO -> {
                val id = settings.mimoTts.model.trim()
                val preset = presets.firstOrNull { it.id == id }
                AiResolvedTtsModel(
                    provider = AiTtsProvider.MIMO,
                    preset = preset,
                    modelId = id,
                    streamModelId = null,
                    subModelId = null,
                    voiceGroup = AiSpeechVoiceCatalog.GROUP_MIMO,
                    capabilities = preset?.capabilities ?: AiTtsCapabilities(
                        supportsModelSelection = true,
                        supportsSessionStream = false,
                        supportsStyle = true,
                    ),
                )
            }
            AiTtsProvider.DEEPSEEK -> AiResolvedTtsModel(
                provider = AiTtsProvider.DEEPSEEK,
                preset = null,
                modelId = "",
                streamModelId = null,
                subModelId = null,
                voiceGroup = AiSpeechVoiceCatalog.GROUP_DEEPSEEK,
                capabilities = AiTtsCapabilities(
                    supportsModelSelection = false,
                    supportsSessionStream = true,
                    supportsFilterMarkdown = true,
                ),
            )
            AiTtsProvider.OPENAI_COMPATIBLE -> {
                val id = settings.openaiTts.model.trim()
                val preset = presets.firstOrNull { it.id == id }
                AiResolvedTtsModel(
                    provider = AiTtsProvider.OPENAI_COMPATIBLE,
                    preset = preset,
                    modelId = id,
                    streamModelId = null,
                    subModelId = null,
                    voiceGroup = AiSpeechVoiceCatalog.GROUP_OPENAI,
                    capabilities = preset?.capabilities ?: AiTtsCapabilities(
                        supportsModelSelection = true,
                        supportsSessionStream = false,
                        supportsStyle = true,
                        supportsSpeed = true,
                    ),
                )
            }
        }
    }

    /**
     * 写入当前识别服务商的主模型选择。
     *
     * @param settings 语音设置
     * @param modelId 模型标识或资源标识
     * @param subModelId 子模型标识，null 表示保留原值
     * @return 更新后的设置
     * @author Joker.X
     */
    fun applyAsrModel(
        settings: AiSpeechSettings,
        modelId: String,
        subModelId: String? = null,
    ): AiSpeechSettings {
        val trimmed = modelId.trim()
        return when (settings.asrProvider) {
            AiAsrProvider.QWEN_REALTIME -> settings.copy(qwenAsr = settings.qwenAsr.copy(model = trimmed))
            AiAsrProvider.QWEN_FLASH -> settings.copy(qwenAsr = settings.qwenAsr.copy(flashModel = trimmed))
            AiAsrProvider.QWEN_FILE -> settings.copy(qwenAsr = settings.qwenAsr.copy(fileModel = trimmed))
            AiAsrProvider.DOUBAO -> settings.copy(
                doubaoAsr = settings.doubaoAsr.copy(
                    resourceId = trimmed,
                    model = subModelId?.trim() ?: settings.doubaoAsr.model,
                ),
            )
            AiAsrProvider.MIMO -> settings.copy(mimoAsr = settings.mimoAsr.copy(model = trimmed))
            AiAsrProvider.DEEPSEEK, AiAsrProvider.SYSTEM -> settings
            AiAsrProvider.OPENAI_COMPATIBLE -> settings.copy(openaiAsr = settings.openaiAsr.copy(model = trimmed))
        }
    }

    /**
     * 写入当前播报服务商的模型选择。
     *
     * 新模型切换音色分组时自动迁移旧分组的内置预置音色，完整保留用户的自定义音色标识。
     *
     * @param settings 语音设置
     * @param modelId 模型标识或资源标识
     * @param streamModelId 流式模型标识，null 表示保留原值，空字符串表示清空覆写
     * @param subModelId 子模型标识，null 表示保留原值，空字符串表示清空覆写
     * @return 更新后的设置
     * @author Joker.X
     */
    fun applyTtsModel(
        settings: AiSpeechSettings,
        modelId: String,
        streamModelId: String? = null,
        subModelId: String? = null,
    ): AiSpeechSettings {
        val before = resolveTts(settings)
        val trimmed = modelId.trim()
        val updated = when (settings.ttsProvider) {
            AiTtsProvider.NONE, AiTtsProvider.SYSTEM, AiTtsProvider.DEEPSEEK -> settings
            AiTtsProvider.QWEN -> settings.copy(
                qwen = settings.qwen.copy(
                    model = trimmed,
                    streamModel = streamModelId?.trim() ?: settings.qwen.streamModel,
                ),
            )
            AiTtsProvider.DOUBAO -> settings.copy(
                doubao = settings.doubao.copy(
                    resourceId = trimmed,
                    model = subModelId?.trim() ?: settings.doubao.model,
                ),
            )
            AiTtsProvider.GEMINI -> settings.copy(gemini = settings.gemini.copy(model = trimmed))
            AiTtsProvider.MINIMAX -> settings.copy(minimax = settings.minimax.copy(model = trimmed))
            AiTtsProvider.MIMO -> settings.copy(mimoTts = settings.mimoTts.copy(model = trimmed))
            AiTtsProvider.OPENAI_COMPATIBLE -> settings.copy(openaiTts = settings.openaiTts.copy(model = trimmed))
        }
        val after = resolveTts(updated)
        if (before.voiceGroup == after.voiceGroup) return updated
        val reconciledVoice = AiSpeechVoiceCatalog.reconcileVoiceForGroup(
            currentVoice = voiceFor(updated, updated.ttsProvider),
            previousGroup = before.voiceGroup,
            nextGroup = after.voiceGroup,
        )
        return withVoice(updated, updated.ttsProvider, reconciledVoice)
    }

    /**
     * 读取指定播报服务商当前保存的音色标识。
     *
     * @param settings 语音设置
     * @param provider 播报服务商
     * @return 音色标识
     * @author Joker.X
     */
    fun voiceFor(settings: AiSpeechSettings, provider: AiTtsProvider): String = when (provider) {
        AiTtsProvider.NONE, AiTtsProvider.SYSTEM -> ""
        AiTtsProvider.QWEN -> settings.qwen.voice
        AiTtsProvider.DOUBAO -> settings.doubao.voice
        AiTtsProvider.GEMINI -> settings.gemini.voice
        AiTtsProvider.MINIMAX -> settings.minimax.voice
        AiTtsProvider.MIMO -> settings.mimoTts.voice
        AiTtsProvider.DEEPSEEK -> settings.deepseekTts.voice
        AiTtsProvider.OPENAI_COMPATIBLE -> settings.openaiTts.voice
    }

    /**
     * 写入指定播报服务商的音色标识。
     *
     * @param settings 语音设置
     * @param provider 播报服务商
     * @param voice 音色标识
     * @return 更新后的设置
     * @author Joker.X
     */
    fun withVoice(settings: AiSpeechSettings, provider: AiTtsProvider, voice: String): AiSpeechSettings = when (provider) {
        AiTtsProvider.NONE, AiTtsProvider.SYSTEM -> settings
        AiTtsProvider.QWEN -> settings.copy(qwen = settings.qwen.copy(voice = voice))
        AiTtsProvider.DOUBAO -> settings.copy(doubao = settings.doubao.copy(voice = voice))
        AiTtsProvider.GEMINI -> settings.copy(gemini = settings.gemini.copy(voice = voice))
        AiTtsProvider.MINIMAX -> settings.copy(minimax = settings.minimax.copy(voice = voice))
        AiTtsProvider.MIMO -> settings.copy(mimoTts = settings.mimoTts.copy(voice = voice))
        AiTtsProvider.DEEPSEEK -> settings.copy(deepseekTts = settings.deepseekTts.copy(voice = voice))
        AiTtsProvider.OPENAI_COMPATIBLE -> settings.copy(openaiTts = settings.openaiTts.copy(voice = voice))
    }

    /**
     * 按资源标识推断豆包音色分组。
     *
     * @param resourceId 资源标识
     * @return 音色分组
     * @author Joker.X
     */
    private fun inferDoubaoVoiceGroup(resourceId: String): String = when {
        resourceId.contains("icl", ignoreCase = true) -> AiSpeechVoiceCatalog.GROUP_DOUBAO_ICL
        resourceId.contains("3.0") || resourceId.contains("v3", ignoreCase = true) ->
            AiSpeechVoiceCatalog.GROUP_DOUBAO_V3
        else -> AiSpeechVoiceCatalog.GROUP_DOUBAO_V2
    }
}
