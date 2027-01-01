package com.joker.defthand.core.automation.input

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import kotlinx.coroutines.isActive
import android.content.Context
import android.view.Surface
import android.view.WindowManager
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.designsystem.util.screen.ScreenMetrics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import priv.kit.core.Privilege
import priv.kit.core.command.PrivilegeCommand
import priv.kit.core.command.PrivilegeCommandEvent
import priv.kit.core.command.PrivilegeCommandProcess

/** getevent 可执行文件路径。 */
private const val GETEVENT_BINARY = "/system/bin/getevent"

/**
 * 采集进程继承启动器 PID。Binder 宿主异常退出时无法再通过远端句柄取消，
 * 因此由同一身份的监视进程检查父进程变化，仅终止本次孤立的采集进程。
 */
private val captureCommand = """
    owner=${'$'}PPID
    reader=${'$'}${'$'}
    [ "${'$'}owner" -gt 1 ] || exit 1
    (
        cd /proc/${'$'}reader || exit 1
        while read -r pid name state parent rest < stat; do
            if [ "${'$'}parent" != "${'$'}owner" ]; then
                [ "${'$'}name" = "(getevent)" ] && kill "${'$'}reader"
                break
            fi
            sleep 1
        done
    ) </dev/null >/dev/null 2>&1 &
    exec $GETEVENT_BINARY -t
""".trimIndent()

/** 查询触摸设备能力的超时时间。 */
private const val DEVICE_QUERY_TIMEOUT_MILLIS = 5_000L

/**
 * 特权触摸事件源。
 *
 * 通过特权通道运行 `getevent -t` 旁路读取内核输入设备，实时获得真实触摸采样，
 * 因此录制既不铺覆盖层、也不回注手势：目标应用直接收到原生触摸，天然零延迟且完整穿透。
 *
 * 事件来自面板原始坐标，由 [EvdevTouchDecoder] 按设备能力与屏幕旋转换算为屏幕坐标。
 * 首个上报触摸事件的设备被视为主触摸屏，其余设备（如模拟器多屏输入）的事件被忽略。
 *
 * @author Joker.X
 */
class PrivilegedTouchSource {

    private val stateLock = Any()

    private var job: Job? = null

    private var process: PrivilegeCommandProcess? = null

    private var deviceByPath: Map<String, TouchDeviceInfo> = emptyMap()

    private var decoder: EvdevTouchDecoder? = null

    private var decoderWidth = 0

    private var decoderHeight = 0

    private var decoderRotation = -1

    private var primaryPath: String? = null

    /** 各设备的事件时间锚点，用于把内核事件时钟换算到本机时钟。 */
    private val timeAnchors = EvdevTimeAnchors { System.currentTimeMillis() }

    private val lineBuffer = StringBuilder()

    /**
     * 启动触摸事件流。
     *
     * @param scope 承载读取任务的协程作用域
     * @param onFailure 采集异常结束时在调用方作用域通知服务
     * @param onPoints 每批触摸采样回调，在 IO 线程执行
     * @author Joker.X
     */
    fun start(scope: CoroutineScope, onFailure: () -> Unit, onPoints: (List<TouchPoint>) -> Unit) {
        stop()
        job = scope.launch {
            withContext(Dispatchers.IO) { run(onPoints) }
            // 采集只允许由 stop 主动取消，流自行结束表示输入不可用。
            if (isActive) onFailure()
        }
    }

    /**
     * 停止触摸事件流并释放特权进程。
     *
     * @author Joker.X
     */
    fun stop() {
        job?.cancel()
        job = null
        val running = process
        process = null
        runCatching { running?.close() }
        synchronized(stateLock) {
            lineBuffer.setLength(0)
            decoder = null
            primaryPath = null
            timeAnchors.clear()
        }
    }

    /** 运行读取任务，退出时释放特权进程。 */
    private suspend fun run(onPoints: (List<TouchPoint>) -> Unit) {
        if (!runCatching { Privilege.pingServer() }.getOrDefault(false)) {
            AppLogger.d("特权服务未连接，无法读取触摸事件")
            return
        }
        deviceByPath = runCatching { loadDevices() }
            .onFailure { AppLogger.d("查询触摸设备失败", it) }
            .getOrDefault(emptyList())
            .associateBy { it.path }
        if (deviceByPath.isEmpty()) {
            AppLogger.d("未发现可用触摸设备")
            return
        }
        // 设备枚举期间可能已经取消录制，禁止再拉起采集进程。
        currentCoroutineContext().ensureActive()
        val running = try {
            Privilege.startCommand(
                PrivilegeCommand(listOf("/system/bin/sh", "-c", captureCommand)),
                timeoutMillis = null,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            AppLogger.d("启动触摸事件流失败", e)
            return
        }
        AppLogger.d("触摸事件流已启动，候选设备数=${deviceByPath.size}")
        process = running
        try {
            currentCoroutineContext().ensureActive()
            running.stream().collect { event ->
                when (event) {
                    is PrivilegeCommandEvent.Stdout -> feed(event.bytes, onPoints)
                    is PrivilegeCommandEvent.Stderr -> {
                        val text = String(event.bytes, Charsets.UTF_8).trim()
                        if (text.isNotEmpty()) AppLogger.d("触摸事件流错误: $text")
                    }

                    is PrivilegeCommandEvent.Exited -> AppLogger.d("触摸事件流已退出: ${event.exitCode}")
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            AppLogger.d("读取触摸事件流失败", e)
        } finally {
            runCatching { running.close() }
            if (process === running) process = null
        }
    }

    /** 查询具备多点坐标轴的触摸设备。 */
    private suspend fun loadDevices(): List<TouchDeviceInfo> {
        val query = Privilege.startCommand(
            PrivilegeCommand(listOf(GETEVENT_BINARY, "-pl")),
            timeoutMillis = DEVICE_QUERY_TIMEOUT_MILLIS,
        )
        val result = try {
            query.awaitResult()
        } finally {
            runCatching { query.close() }
        }
        return EvdevOutputParser.parseDevices(String(result.stdout, Charsets.UTF_8))
    }

    /** 把标准输出字节按行切分后解析。 */
    private fun feed(bytes: ByteArray, onPoints: (List<TouchPoint>) -> Unit) {
        val text = String(bytes, Charsets.UTF_8)
        synchronized(stateLock) {
            lineBuffer.append(text)
            while (true) {
                val index = lineBuffer.indexOf("\n")
                if (index < 0) break
                val line = lineBuffer.substring(0, index)
                lineBuffer.delete(0, index + 1)
                handleLine(line, onPoints)
            }
            // 异常情况下避免缓冲无限增长
            if (lineBuffer.length > MAX_LINE_BUFFER_LENGTH) lineBuffer.setLength(0)
        }
    }

    /** 解析单行事件并输出触摸采样。 */
    private fun handleLine(line: String, onPoints: (List<TouchPoint>) -> Unit) {
        val parsed = EvdevOutputParser.parseEventLine(line) ?: return
        val path = parsed.devicePath
        // 先按设备过滤再做时间换算：其他输入设备的事件不能进入主设备的时间锚点，
        // 否则其陈旧或不同起点的时钟会把锚点拉偏，使主设备下一帧产生巨大跳变
        if (path != null) {
            if (primaryPath != null && primaryPath != path) return
            if (primaryPath == null) {
                // 只有实际上报触摸坐标的设备才被锁定为主触摸屏
                if (parsed.type != EvdevTouchDecoder.EV_ABS) return
                primaryPath = path
                AppLogger.d("锁定主触摸设备: $path")
            }
        }
        val deviceKey = path ?: primaryPath ?: return
        val device = deviceByPath[deviceKey] ?: return
        // 内核事件时钟与本机时钟起点不同，按设备各自的锚点换算，保证时长与等待时间一致
        val event = parsed.copy(timeMillis = timeAnchors.toLocal(deviceKey, parsed.timeMillis))
        val size = ScreenMetrics.getScreenSize()
        if (size.width <= 0 || size.height <= 0) return
        val rotation = currentRotation()
        if (decoder == null || decoderWidth != size.width || decoderHeight != size.height ||
            decoderRotation != rotation
        ) {
            decoder = EvdevTouchDecoder(size.width, size.height, rotation)
            decoderWidth = size.width
            decoderHeight = size.height
            decoderRotation = rotation
        }
        val points = decoder?.decode(event, device) ?: return
        if (points.isNotEmpty()) onPoints(points)
    }

    /** 读取当前屏幕旋转方向。 */
    private fun currentRotation(): Int = runCatching {        val manager = AppRuntimeContext.application
            .getSystemService(Context.WINDOW_SERVICE) as WindowManager
        @Suppress("DEPRECATION")
        manager.defaultDisplay.rotation
    }.getOrDefault(Surface.ROTATION_0)

    companion object {
        /** 单行缓冲上限，防止异常输出撑爆内存。 */
        private const val MAX_LINE_BUFFER_LENGTH = 16 * 1024
    }
}
