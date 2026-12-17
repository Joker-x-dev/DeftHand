package com.joker.defthand.feature.ai.impl.runtime.voice

import android.content.ComponentName
import android.content.pm.ApplicationInfo
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.joker.defthand.feature.ai.api.datastore.AiAsrProvider
import com.joker.defthand.feature.ai.api.datastore.AiSpeechLanguage
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 系统语音识别。
 *
 * 优先使用系统配置的识别服务，其次使用端侧识别；识别过程没有服务端断句能力，按引擎回调的
 * 音量做本地停顿判定，触发后调用 stopListening 拿到最终结果。
 *
 * @param context 应用上下文
 * @author Joker.X
 */
@Singleton
internal class AiSystemAsrClient @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {

    /** 当前进程内是否已确认系统识别服务不可用。 */
    @Volatile private var knownUnavailable = false

    /**
     * 检查当前设备是否具备可用的系统识别服务。
     *
     * @return 存在可绑定系统服务或端侧识别时返回 true
     */
    fun isAvailable(): Boolean {
        if (knownUnavailable) return false
        val app = context.applicationContext
        val configured = Settings.Secure.getString(
            app.contentResolver,
            VOICE_RECOGNITION_SERVICE,
        )?.let(ComponentName::unflattenFromString)
        if (configured != null && isRecognitionService(app, configured)) return true
        val component = resolveRecognitionService(app)
        if (component != null && hasStandardBindPermission(app, component)) return true
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(app)
    }

    /**
     * 检查识别服务是否声明标准系统绑定权限。
     *
     * OEM 自带的自定义识别服务可能在绑定后无法录音，不作为可用系统识别能力。
     *
     * @param context 应用上下文
     * @param component 识别服务组件
     * @return 使用标准 BIND_SPEECH_RECOGNITION_SERVICE 权限时为 true
     */
    private fun hasStandardBindPermission(context: Context, component: ComponentName): Boolean =
        runCatching {
            context.packageManager.getServiceInfo(component, 0).permission ==
                "android.permission.BIND_SPEECH_RECOGNITION_SERVICE"
        }.getOrDefault(false)

    /** 标记系统识别服务在当前进程内不可用，供后续启动前拦截。 */
    fun markUnavailable() {
        knownUnavailable = true
    }

    /**
     * 执行一次识别。
     *
     * @param settings 语音设置
     * @param stopSignal 用户主动结束信号
     * @param onPartial 实时文本回调
     * @param onEndpoint 判定用户说完时的回调
     * @return 最终识别文本
     * @author Joker.X
     */
    suspend fun recognize(
        settings: AiSpeechSettings,
        stopSignal: CompletableDeferred<Unit>,
        onPartial: (String) -> Unit,
        onEndpoint: () -> Unit,
    ): String = withContext(Dispatchers.Main.immediate) {
        suspendCancellableCoroutine { continuation ->
            val recognizer = createRecognizer(context)
            if (recognizer == null) {
                continuation.resumeWithException(
                    AiSpeechFailure(AiSpeechErrorCode.AUDIO, asrProvider = AiAsrProvider.SYSTEM, detail = "recognizer_unavailable"),
                )
                return@suspendCancellableCoroutine
            }
            val session = SystemAsrSession(recognizer, settings, onPartial, onEndpoint) { result ->
                if (continuation.isActive) {
                    result.fold(continuation::resume, continuation::resumeWithException)
                }
            }
            continuation.invokeOnCancellation { session.close() }
            session.start(stopSignal)
        }
    }

    /**
     * 创建系统识别器。
     *
     * 优先使用系统默认识别服务，其次在可用时使用端侧识别；不遍历已安装服务，
     * 避免把其他应用开放的识别服务误当成系统服务绑定。
     *
     * @param context 应用上下文
     * @return 识别器，设备没有可用识别服务时为 null
     */
    private fun createRecognizer(context: Context): SpeechRecognizer? {
        val app = context.applicationContext
        val component = resolveRecognitionService(app)
        if (component != null) {
            return SpeechRecognizer.createSpeechRecognizer(app, component)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(app)
        ) {
            return SpeechRecognizer.createOnDeviceSpeechRecognizer(app)
        }
        return null
    }

    /**
     * 解析系统默认识别服务。
     *
     * 优先采用系统明确配置的服务；否则取系统解析出的默认识别服务（isDefault），
     * 再回退到系统应用提供的识别服务，避免误选其他应用自行注册的服务。
     *
     * @param context 应用上下文
     * @return 识别服务组件，没有可用服务时为 null
     */
    private fun resolveRecognitionService(context: Context): ComponentName? {
        val intent = Intent(RecognitionService.SERVICE_INTERFACE)
        val configured = Settings.Secure.getString(
            context.contentResolver,
            VOICE_RECOGNITION_SERVICE,
        )?.let(ComponentName::unflattenFromString)
        if (configured != null && isRecognitionService(context, configured)) {
            return configured
        }
        @Suppress("DEPRECATION")
        val services = context.packageManager.queryIntentServices(intent, PackageManager.MATCH_ALL)
        val resolved = context.packageManager.resolveService(intent, PackageManager.MATCH_DEFAULT_ONLY)
        val selected = resolved
            ?: services.firstOrNull { it.isDefault }
            ?: services.firstOrNull { info ->
                val appInfo = info.serviceInfo?.applicationInfo
                appInfo != null && (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            }
        val info = selected?.serviceInfo ?: return null
        if (!info.exported || !info.enabled || info.applicationInfo?.enabled == false) return null
        return ComponentName(info.packageName, info.name)
    }

    /**
     * 检查指定组件是否为可用的系统识别服务。
     *
     * @param context 应用上下文
     * @param component 系统配置的识别服务组件
     * @return 服务可解析时为 true
     */
    private fun isRecognitionService(context: Context, component: ComponentName): Boolean {
        val intent = Intent(RecognitionService.SERVICE_INTERFACE).setComponent(component)
        return runCatching {
            context.packageManager.resolveService(intent, PackageManager.MATCH_DEFAULT_ONLY) != null
        }.getOrDefault(false)
    }

    private companion object {

        /** 系统识别服务配置键。 */
        const val VOICE_RECOGNITION_SERVICE = "voice_recognition_service"
    }
}

/**
 * 单次系统识别会话。
 *
 * 封装识别回调与生命周期：只允许结束一次，结束后释放识别器；用户主动结束与本地停顿判定
 * 都通过 stopListening 收敛到 onResults。
 *
 * @param recognizer 系统识别器
 * @param settings 语音设置
 * @param onPartial 实时文本回调
 * @param onEndpoint 停顿判定回调
 * @param onFinish 结束回调
 * @author Joker.X
 */
private class SystemAsrSession(
    private val recognizer: SpeechRecognizer,
    private val settings: AiSpeechSettings,
    private val onPartial: (String) -> Unit,
    private val onEndpoint: () -> Unit,
    private val onFinish: (Result<String>) -> Unit,
) : RecognitionListener {

    /** 是否已结束。 */
    private var finished = false

    /** 最近一次识别文本。 */
    private var latest = ""

    /** 停顿判定；关闭自动发送时不启用本地断句。 */
    private val gateEnabled = settings.autoSendOnPause

    /** 停顿判定。 */
    private val gate = AiSpeechSilenceGate(settings.autoSendSilenceMs) {
        onEndpoint()
        runCatching { recognizer.stopListening() }
    }

    /** 监听用户主动结束的协程作用域。 */
    private val watcher = CoroutineScope(Dispatchers.Main.immediate)

    /** 结束监听任务。 */
    private var watcherJob: kotlinx.coroutines.Job? = null

    /**
     * 启动识别。
     *
     * @param stopSignal 用户主动结束信号
     * @author Joker.X
     */
    fun start(stopSignal: CompletableDeferred<Unit>) {
        recognizer.setRecognitionListener(this)
        watcherJob = watcher.launch {
            stopSignal.await()
            gate.disable()
            runCatching { recognizer.stopListening() }
        }
        runCatching { recognizer.startListening(intent()) }
            .onFailure { finish(Result.failure(AiSpeechFailure(AiSpeechErrorCode.AUDIO, asrProvider = AiAsrProvider.SYSTEM))) }
    }

    /** 释放识别器与会话资源。 */
    fun close() {
        if (finished) return
        finished = true
        gate.disable()
        watcherJob?.cancel()
        runCatching { recognizer.destroy() }
    }

    override fun onReadyForSpeech(params: Bundle?) = Unit

    override fun onBeginningOfSpeech() = Unit

    override fun onRmsChanged(rmsdB: Float) {
        if (!gateEnabled) return
        gate.onLevel(((rmsdB + 2f) / 12f).coerceIn(0f, 1f))
    }

    override fun onBufferReceived(buffer: ByteArray?) = Unit

    override fun onEndOfSpeech() = Unit

    override fun onError(error: Int) {
        if (latest.isNotBlank()) {
            finish(Result.success(latest))
            return
        }
        finish(Result.failure(errorOf(error)))
    }

    override fun onResults(results: Bundle?) {
        val text = extractText(results)
        if (text.isBlank()) {
            finish(Result.failure(AiSpeechFailure(AiSpeechErrorCode.NO_SPEECH, asrProvider = AiAsrProvider.SYSTEM)))
            return
        }
        finish(Result.success(text))
    }

    override fun onPartialResults(partialResults: Bundle?) {
        val text = extractText(partialResults)
        if (text.isBlank() || text == latest) return
        latest = text
        onPartial(text)
    }

    override fun onEvent(eventType: Int, params: Bundle?) = Unit

    /**
     * 结束会话。
     *
     * @param result 识别结果
     * @author Joker.X
     */
    private fun finish(result: Result<String>) {
        if (finished) return
        finished = true
        gate.disable()
        watcherJob?.cancel()
        runCatching { recognizer.destroy() }
        onFinish(result)
    }

    /**
     * 构造识别意图。
     *
     * @return 识别意图
     * @author Joker.X
     */
    private fun intent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, settings.recognitionLanguage.toRecognitionLocale())

    /**
     * 读取识别文本。
     *
     * @param bundle 回调数据
     * @return 第一条候选文本
     * @author Joker.X
     */
    private fun extractText(bundle: Bundle?): String =
        bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            ?.trim()
            .orEmpty()

    /**
     * 错误码转语音异常。
     *
     * @param error 系统错误码
     * @return 语音异常
     * @author Joker.X
     */
    private fun errorOf(error: Int): AiSpeechFailure = when (error) {
        SpeechRecognizer.ERROR_NO_MATCH,
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
        -> AiSpeechFailure(AiSpeechErrorCode.NO_SPEECH, asrProvider = AiAsrProvider.SYSTEM, detail = "system_$error")
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
        -> AiSpeechFailure(AiSpeechErrorCode.NETWORK, asrProvider = AiAsrProvider.SYSTEM, detail = "system_$error")
        SpeechRecognizer.ERROR_AUDIO ->
            AiSpeechFailure(AiSpeechErrorCode.AUDIO, asrProvider = AiAsrProvider.SYSTEM, detail = "system_$error")
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
            // 调用前已由输入栏校验自身录音权限；系统服务返回 9 多为系统识别服务自身不可用。
            AiSpeechFailure(AiSpeechErrorCode.CONFIGURATION, asrProvider = AiAsrProvider.SYSTEM, detail = "system_9_service_permission")
        else -> AiSpeechFailure(AiSpeechErrorCode.SERVER, asrProvider = AiAsrProvider.SYSTEM, detail = "system_$error")
    }
}

/**
 * 识别语言转区域标识。
 *
 * @return 语言标签，跟随系统时为空字符串由引擎自行选择
 * @author Joker.X
 */
internal fun AiSpeechLanguage.toRecognitionLocale(): String = when (this) {
    AiSpeechLanguage.SYSTEM -> Locale.getDefault().toLanguageTag()
    AiSpeechLanguage.CHINESE -> Locale.SIMPLIFIED_CHINESE.toLanguageTag()
    AiSpeechLanguage.ENGLISH -> Locale.US.toLanguageTag()
}
