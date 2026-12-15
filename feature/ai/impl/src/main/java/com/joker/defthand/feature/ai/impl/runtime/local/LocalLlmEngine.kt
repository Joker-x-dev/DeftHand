package com.joker.defthand.feature.ai.impl.runtime.local

import android.util.Base64
import com.joker.defthand.feature.ai.impl.state.AiAgentDefaultsState
import com.joker.defthand.feature.ai.impl.state.AiSettingsState
import com.joker.defthand.feature.ai.api.model.RecognitionMode
import com.joker.defthand.feature.ai.api.runtime.AiInferenceEngine
import com.joker.defthand.feature.ai.api.runtime.AiResponse
import com.joker.defthand.feature.ai.api.runtime.AiRole
import com.joker.defthand.feature.ai.api.runtime.AiUsage
import com.joker.defthand.feature.ai.api.repository.LocalModelConfigStoreRepository
import com.joker.defthand.feature.ai.api.repository.LocalModelRepository
import com.joker.defthand.feature.ai.impl.runtime.util.TokenEstimator
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.BackendType
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.ExperimentalApi
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import com.google.ai.edge.litertlm.ExperimentalFlags
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.MessageCallback
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import com.google.ai.edge.litertlm.tool
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import com.joker.defthand.feature.ai.api.model.LocalModel
import com.joker.defthand.feature.ai.api.model.LocalModelConfig
import com.joker.defthand.feature.ai.api.model.ModelBackend
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.api.runtime.AiMessage

/**
 * 端侧推理引擎。
 *
 * 基于 LiteRT-LM 加载 `.litertlm` 模型，实现统一的 [AiInferenceEngine] 接口：
 * 引擎按模型文件路径缓存并跨轮复用；会话在历史为纯追加时增量复用（只预填充新增的一轮），
 * 历史被折叠/裁剪或携带截图时重建会话，避免每步重新预填充整段历史。
 *
 * @param settingsState AI 设置状态
 * @param repository 端侧模型仓库
 * @author Joker.X
 */
/** 上下文长度下限，防止用户设得过小。 */
private const val MIN_CONTEXT_TOKENS = 512

/** 上下文溢出重试时历史可占用剩余空间的比例。 */
private const val RETRY_BUDGET_RATIO = 0.5f

/** 原生引擎的思考通道名。 */
private const val THOUGHT_CHANNEL = "thought"

/** 原生引擎的思考开关扩展字段。 */
private const val ENABLE_THINKING_KEY = "enable_thinking"

/** 端侧生成输出预留的最小 token 数。 */
private const val MIN_OUTPUT_RESERVE_TOKENS = 1024

/** 端侧生成输出预留的最大 token 数。 */
private const val MAX_OUTPUT_RESERVE_TOKENS = 2048

@Singleton
class LocalLlmEngine @Inject constructor(
    private val settingsState: AiSettingsState,
    private val repository: LocalModelRepository,
    private val configStore: LocalModelConfigStoreRepository,
    // 使用 Lazy 延迟到首次推理再构造默认值状态，避免启动引导器构图阶段早于本地存储初始化。
    private val agentDefaultsState: dagger.Lazy<AiAgentDefaultsState>,
) : AiInferenceEngine {

    /** 推理串行锁，避免多轮并发访问同一引擎。 */
    private val mutex = Mutex()

    /** 已加载的引擎，按模型文件路径缓存。 */
    private var engine: Engine? = null

    /** 当前引擎对应的缓存键：文件路径 + 上下文长度。 */
    private var loadedKey: String? = null

    /** 当前引擎是否启用了视觉后端（模型支持视觉且使用 GPU 后端）。 */
    private var visionEnabled = false

    /** 跨轮复用的会话，避免每一步都重新预填充历史。 */
    private var conversation: Conversation? = null

    /**
     * 当前正在生成回复的会话引用。
     *
     * 由推理线程写入、取消线程读取，因此声明为 volatile；取消只调用引擎的
     * `cancelProcess()`，不获取推理串行锁，避免取消等待正在进行的生成。
     */
    @Volatile
    private var activeConversation: Conversation? = null

    /** 当前生成对应的取消令牌，用于把取消限定在发起方的请求上。 */
    @Volatile
    private var activeToken: Any? = null

    /** 最近一次引擎加载失败原因，供推理失败提示复用。 */
    private var lastEngineFailure: String? = null

    /** 当前会话对应的缓存键：系统提示 + 采样参数 + 上下文长度；变化时重建。 */
    private var conversationKey: String? = null

    /** 当前会话已提交的对话轮次（角色 + 内容），用于判断历史是否为纯追加。 */
    private var committedTurns: List<Pair<AiRole, String>> = emptyList()

    /**
     * 执行一轮端侧推理。
     *
     * @param messages 对话历史
     * @param imageBase64 可选截图（Base64 JPEG），模型支持视觉时随本轮附带
     * @return 推理结果
     * @author Joker.X
     */
    override suspend fun chat(
        messages: List<AiMessage>,
        imageBase64: String?,
        onDelta: ((content: String, reasoning: String) -> Unit)?,
    ): AiResponse = chatWithThinking(
        messages = messages,
        imageBase64 = imageBase64,
        onDelta = onDelta,
        enableThinking = null,
        cancelToken = null,
        isCancelled = { false },
    )

    /**
     * 执行一轮端侧推理，并允许调用方覆盖思考开关。
     *
     * 会话标题、推荐回复、上下文摘要等辅助请求传入 false 关闭思考，避免额外生成消耗；
     * 传 null 时沿用当前端侧模型设置。
     *
     * @param messages 对话历史
     * @param imageBase64 可选截图（Base64 JPEG）
     * @param onDelta 正文与思考增量回调
     * @param enableThinking 思考开关覆盖值，null 表示沿用模型设置
     * @param cancelToken 本次请求的取消令牌
     * @param isCancelled 取消状态查询，用于排队等待推理锁期间及时退出
     * @return 推理结果
     * @author Joker.X
     */
    suspend fun chatWithThinking(
        messages: List<AiMessage>,
        imageBase64: String?,
        onDelta: ((content: String, reasoning: String) -> Unit)?,
        enableThinking: Boolean?,
        cancelToken: Any?,
        isCancelled: () -> Boolean = { false },
        nativeTools: List<LocalNativeTool> = emptyList(),
        automaticToolCalling: Boolean = true,
        onNativeToolCalls: ((List<LocalToolCall>) -> Unit)? = null,
    ): AiResponse {
        val settings = settingsState.uiState.value
        val model = settings.selectedLocalModelId.takeIf { it.isNotBlank() }
            ?.let { repository.find(it) }
            ?: return AiResponse.Failure("未选择本地模型")
        val file = repository.modelFile(model)
        if (!file.isFile || file.length() == 0L) {
            return AiResponse.Failure("本地模型未下载：${model.displayName}")
        }
        // 该模型的推理属性：上下文长度与采样参数。
        val defaults = agentDefaultsState.get()
        defaults.awaitHydrated()
        val config = configStore.effective(model, defaults.thinkingEnabled.value)
        AppLogger.d(
            "端侧推理参数",
            model.displayName,
            "window=" + config.maxNumTokens,
            "thinking=" + config.thinkingEnabled,
            "messages=" + messages.size,
        )
        // 仅节点模式不截图，无需加载视觉编码器。
        val needVision = settings.recognitionMode != RecognitionMode.NODE
        val thinking = enableThinking ?: config.thinkingEnabled
        return mutex.withLock {
            // 排队期间可能已被取消（例如标题生成超时）：拿到锁后先退出，避免白跑一次推理。
            if (isCancelled()) throw CancellationException("端侧推理已取消")
            withContext(Dispatchers.Default) {
                val engine = ensureEngine(model, file, config, needVision)
                    ?: return@withContext AiResponse.Failure(engineFailureMessage(model))
                runConversation(
                    engine,
                    messages,
                    imageBase64,
                    visionEnabled,
                    config,
                    thinking,
                    onDelta,
                    cancelToken,
                    nativeTools = nativeTools,
                    automaticToolCalling = automaticToolCalling,
                    onNativeToolCalls = onNativeToolCalls,
                )
            }
        }
    }

    /**
     * 把原生工具参数转换为 JSON 元素。
     *
     * 引擎以 Map/List/基本类型返回参数，这里递归折叠为与云端 tool_calls 一致的 JSON 形态。
     *
     * @return 对应的 JSON 元素
     * @author Joker.X
     */
    private fun Any?.toJsonElement(): JsonElement = when (this) {
        null -> JsonNull
        is Boolean -> JsonPrimitive(this)
        is Number -> JsonPrimitive(this)
        is String -> JsonPrimitive(this)
        is Map<*, *> -> JsonObject(
            entries.associate { (key, value) -> key.toString() to value.toJsonElement() },
        )
        is List<*> -> JsonArray(map { item -> item.toJsonElement() })
        else -> JsonPrimitive(toString())
    }

    /**
     * 释放已加载引擎。
     *
     * @author Joker.X
     */
    suspend fun release() {
        mutex.withLock {
            activeConversation = null
            closeConversation()
            runCatching { engine?.close() }
            engine = null
            loadedKey = null
            visionEnabled = false
        }
    }

    /**
     * 中止当前生成。
     *
     * 只向原生会话发出取消信号，不参与推理串行锁：调用方在生成过程中从其它线程触发，
     * 原生引擎会以取消异常结束本轮，进而由消息回调完成本轮结果。
     *
     * @author Joker.X
     */
    fun cancel(token: Any?) {
        if (token != null && activeToken !== token) return
        runCatching { activeConversation?.cancelProcess() }
    }

    /**
     * 预加载当前选中的端侧模型引擎。
     *
     * 应用打开、切换端侧模型或开始任务前调用；返回是否可用（未选择端侧模型或文件缺失同样返回 false）。
     *
     * @return 引擎可用时为 true
     * @author Joker.X
     */
    suspend fun preload(): Boolean {
        val settings = settingsState.uiState.value
        if (!settings.useLocalModel) {
            AiLocalModelState.reset()
            return false
        }
        val model = settings.selectedLocalModelId.takeIf { it.isNotBlank() }
            ?.let { repository.find(it) }
        if (model == null) {
            AiLocalModelState.reset()
            return false
        }
        val file = repository.modelFile(model)
        if (!file.isFile || file.length() == 0L) {
            AiLocalModelState.reset()
            return false
        }
        val defaults = agentDefaultsState.get()
        defaults.awaitHydrated()
        val config = configStore.effective(model, defaults.thinkingEnabled.value)
        // 仅节点模式不截图，无需加载视觉编码器。
        val needVision = settings.recognitionMode != RecognitionMode.NODE
        return mutex.withLock {
            withContext(Dispatchers.Default) {
                ensureEngine(model, file, config, needVision) != null
            }
        }
    }

    /**
     * 确保对应模型引擎已加载。
     *
     * 参考 Google AI Edge Gallery：主后端由用户选择（GPU / CPU）；视觉编码器独立于主后端，
     * 在模型支持视觉且 GPU 可用时固定走 GPU；音频走 CPU；引擎窗口直接使用用户配置；
     * 模型支持时开启投机解码（Gemma 4 的 MTP）加速。
     *
     * @param model 模型
     * @param file 模型文件
     * @param config 推理属性
     * @return 可用的引擎，加载失败时为 null
     * @author Joker.X
     */
    @OptIn(ExperimentalApi::class)
    private fun ensureEngine(
        model: LocalModel,
        file: File,
        config: LocalModelConfig,
        needVision: Boolean,
    ): Engine? {
        val path = file.absolutePath
        val info = LocalModelInspector.inspect(path)
        val backendGpu = config.backend == ModelBackend.GPU
        // 缓存键包含后端、上下文长度、投机解码与视觉开关：属性变化时重新加载引擎。
        val key =
            "$path|${config.backend}|${config.maxNumTokens}|${config.enableSpeculativeDecoding}|$needVision"
        engine?.let {
            if (loadedKey == key) {
                AiLocalModelState.setReady()
                return it
            }
        }
        closeConversation()
        runCatching { engine?.close() }
        engine = null
        loadedKey = null
        visionEnabled = false
        // 进入初始化状态，UI 展示「正在初始化模型」。
        AiLocalModelState.setInitializing()

        // 视觉编码器后端：优先用后端声明的 visionAccelerator（与 Gallery 一致，Gemma 3n/4 必须 GPU），
        // 未声明时回退到文件元数据的可用后端，默认 GPU。
        val visionBackendType = when (model.visionAccelerator?.trim()?.lowercase()) {
            "cpu" -> Backend.CPU()
            "gpu" -> Backend.GPU()
            else -> when {
                info?.visionBackends?.contains(BackendType.GPU) == true -> Backend.GPU()
                info?.visionBackends?.contains(BackendType.CPU) == true -> Backend.CPU()
                else -> Backend.GPU()
            }
        }
        val supportsVision = info?.supportsVision ?: model.supportVision
        // 仅在需要图片且模型与后端支持时才加载视觉编码器。
        val vision = needVision && supportsVision && visionBackendType != null
        // 与 Gallery 一致：引擎窗口直接使用用户配置，不用文件元数据里的值再夹一层。
        // ModelInfo.maxContextTokens() 在部分 Gemma 4 包上返回 4096，会把用户调高的窗口压回 4K。
        val maxTokens = config.maxNumTokens.coerceAtLeast(MIN_CONTEXT_TOKENS)
        AppLogger.d(
            "端侧引擎窗口",
            "config=" + config.maxNumTokens,
            "inspector=" + (info?.maxContextTokens ?: -1),
            "maxNumTokens=" + maxTokens,
        )
        var visionActive = vision
        val created = runCatching {
            createEngine(
                path = path,
                backendGpu = backendGpu,
                visionBackend = if (vision) visionBackendType else null,
                // 本应用不支持音频输入，不加载音频编码器。
                audio = false,
                maxNumTokens = maxTokens,
                // 仅在模型文件支持且用户启用时开启投机解码。
                speculative = info?.supportsSpeculativeDecoding == true && config.enableSpeculativeDecoding,
            )
        }.recoverCatching { error ->
            // 模拟器或部分设备的 GPU delegate 不可用时，回退 CPU 仍可推理。
            if (!backendGpu) throw error
            AppLogger.e("端侧引擎 GPU 初始化失败，回退 CPU", error.message)
            visionActive = false
            createEngine(
                path = path,
                backendGpu = false,
                visionBackend = null,
                audio = false,
                maxNumTokens = maxTokens,
                speculative = false,
            )
        }.onFailure {
            val reason = it.message ?: "模型初始化失败"
            lastEngineFailure = reason
            AiLocalModelState.setFailed(reason)
        }.getOrNull() ?: return null
        engine = created
        loadedKey = key
        visionEnabled = visionActive
        lastEngineFailure = null
        AiLocalModelState.setReady()
        return created
    }

    /**
     * 构造带原生失败原因的加载失败提示。
     *
     * 端侧加载失败常见原因是内存不足、后端不可用或模型文件损坏，原生错误是唯一线索。
     *
     * @param model 端侧模型
     * @return 失败提示
     * @author Joker.X
     */
    private fun engineFailureMessage(model: LocalModel): String = buildString {
        append("本地模型加载失败：").append(model.displayName)
        lastEngineFailure?.takeIf { it.isNotBlank() }?.let { reason ->
            append("（").append(reason).append("）")
        }
    }

    /**
     * 创建并初始化引擎。
     *
     * 视觉后端固定 GPU（独立于主后端）；音频后端固定 CPU；模型支持时开启投机解码。
     * 初始化失败时关闭引擎释放原生资源。
     *
     * @param path 模型文件路径
     * @param backendGpu 主后端是否使用 GPU
     * @param visionBackend 视觉编码器后端，为空表示不启用视觉
     * @param audio 是否启用音频后端
     * @param maxNumTokens 上下文长度
     * @param speculative 是否开启投机解码
     * @return 已初始化的引擎
     * @author Joker.X
     */
    @OptIn(ExperimentalApi::class)
    private fun createEngine(
        path: String,
        backendGpu: Boolean,
        visionBackend: Backend?,
        audio: Boolean,
        maxNumTokens: Int,
        speculative: Boolean,
    ): Engine {
        val backend = if (backendGpu) Backend.GPU() else Backend.CPU()
        val config = EngineConfig(
            modelPath = path,
            backend = backend,
            visionBackend = visionBackend,
            // 音频编码器固定 CPU（Gemma 3n/4 需要）。
            audioBackend = if (audio) Backend.CPU() else null,
            maxNumTokens = maxNumTokens,
            cacheDir = null,
        )
        // 与 Gallery 一致：初始化期间显式关闭基准测试标志。
        ExperimentalFlags.enableBenchmark = false
        if (speculative) ExperimentalFlags.enableSpeculativeDecoding = true
        val engine = Engine(config)
        try {
            engine.initialize()
        } catch (error: Throwable) {
            runCatching { engine.close() }
            throw error
        } finally {
            if (speculative) ExperimentalFlags.enableSpeculativeDecoding = false
            ExperimentalFlags.enableBenchmark = false
        }
        return engine
    }

    /**
     * 在给定引擎上执行一轮推理。
     *
     * 历史为纯追加且无截图时复用已有会话，只预填充新增的一轮；否则重建会话
     * （历史被折叠/裁剪、携带截图、切换模型或采样参数时）。重建时按上下文预算保留
     * 最近的历史轮次，避免超出模型上下文。
     *
     * @param engine 引擎
     * @param messages 对话历史
     * @param imageBase64 可选截图
     * @param visionEnabled 当前引擎是否启用了视觉后端
     * @param config 该模型的推理属性
     * @return 推理结果
     * @author Joker.X
     */
    @OptIn(ExperimentalApi::class)
    private suspend fun runConversation(
        engine: Engine,
        messages: List<AiMessage>,
        imageBase64: String?,
        visionEnabled: Boolean,
        config: LocalModelConfig,
        thinking: Boolean,
        onDelta: ((content: String, reasoning: String) -> Unit)?,
        cancelToken: Any?,
        retried: Boolean = false,
        nativeTools: List<LocalNativeTool> = emptyList(),
        automaticToolCalling: Boolean = true,
        onNativeToolCalls: ((List<LocalToolCall>) -> Unit)? = null,
    ): AiResponse {
        val system = messages.firstOrNull { it.role == AiRole.System }?.content
        val turns = messages.filter { it.role != AiRole.System }
        val last = turns.lastOrNull() ?: return AiResponse.Failure("无输入消息")
        val history = turns.dropLast(1)
        val hasImage = visionEnabled && !imageBase64.isNullOrBlank()

        // 工具声明参与会话键：load_tools 改变工具集合后必须重建会话，未变化时才允许复用。
        val toolSignature = nativeTools.joinToString("\u0001") { tool ->
            tool.descriptionJson
        }
        val key = "${system.orEmpty()}|${config.topK}|${config.topP}|${config.temperature}|${config.maxNumTokens}|$toolSignature"
        // 预算需扣除系统提示、工具声明与生成输出，其余空间才留给历史，避免预填充超出上下文。
        val systemTokens = TokenEstimator.estimate(system.orEmpty())
        val toolTokens = nativeTools.sumOf { tool ->
            TokenEstimator.estimate(tool.descriptionJson)
        }
        val baseOutputReserve = (config.maxNumTokens / 4).coerceIn(MIN_OUTPUT_RESERVE_TOKENS, MAX_OUTPUT_RESERVE_TOKENS)
        // 开启思考时输出上限需覆盖思考预算与正文/工具调用，避免思考耗尽额度导致工具调用被截断。
        val outputReserve = (baseOutputReserve + if (thinking) config.thinkingBudget else 0)
            .coerceAtMost((config.maxNumTokens - systemTokens - toolTokens).coerceAtLeast(MIN_OUTPUT_RESERVE_TOKENS))
        val availableHistoryTokens = (config.maxNumTokens - systemTokens - toolTokens - outputReserve).coerceAtLeast(0)
        val budgetTokens = if (retried) {
            (availableHistoryTokens * RETRY_BUDGET_RATIO).toInt()
        } else {
            availableHistoryTokens
        }
        val lastTurnTokens = TokenEstimator.estimate(last.content)
        val historyBudgetTokens = (budgetTokens - lastTurnTokens).coerceAtLeast(0)
        val committedTokens = committedTurns.sumOf { TokenEstimator.estimate(it.second) }
        // 仅当历史与上次提交完全一致（纯追加、未被折叠/裁剪）、未超出预算且本轮无截图时复用会话；
        // 一旦累积接近预算就重建会话，避免 KV 无界增长导致"Prefill exceeds"。
        val reusable = conversation != null &&
            conversationKey == key &&
            !hasImage &&
            committedTokens <= historyBudgetTokens &&
            history.size == committedTurns.size &&
            history.withIndex().all { (index, message) ->
                committedTurns[index].first == message.role && committedTurns[index].second == message.content
            }

        val active = if (reusable) {
            conversation
        } else {
            closeConversation()
            // 历史按扣除系统提示、工具声明与输出预留后的预算裁剪，重试时进一步收紧。
            val windowed = windowedHistory(history, historyBudgetTokens)
            // 原生工具调用开启约束解码，降低工具名/参数格式错误。
            ExperimentalFlags.enableConversationConstrainedDecoding = nativeTools.isNotEmpty()
            val created = try {
                engine.createConversation(
                    ConversationConfig(
                        samplerConfig = SamplerConfig(
                            topK = config.topK,
                            topP = config.topP.toDouble(),
                            temperature = config.temperature.toDouble(),
                        ),
                        systemInstruction = system?.takeIf { it.isNotBlank() }?.let { Contents.of(it) },
                        initialMessages = windowed.mapNotNull { toMessage(it) },
                        tools = nativeTools.map { declared -> tool(LocalOpenApiTool(declared.descriptionJson)) },
                        automaticToolCalling = automaticToolCalling,
                    )
                )
            } catch (error: Throwable) {
                return AiResponse.Failure(error.message ?: "本地会话创建失败")
            } finally {
                ExperimentalFlags.enableConversationConstrainedDecoding = false
            }
            conversation = created
            conversationKey = key
            committedTurns = windowed.map { it.role to it.content }
            created
        } ?: return AiResponse.Failure("本地会话不可用")

        return try {
            val contents = buildList {
                if (hasImage) {
                    runCatching { Base64.decode(imageBase64, Base64.DEFAULT) }
                        .getOrNull()?.let { add(Content.ImageBytes(it)) }
                }
                if (last.content.isNotBlank()) add(Content.Text(last.content))
            }
            if (contents.isEmpty()) return AiResponse.Empty("无有效输入内容")
            val extraContext = if (thinking) mapOf(ENABLE_THINKING_KEY to true) else emptyMap()
            val thinkingConfig = if (thinking) {
                ThinkingConfig(
                    enableThinking = true,
                    thinkingTokenBudget = config.thinkingBudget,
                )
            } else {
                null
            }
            val deferred = CompletableDeferred<Unit>()
            val content = StringBuilder()
            val reasoning = StringBuilder()
            val nativeCalls = mutableListOf<LocalToolCall>()
            // 预填充 token 估算：系统提示、历史轮次、工具声明与本轮输入之和。
            val promptTokensBefore = TokenEstimator.estimate(system.orEmpty()) +
                TokenEstimator.estimateAll(committedTurns.map { turn -> turn.second }) +
                TokenEstimator.estimate(last.content) + toolTokens
            activeToken = cancelToken
            activeConversation = active
            active.sendMessageAsync(
                Contents.of(contents),
                object : MessageCallback {
                    override fun onMessage(message: Message) {
                        val calls = message.toolCalls
                        if (calls.isNotEmpty()) {
                            calls.forEach { call ->
                                AppLogger.d("端侧原生工具原始参数", call.name, call.arguments.toString())
                                nativeCalls += LocalToolCall(
                                    id = "local_" + UUID.randomUUID().toString().take(8) + "_" + nativeCalls.size,
                                    name = call.name,
                                    arguments = JsonObject(
                                        call.arguments.mapValues { (_, value) -> value.toJsonElement() },
                                    ),
                                )
                            }
                        }
                        val piece = message.toString()
                        val thought = message.channels[THOUGHT_CHANNEL].orEmpty()
                        if (piece.isNotEmpty()) content.append(piece)
                        if (thought.isNotEmpty()) reasoning.append(thought)
                        if (piece.isNotEmpty() || thought.isNotEmpty()) {
                            runCatching { onDelta?.invoke(piece, thought) }
                        }
                    }

                    override fun onDone() {
                        deferred.complete(Unit)
                    }

                    override fun onError(throwable: Throwable) {
                        deferred.completeExceptionally(throwable)
                    }
                },
                extraContext,
                // 思考与正文共用生成上限，取值不超过上下文剩余空间，避免生成挤爆 16K 窗口。
                maxOutputToken = outputReserve,
                thinkingConfig = thinkingConfig,
            )
            deferred.await()
            val text = content.toString()
            // 新建会话时 getTokenCount 恒为 0，token 统计按估算值上报，避免把预填充计成输出。
            val inputTokens = promptTokensBefore
            val outputTokens = TokenEstimator.estimate(text + reasoning)
            val usage = AiUsage(
                inputTokens = inputTokens.coerceAtLeast(0),
                outputTokens = outputTokens.coerceAtLeast(0),
                cachedTokens = 0,
            )
            if (nativeCalls.isNotEmpty()) {
                AppLogger.d("端侧原生工具调用", nativeCalls.size, nativeCalls.map { call -> call.name })
                runCatching { onNativeToolCalls?.invoke(nativeCalls.toList()) }
                // 原生工具调用轮次同样提交到会话状态，使下一轮请求的历史与已提交轮次一致，避免每轮重建会话。
                val assistantTurn = text.trim().ifBlank { LocalToolProtocol.renderToolCalls(nativeCalls) }
                committedTurns = committedTurns + (last.role to last.content) +
                    (AiRole.Assistant to assistantTurn)
                return AiResponse.Success("", usage)
            }
            if (text.isNotBlank()) {
                // 记录本轮提交内容（用户消息 + 模型回复），供下一步纯追加判定。
                committedTurns = committedTurns + (last.role to last.content) + (AiRole.Assistant to text)
                AiResponse.Success(text, usage)
            } else {
                val detail = if (reasoning.isNotBlank()) {
                    "本地模型只返回了思考内容，最终输出为空"
                } else {
                    "本地模型返回空内容"
                }
                AiResponse.Empty(detail)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            // 预填充超限：清空会话后以更小窗口重试一次，避免直接判任务失败。
            if (!retried && isContextOverflow(error)) {
                closeConversation()
                return runConversation(
                    engine,
                    messages,
                    imageBase64,
                    visionEnabled,
                    config,
                    thinking,
                    onDelta,
                    cancelToken,
                    retried = true,
                    nativeTools = nativeTools,
                    automaticToolCalling = automaticToolCalling,
                    onNativeToolCalls = onNativeToolCalls,
                )
            }
            AiResponse.Failure(error.message ?: "本地推理失败")
        }
    }

    /**
     * 判断异常是否为上下文预填充超限。
     *
     * @param error 异常
     * @return 是预填充超限时为 true
     * @author Joker.X
     */
    private fun isContextOverflow(error: Throwable): Boolean {
        val message = error.message.orEmpty()
        return message.contains("exceeds available state entries", ignoreCase = true) ||
            message.contains("prefill", ignoreCase = true)
    }

    /**
     * 关闭并清空当前会话。
     *
     * @author Joker.X
     */
    private fun closeConversation() {
        activeConversation = null
        runCatching { conversation?.close() }
        conversation = null
        conversationKey = null
        committedTurns = emptyList()
    }

    /**
     * 把消息转换为 LiteRT-LM 历史消息。
     *
     * @param message 消息
     * @return 历史消息，系统角色返回 null
     * @author Joker.X
     */
    @OptIn(ExperimentalApi::class)
    private fun toMessage(message: AiMessage): Message? = when (message.role) {
        AiRole.User -> Message.user(message.content)
        AiRole.Assistant -> Message.model(message.content)
        AiRole.System -> null
    }

    /**
     * 按上下文预算保留最近的历史轮次。
     *
     * 用 [TokenEstimator] 估算 token，超出预算时从最早的一轮开始丢弃，保留最近的完整轮次。
     * 预算由调用方按上下文长度扣除系统提示、工具声明与生成输出预留后给出。
     *
     * @param history 对话历史（不含系统提示）
     * @param budgetTokens 历史可用的 token 预算
     * @return 裁剪后的历史
     * @author Joker.X
     */
    private fun windowedHistory(
        history: List<AiMessage>,
        budgetTokens: Int,
    ): List<AiMessage> {
        if (budgetTokens <= 0) return if (history.size <= 1) history else history.takeLast(1)
        var total = TokenEstimator.estimateAll(history.map { it.content })
        if (total <= budgetTokens) return history
        val result = ArrayDeque(history)
        while (result.size > 1 && total > budgetTokens) {
            total -= TokenEstimator.estimate(result.first().content)
            result.removeFirst()
        }
        return result.toList()
    }
}
