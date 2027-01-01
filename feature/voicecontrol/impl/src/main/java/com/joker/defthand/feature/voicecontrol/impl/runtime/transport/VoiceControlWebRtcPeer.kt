package com.joker.defthand.feature.voicecontrol.impl.runtime.transport

import com.joker.defthand.feature.voicecontrol.impl.runtime.VoiceControlPermissions
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.joker.defthand.feature.ai.api.runtime.AutomationActionMarker
import com.joker.defthand.feature.ai.api.runtime.AutomationTargetGateway
import com.joker.defthand.feature.ai.api.runtime.AutomationActionMarkerBus
import com.joker.defthand.feature.ai.api.runtime.AutomationOwner
import com.joker.defthand.feature.voicecontrol.impl.data.auth.VoiceControlAuthRepository
import com.joker.defthand.feature.voicecontrol.impl.runtime.action.VoiceControlActionDriver
import com.joker.defthand.feature.voicecontrol.impl.runtime.action.VoiceControlFeedbackKind
import com.joker.defthand.feature.voicecontrol.impl.runtime.protocol.VoiceControlProtocolEngine
import com.joker.defthand.feature.voicecontrol.impl.runtime.protocol.VoiceControlProtocolOutcome
import androidx.compose.ui.geometry.Offset
import com.joker.defthand.core.designsystem.util.screen.ScreenMetrics
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.CapturerObserver
import org.webrtc.DataChannel
import org.webrtc.EglBase
import org.webrtc.HardwareVideoDecoderFactory
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpTransceiver
import org.webrtc.ScreenCapturerAndroid
import org.webrtc.VideoCapturer
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoFrame
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule

/**
 * 语音操控 WebRTC 连接。
 *
 * 按 Joyride 的媒体参数建立 H.264 视频发送、语音模式麦克风发送、
 * 协商编号 0 的数据通道与 Skydive 信令交换；协议事件交给 Kotlin 协议内核，
 * 本地动作由无障碍与特权来源执行。
 *
 * @param context 应用上下文
 * @param voice 是否语音模式，语音模式发送麦克风并等待会话创建事件
 * @param task 任务文本，语音模式固定为空字符串
 * @param ink 是否声明标注扩展
 * @param permission 本次屏幕采集授权结果，小窗模式可为 null
 * @param targetGateway 自动化目标网关，小窗模式下提供虚拟屏画面与目标身份
 * @param authRepository 账号仓库，用于读取与刷新访问令牌
 * @param onConnected 媒体与协议就绪回调
 * @param onEnd 会话结束回调，reason 为空表示正常结束
 * @author Joker.X
 */
internal class VoiceControlWebRtcPeer(
    private val context: Context,
    private val voice: Boolean,
    private val task: String,
    private val ink: Boolean = true,
    private val permission: Intent?,
    private val targetGateway: AutomationTargetGateway?,
    private val targetPackage: String?,
    private val authRepository: VoiceControlAuthRepository,
    private val onConnected: () -> Unit,
    private val onEnd: (reason: String?, accessDenied: Boolean) -> Unit,
) : AutoCloseable {

    private companion object {
        /** 日志标签。 */
        const val TAG = "VoiceControlPeer"

        /** 信令总预算。 */
        const val HANDSHAKE_BUDGET_MS = 15_000

        /** ICE 收集超时。 */
        const val ICE_GATHER_TIMEOUT_MS = 5_000L
    }

    /** 主线程处理器。 */
    private val main = Handler(Looper.getMainLooper())

    /** 媒体线程。 */
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "VoiceControl-WebRTC") }
        .asCoroutineDispatcher()

    /** 媒体协程作用域。 */
    private val scope = CoroutineScope(worker + SupervisorJob())

    /** ICE 收集完成信号。 */
    private val gathered = CompletableDeferred<Unit>()

    /** EGL 上下文。 */
    private var egl: EglBase? = null

    /** 连接工厂。 */
    private var factory: PeerConnectionFactory? = null

    /** 对等连接。 */
    private var peer: PeerConnection? = null

    /** 视频源。 */
    private var videoSource: VideoSource? = null

    /** 视频轨。 */
    private var videoTrack: VideoTrack? = null

    /** 音频源。 */
    private var audioSource: AudioSource? = null

    /** 麦克风音轨。 */
    private var micTrack: AudioTrack? = null

    /** 画面纹理辅助。 */
    private var texture: SurfaceTextureHelper? = null

    /** 屏幕采集器；主屏模式为系统投屏采集，小窗模式为虚拟屏帧源。 */
    private var capture: VideoCapturer? = null

    /** 数据通道。 */
    @Volatile
    private var channel: DataChannel? = null

    /** 信令请求。 */
    @Volatile
    private var exchange: SkydiveSignaling? = null

    /** 协议宿主。 */
    private var protocol: VoiceControlProtocolEngine? = null

    /** 动作执行器。 */
    private var actionDriver: VoiceControlActionDriver? = null

    /** 是否已关闭。 */
    @Volatile
    private var closed = false

    /** 是否已开始画面采集。 */
    @Volatile
    private var live = false

    /** 当前编码画面宽度。 */
    @Volatile
    private var frameWidth = 0

    /** 当前编码画面高度。 */
    @Volatile
    private var frameHeight = 0

    /** 当前目标屏像素宽度。 */
    @Volatile
    private var targetWidth = 0

    /** 当前目标屏像素高度。 */
    @Volatile
    private var targetHeight = 0

    /** 结束会话并通知外部。 */
    private fun finish(reason: String?, accessDenied: Boolean = false) {
        main.post { if (!closed) onEnd(reason, accessDenied) }
    }

    /** 向数据通道发送已序列化事件。 */
    private fun send(text: String) {
        if (closed) return
        scope.launch {
            val ok = channel?.send(DataChannel.Buffer(ByteBuffer.wrap(text.toByteArray()), false)) == true
            if (!closed && !ok) finish("Connection lost")
        }
    }

    /** 启动连接流程。 */
    fun start() {
        scope.launch {
            var stage = "WebRTC"
            try {
                PeerRuntime.initialize(context)
                val eglBase = EglBase.create().also { egl = it }
                val eglContext = eglBase.eglBaseContext
                val size = captureSize()
                if (pipMode) {
                    targetWidth = targetGateway?.displayWidth?.coerceAtLeast(1) ?: 1
                    targetHeight = targetGateway?.displayHeight?.coerceAtLeast(1) ?: 1
                } else {
                    val screenSize = ScreenMetrics.getScreenSize()
                    targetWidth = screenSize.width.coerceAtLeast(1)
                    targetHeight = screenSize.height.coerceAtLeast(1)
                }
                val encoder = VoiceControlVideoEncoderFactory(
                    context = eglContext,
                    generation = { 0L },
                    frame = { _, stamp, width, height ->
                        if (live && !closed) {
                            frameWidth = width
                            frameHeight = height
                            protocol?.postFrame(
                                JSONObject()
                                    .put("input_window", 0L)
                                    .put("frame_id", stamp)
                                    .put("input_video_capture_ntp_ms", stamp)
                                    .put("width", width)
                                    .put("height", height),
                            )
                        }
                    },
                    failed = { finish("Video encoding failed") },
                )
                stage = "H.264"
                check(encoder.supportedCodecs.isNotEmpty())
                val builder = PeerConnectionFactory.builder()
                    .setVideoEncoderFactory(encoder)
                    .setVideoDecoderFactory(HardwareVideoDecoderFactory(eglContext))
                val device = if (voice) {
                    JavaAudioDeviceModule.builder(context).createAudioDeviceModule()
                } else {
                    null
                }
                val connectionFactory = try {
                    if (device != null) builder.setAudioDeviceModule(device)
                    builder.createPeerConnectionFactory()
                } finally {
                    device?.release()
                }
                factory = connectionFactory
                val events = object : PeerConnection.Observer {
                    override fun onSignalingChange(state: PeerConnection.SignalingState) = Unit
                    override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) = Unit
                    override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
                    override fun onIceCandidatesRemoved(candidates: Array<IceCandidate>) = Unit
                    override fun onAddStream(stream: MediaStream) = Unit
                    override fun onRemoveStream(stream: MediaStream) = Unit
                    override fun onDataChannel(channel: DataChannel) = Unit
                    override fun onRenegotiationNeeded() = Unit
                    override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) {
                        if (state == PeerConnection.IceGatheringState.COMPLETE) gathered.complete(Unit)
                    }
                    override fun onIceCandidate(candidate: IceCandidate) = Unit
                    override fun onConnectionChange(state: PeerConnection.PeerConnectionState) {
                        if (state == PeerConnection.PeerConnectionState.FAILED ||
                            state == PeerConnection.PeerConnectionState.DISCONNECTED ||
                            state == PeerConnection.PeerConnectionState.CLOSED
                        ) {
                            finish("Connection lost")
                        }
                    }
                }
                val configuration = PeerConnection.RTCConfiguration(emptyList()).apply {
                    sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                    bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
                    tcpCandidatePolicy = PeerConnection.TcpCandidatePolicy.DISABLED
                }
                val connection = connectionFactory.createPeerConnection(configuration, events)
                    ?: error("Peer connection creation failed")
                peer = connection
                connection.setAudioPlayout(false)
                connection.setAudioRecording(false)
                if (voice) {
                    val source = connectionFactory.createAudioSource(MediaConstraints()).also { audioSource = it }
                    val track = connectionFactory.createAudioTrack("mic", source).also { micTrack = it }
                    track.setEnabled(false)
                    connection.addTransceiver(
                        track,
                        RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.SEND_RECV),
                    )
                } else {
                    connection.addTransceiver(
                        MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO,
                        RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.SEND_ONLY),
                    )
                }
                val source = connectionFactory.createVideoSource(true).also { videoSource = it }
                source.adaptOutputFormat(size.first, size.second, VoiceControlVideoEncoderFactory.MAX_FPS)
                val track = connectionFactory.createVideoTrack("screen", source).also { videoTrack = it }
                val sender = connection.addTransceiver(
                    track,
                    RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.SEND_ONLY),
                ).sender
                VoiceControlVideoEncoderFactory.configure(sender)
                val dataChannel = connection.createDataChannel(
                    "",
                    DataChannel.Init().apply {
                        negotiated = true
                        id = 0
                    },
                )
                channel = dataChannel
                dataChannel.registerObserver(object : DataChannel.Observer {
                    override fun onBufferedAmountChange(previousAmount: Long) = Unit

                    override fun onStateChange() {
                        scope.launch {
                            if (!closed && channel?.state() == DataChannel.State.CLOSED) finish("Channel closed")
                        }
                    }

                    override fun onMessage(buffer: DataChannel.Buffer) {
                        if (buffer.binary || buffer.data.remaining() > 65536) {
                            finish("Invalid message")
                            return
                        }
                        protocol?.postEvent(Charsets.UTF_8.decode(buffer.data).toString())
                    }
                })
                stage = "Offer"
                val offer = awaitSdp { observer -> connection.createOffer(observer, MediaConstraints()) }
                    ?: error("Offer creation failed")
                awaitSdpAction { observer -> connection.setLocalDescription(observer, offer) }
                withTimeout(ICE_GATHER_TIMEOUT_MS) { gathered.await() }
                val sdp = connection.localDescription.description
                check(sdp.contains("H264/"))
                if (closed) return@launch
                stage = "Sign-in or signaling"
                val answer = withContext(Dispatchers.IO) {
                    var refresh = false
                    val signaling = SkydiveSignaling(
                        credentialProvider = { _ ->
                            runBlocking { authRepository.accessToken(forceRefresh = refresh) }
                        },
                        clock = SystemClock::elapsedRealtime,
                        budget = HANDSHAKE_BUDGET_MS,
                        cleanup = Executors.newSingleThreadExecutor(),
                    ).also { exchange = it }
                    if (closed) error("Stopped")
                    try {
                        signaling.answer(sdp, ink)
                    } catch (status: SkydiveSignaling.Status) {
                        if (status.code != 401 || closed) throw status
                        refresh = true
                        signaling.answer(sdp, ink)
                    }
                }
                if (closed) return@launch
                stage = "Answer"
                val engine = VoiceControlProtocolEngine(
                    onSend = ::send,
                    onActivate = { activateCapture() },
                    onEnd = { outcome ->
                        when (outcome) {
                            VoiceControlProtocolOutcome.FINISHED -> finish(null)
                            VoiceControlProtocolOutcome.FAILED -> finish("Session declined or interrupted")
                            VoiceControlProtocolOutcome.ACCESS_DENIED -> finish("Skydive access denied", true)
                        }
                    },
                    onDispatch = { method, params, reply -> dispatchAction(method, params, reply) },
                )
                protocol = engine
                engine.start(answer.id, task, ink)
                awaitSdpAction {
                    connection.setRemoteDescription(
                        it,
                        SessionDescription(SessionDescription.Type.ANSWER, answer.sdp),
                    )
                }
            } catch (status: SkydiveSignaling.Status) {
                Log.w(TAG, "$stage failed: HTTP ${status.code} ${status.category}")
                finish("Skydive HTTP ${status.code} ${status.category}", status.accessDenied())
            } catch (failure: Exception) {
                Log.w(TAG, "$stage failed: ${failure.javaClass.simpleName}")
                finish("$stage failed")
            }
        }
    }

    /** 等待 offer 创建结果。 */
    private suspend fun awaitSdp(block: (SdpObserver) -> Unit): SessionDescription? =
        suspendCoroutine { continuation ->
            val observer = object : SdpObserver {
                override fun onCreateSuccess(desc: SessionDescription) = continuation.resume(desc)
                override fun onCreateFailure(error: String?) = continuation.resume(null)
                override fun onSetSuccess() = Unit
                override fun onSetFailure(error: String?) = Unit
            }
            runCatching { block(observer) }.onFailure { continuation.resume(null) }
        }

    /** 等待本地或远端会话描述设置完成。 */
    private suspend fun awaitSdpAction(block: (SdpObserver) -> Unit) {
        suspendCoroutine { continuation ->
            val observer = object : SdpObserver {
                override fun onCreateSuccess(desc: SessionDescription) = Unit
                override fun onCreateFailure(error: String?) = Unit
                override fun onSetSuccess() = continuation.resume(Unit)
                override fun onSetFailure(error: String?) = continuation.resume(Unit)
            }
            runCatching { block(observer) }.onFailure { continuation.resume(Unit) }
        }
    }

    /** 启动主屏画面与语音采集。 */
    private fun activateCapture() {
        if (closed) return
        scope.launch {
            try {
                if (closed) return@launch
                val capturer: VideoCapturer = if (pipMode && targetGateway != null) {
                    // 小窗模式严格使用虚拟屏帧源，不读取主屏也不回退主屏。
                    VoiceControlPipCapturer(targetGateway)
                } else {
                    val grant = permission ?: error("Screen capture permission missing")
                    ScreenCapturerAndroid(grant, object : MediaProjection.Callback() {
                        override fun onStop() = finish(null)
                    })
                }
                val helper = SurfaceTextureHelper.create("VoiceControl-screen", egl!!.eglBaseContext)
                texture = helper
                val sink = videoSource!!.capturerObserver
                capturer.initialize(helper, context, object : CapturerObserver by sink {
                    override fun onFrameCaptured(frame: VideoFrame) {
                        if (live && !closed) sink.onFrameCaptured(frame)
                    }
                })
                capture = capturer
                live = true
                val size = captureSize()
                capturer.startCapture(size.first, size.second, VoiceControlVideoEncoderFactory.MAX_FPS)
                if (voice && !closed) {
                    peer?.setAudioRecording(true)
                    micTrack?.setEnabled(true)
                }
                main.post { if (!closed) onConnected() }
            } catch (_: Exception) {
                finish("Screen capture failed")
            }
        }
    }

    /** 处理协议动作并在本地结果确定后向协议宿主回执。 */
    private fun dispatchAction(
        method: String,
        params: JSONObject,
        reply: (Boolean) -> Unit,
    ) {
        scope.launch {
            // 授权监听与动作交付可能交错，派发前仍需拒绝失效通道。
            val outcome = if (closed || !VoiceControlPermissions.ready(pipMode)) {
                false
            } else if (pipMode) {
                val success = dispatchPipAction(method, params)
                if (success) emitPipFeedback(method, params)
                success
            } else {
                val driver = actionDriver ?: VoiceControlActionDriver(
                    displayId = { 0 },
                    generation = { 0L },
                    frameWidth = { frameWidth },
                    frameHeight = { frameHeight },
                    targetWidth = { targetWidth },
                    targetHeight = { targetHeight },
                    onFeedback = ::emitFeedback,
                ).also { actionDriver = it }
                driver.dispatch(method, params).success
            }
            main.post { if (!closed) reply(outcome) }
        }
    }

    /** 处理小窗模式动作，坐标按虚拟屏逻辑尺寸缩放到画面像素。 */
    private suspend fun dispatchPipAction(method: String, params: JSONObject): Boolean {
        val gateway = targetGateway ?: return false
        val width = frameWidth
        val height = frameHeight
        if (width <= 0 || height <= 0) return false
        val generation = params.optLong("input_window", -1)
        if (generation != 0L) return false
        val sx = gateway.displayWidth.toFloat() / width
        val sy = gateway.displayHeight.toFloat() / height
        fun scaled(keyX: String, keyY: String): Pair<Int, Int>? {
            val x = params.optInt(keyX, -1)
            val y = params.optInt(keyY, -1)
            if (x < 0 || y < 0 || x >= width || y >= height) return null
            return (x * sx).toInt() to (y * sy).toInt()
        }
        return when (method) {
            "skydive_cursor" -> true
            "click" -> scaled("x", "y")?.let { (x, y) -> gateway.tap(x, y) } ?: false
            "long_press" -> scaled("x", "y")?.let { (x, y) -> gateway.longPress(x, y) } ?: false
            "drag" -> {
                val phase = params.optString("phase")
                if (phase != "" ) return false
                val from = scaled("from_x", "from_y") ?: return false
                val to = scaled("to_x", "to_y") ?: return false
                gateway.swipe(from.first, from.second, to.first, to.second, 200L)
            }
            "scroll" -> {
                val point = scaled("x", "y") ?: return false
                val dx = params.optInt("dx", 0)
                val dy = params.optInt("dy", 0)
                if (dx == 0 && dy == 0) return false
                val fromX = (point.first - dx).coerceAtLeast(0)
                val fromY = (point.second - dy).coerceAtLeast(0)
                gateway.swipe(point.first, point.second, fromX, fromY, 200L)
            }
            "type_text" -> gateway.inputText(params.optString("text"))
            "press_key" -> gateway.pressKey(params.optString("key"))
            "skydive_label", "skydive_ink" -> true
            else -> false
        }
    }

    /** 输出成功动作的反馈标记。 */
    private fun emitFeedback(kind: VoiceControlFeedbackKind, points: List<Pair<Float, Float>>) {
        if (closed) return
        val label = when (kind) {
            VoiceControlFeedbackKind.INPUT -> "输入"
            VoiceControlFeedbackKind.SWIPE -> "滑动"
            VoiceControlFeedbackKind.BURST -> "连点"
            VoiceControlFeedbackKind.CLICK -> "点击"
        }
        AutomationActionMarkerBus.emit(
            AutomationActionMarker(
                points = points.map { (x, y) -> Offset(x, y) },
                label = "",
                kind = label,
                owner = AutomationOwner.VOICE_CONTROL,
            ),
        )
    }

    /** 输出小窗动作成功反馈，落点按虚拟屏逻辑尺寸与画面比例换算。 */
    private fun emitPipFeedback(method: String, params: JSONObject) {
        val gateway = targetGateway ?: return
        val width = frameWidth
        val height = frameHeight
        if (width <= 0 || height <= 0) return
        val sx = gateway.displayWidth.toFloat() / width
        val sy = gateway.displayHeight.toFloat() / height
        fun point(keyX: String, keyY: String): Pair<Float, Float>? {
            val x = params.optInt(keyX, -1)
            val y = params.optInt(keyY, -1)
            if (x < 0 || y < 0 || x >= width || y >= height) return null
            return x * sx to y * sy
        }
        when (method) {
            "click", "long_press" -> point("x", "y")?.let {
                emitFeedback(VoiceControlFeedbackKind.CLICK, listOf(it))
            }
            "drag" -> if (params.optString("phase") == "") {
                val from = point("from_x", "from_y") ?: return
                val to = point("to_x", "to_y") ?: return
                emitFeedback(VoiceControlFeedbackKind.SWIPE, listOf(from, to))
            }
            "type_text" -> point("x", "y")?.let {
                emitFeedback(VoiceControlFeedbackKind.INPUT, listOf(it))
            } ?: emitFeedback(VoiceControlFeedbackKind.INPUT, listOf(0f to 0f))
        }
    }

    /** 当前是否为小窗虚拟屏目标。 */
    private val pipMode: Boolean get() = targetPackage != null

    /** 读取当前采集尺寸。 */
    private fun captureSize(): Pair<Int, Int> {
        val width: Int
        val height: Int
        if (pipMode) {
            width = targetGateway?.displayWidth?.coerceAtLeast(1) ?: 1
            height = targetGateway?.displayHeight?.coerceAtLeast(1) ?: 1
        } else {
            val metrics = context.resources.displayMetrics
            width = metrics.widthPixels.coerceAtLeast(1)
            height = metrics.heightPixels.coerceAtLeast(1)
        }
        return VoiceControlVideoEncoderFactory.captureSize(width, height)
    }

    /** 关闭连接并释放全部媒体与协议资源。 */
    override fun close() {
        closed = true
        live = false
        exchange?.close()
        protocol?.close()
        scope.launch {
            actionDriver?.close()
            micTrack?.setEnabled(false)
            peer?.setAudioRecording(false)
            runCatching { capture?.stopCapture() }
            capture?.dispose()
            channel?.unregisterObserver()
            channel?.dispose()
            channel = null
            peer?.dispose()
            videoTrack?.dispose()
            micTrack?.dispose()
            audioSource?.dispose()
            videoSource?.dispose()
            texture?.dispose()
            factory?.dispose()
            egl?.release()
            worker.close()
        }
    }

    /** 一次进程内 WebRTC 原生层初始化。 */
    private object PeerRuntime {
        /** 是否已初始化。 */
        private var initialized = false

        /** 初始化 WebRTC 原生层。 */
        @Synchronized
        fun initialize(context: Context) {
            if (initialized) return
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                    .setEnableInternalTracer(false)
                    .createInitializationOptions(),
            )
            initialized = true
        }
    }
}
