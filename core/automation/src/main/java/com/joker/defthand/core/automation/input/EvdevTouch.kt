package com.joker.defthand.core.automation.input

import android.view.Surface
import androidx.compose.ui.geometry.Offset

/**
 * 触摸相位。
 *
 * @author Joker.X
 */
enum class TouchPhase {
    /** 手指按下。 */
    DOWN,

    /** 手指移动。 */
    MOVE,

    /** 手指抬起。 */
    UP,
}

/**
 * 屏幕坐标下的一次触摸采样。
 *
 * @param pointerId 触点标识，同一次按压期间保持不变
 * @param x 屏幕横坐标
 * @param y 屏幕纵坐标
 * @param phase 触摸相位
 * @param timeMillis 事件时间（与 SystemClock.uptimeMillis 同源）
 * @author Joker.X
 */
data class TouchPoint(
    val pointerId: Int,
    val x: Float,
    val y: Float,
    val phase: TouchPhase,
    val timeMillis: Long,
)

/**
 * evdev 触摸设备信息。
 *
 * @param deviceId 内核输入设备序号，与 getevent 的 `add device N` 一致
 * @param path 设备节点路径
 * @param name 设备名称
 * @param maxX 横轴原始最大值
 * @param maxY 纵轴原始最大值
 * @author Joker.X
 */
data class TouchDeviceInfo(
    val deviceId: Int,
    val path: String,
    val name: String,
    val maxX: Int,
    val maxY: Int,
)

/**
 * 一条原始 evdev 事件。
 *
 * @param devicePath 事件来源设备节点，单设备采集时为空
 * @param type 事件类型
 * @param code 事件编码
 * @param value 事件值
 * @param timeMillis 事件时间（毫秒）
 * @author Joker.X
 */
internal data class EvdevEvent(
    val devicePath: String?,
    val type: Int,
    val code: Int,
    val value: Int,
    val timeMillis: Long,
)

/**
 * getevent 输出解析。
 *
 * 只解析 `getevent -pl` 的设备清单与 `getevent -t` 的事件行，不依赖本地化文本。
 *
 * @author Joker.X
 */
internal object EvdevOutputParser {

    /** 设备清单行：`add device 7: /dev/input/event0`。 */
    private val deviceLine = Regex("""^add device (\d+): (\S+)$""")

    /** 设备名称行：`  name:     "virtio_input_multi_touch_1"`。 */
    private val nameLine = Regex("""^\s*name:\s*"(.*)"$""")

    /** 坐标轴能力行：`ABS_MT_POSITION_X : value 0, min 0, max 32767, fuzz 0, ...`。 */
    private val axisLine = Regex("""^\s*(ABS_[A-Z0-9_]+)\s*:\s*value\s+-?\d+,\s*min\s+-?\d+,\s*max\s+(\d+)""")

    /** 事件行：`[     480.910010] /dev/input/event0: 0003 0039 00000001`。 */
    private val eventLine = Regex(
        """^\[\s*(\d+)\.(\d+)\]\s*(?:(\S+):\s*)?([0-9a-fA-F]{1,4})\s+([0-9a-fA-F]{1,4})\s+([0-9a-fA-F]{1,8})\s*$""",
    )

    /**
     * 解析设备清单，只保留同时具备横纵多点坐标轴的触摸设备。
     *
     * @param text `getevent -pl` 的完整输出
     * @return 触摸设备列表
     * @author Joker.X
     */
    fun parseDevices(text: String): List<TouchDeviceInfo> {
        val result = mutableListOf<TouchDeviceInfo>()
        var deviceId = -1
        var path: String? = null
        var name = ""
        var maxX = 0
        var maxY = 0

        fun flush() {
            val currentPath = path
            if (currentPath != null && maxX > 0 && maxY > 0) {
                result += TouchDeviceInfo(deviceId, currentPath, name, maxX, maxY)
            }
            deviceId = -1
            path = null
            name = ""
            maxX = 0
            maxY = 0
        }

        text.lineSequence().forEach { raw ->
            val line = raw.trimEnd()
            val deviceMatch = deviceLine.matchEntire(line)
            if (deviceMatch != null) {
                flush()
                deviceId = deviceMatch.groupValues[1].toIntOrNull() ?: -1
                path = deviceMatch.groupValues[2]
                return@forEach
            }
            if (path == null) return@forEach
            nameLine.matchEntire(line)?.let { name = it.groupValues[1] }
            val axisMatch = axisLine.find(line) ?: return@forEach
            val axis = axisMatch.groupValues[1]
            val max = axisMatch.groupValues[2].toIntOrNull() ?: 0
            when (axis) {
                "ABS_MT_POSITION_X" -> maxX = max
                "ABS_MT_POSITION_Y" -> maxY = max
            }
        }
        flush()
        return result
    }

    /**
     * 解析一条事件行。
     *
     * @param line 事件行文本
     * @return 解析结果，非事件行时为 null
     * @author Joker.X
     */
    fun parseEventLine(line: String): EvdevEvent? {
        val match = eventLine.matchEntire(line.trimEnd()) ?: return null
        val seconds = match.groupValues[1].toLongOrNull() ?: return null
        val fraction = match.groupValues[2].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
        val path = match.groupValues[3].ifEmpty { null }
        val type = match.groupValues[4].toIntOrNull(16) ?: return null
        val code = match.groupValues[5].toIntOrNull(16) ?: return null
        val value = match.groupValues[6].toLongOrNull(16)?.toInt() ?: return null
        return EvdevEvent(path, type, code, value, seconds * 1000 + fraction)
    }
}

/**
 * 多点触摸协议 B 解码器。
 *
 * 按 slot 维护触点状态，在 SYN_REPORT 时输出按下、移动与抬起采样，坐标同时换算为屏幕坐标。
 *
 * @param screenWidth 当前屏幕宽度，用于坐标换算
 * @param screenHeight 当前屏幕高度，用于坐标换算
 * @param rotation 当前屏幕旋转方向，取 Surface.ROTATION_*
 * @author Joker.X
 */
internal class EvdevTouchDecoder(
    private val screenWidth: Int,
    private val screenHeight: Int,
    private val rotation: Int,
) {

    private val slotTracked = HashSet<Int>()
    private val slotIdentifier = HashMap<Int, Int>()
    private val slotX = HashMap<Int, Int>()
    private val slotY = HashMap<Int, Int>()
    private val slotChanged = LinkedHashSet<Int>()
    private val slotDown = HashSet<Int>()
    private val slotUp = HashSet<Int>()

    private var currentSlot = 0

    /**
     * 消费一条事件，返回本次 SYN_REPORT 输出的采样点。
     *
     * @param event 原始事件
     * @param device 事件来源设备
     * @return 屏幕坐标下的触摸采样，非同步点时为 null
     * @author Joker.X
     */
    fun decode(event: EvdevEvent, device: TouchDeviceInfo): List<TouchPoint>? {
        when (event.type) {
            EV_ABS -> handleAbs(event)
            EV_SYN -> if (event.code == SYN_REPORT) return flush(event.timeMillis, device)
            EV_KEY -> if (event.code == BTN_TOUCH) handleButton(event)
        }
        return null
    }

    /** 处理绝对坐标事件。 */
    private fun handleAbs(event: EvdevEvent) {
        when (event.code) {
            ABS_MT_SLOT -> currentSlot = event.value
            ABS_MT_TRACKING_ID -> {
                val slot = currentSlot
                slotChanged += slot
                if (event.value == -1) {
                    slotUp += slot
                    slotDown -= slot
                } else {
                    // 新触点按下：起点坐标随后续坐标事件补齐
                    slotIdentifier[slot] = event.value
                    slotTracked += slot
                    slotDown += slot
                }
            }

            ABS_MT_POSITION_X -> {
                slotX[currentSlot] = event.value
                slotChanged += currentSlot
            }

            ABS_MT_POSITION_Y -> {
                slotY[currentSlot] = event.value
                slotChanged += currentSlot
            }
        }
    }

    /** 处理 BTN_TOUCH，兼容仅上报该按键的旧式触摸设备。 */
    private fun handleButton(event: EvdevEvent) {
        if (event.value == 0) {
            if (slotTracked.isNotEmpty()) {
                slotUp += currentSlot
                slotDown -= currentSlot
                slotChanged += currentSlot
            }
        } else if (slotTracked.isEmpty()) {
            slotTracked += currentSlot
            slotIdentifier[currentSlot] = currentSlot
            slotDown += currentSlot
            slotChanged += currentSlot
        }
    }

    /** 在同步点输出本轮采样并清理暂存状态。 */
    private fun flush(timeMillis: Long, device: TouchDeviceInfo): List<TouchPoint> {
        if (slotChanged.isEmpty()) return emptyList()
        val points = ArrayList<TouchPoint>(slotChanged.size)
        slotChanged.sorted().forEach { slot ->
            val x = slotX[slot]
            val y = slotY[slot]
            val identifier = slotIdentifier[slot]
            val phase = when {
                slotUp.contains(slot) -> TouchPhase.UP
                slotDown.contains(slot) -> TouchPhase.DOWN
                slotTracked.contains(slot) -> TouchPhase.MOVE
                else -> null
            }
            if (phase != null && x != null && y != null && identifier != null) {
                val mapped = TouchCoordinateMapper.map(x, y, device, screenWidth, screenHeight, rotation)
                points += TouchPoint(identifier, mapped.x, mapped.y, phase, timeMillis)
            }
            if (slotUp.contains(slot)) {
                slotTracked -= slot
                slotIdentifier -= slot
                // 保留最后坐标：触摸控制器只上报发生变化的坐标轴，
                // 若在抬起时清除，下一次按压若某轴未变化就会因缺坐标被丢弃
            }
        }
        slotChanged.clear()
        slotDown.clear()
        slotUp.clear()
        return points
    }

    companion object {
        /** EV_SYN。 */
        const val EV_SYN = 0x00

        /** EV_KEY。 */
        const val EV_KEY = 0x01

        /** EV_ABS。 */
        const val EV_ABS = 0x03

        /** SYN_REPORT。 */
        const val SYN_REPORT = 0x00

        /** ABS_MT_SLOT。 */
        const val ABS_MT_SLOT = 0x2f

        /** ABS_MT_POSITION_X。 */
        const val ABS_MT_POSITION_X = 0x35

        /** ABS_MT_POSITION_Y。 */
        const val ABS_MT_POSITION_Y = 0x36

        /** ABS_MT_TRACKING_ID。 */
        const val ABS_MT_TRACKING_ID = 0x39

        /** BTN_TOUCH。 */
        const val BTN_TOUCH = 0x14a
    }
}

/**
 * 设备事件时间锚点表。
 *
 * 内核事件时间与事件来源设备绑定，且同设备内只增不减；这里按设备分别建立锚点做线性平移，
 * 不同设备的时钟不会互相污染。同一设备出现时间回退（读到陈旧或乱序事件）时保持上次输出时间不前进，
 * 避免时间轴跳变导致录制出超长手势或超长等待。
 *
 * @param localClock 建立锚点与换算所用的本机时钟
 * @author Joker.X
 */
internal class EvdevTimeAnchors(private val localClock: () -> Long) {

    /**
     * 单个设备的时间锚点。
     *
     * @param deviceMillis 建立锚点时的内核事件时间
     * @param localMillis 建立锚点时的本机时间
     */
    private class Clock(val deviceMillis: Long, val localMillis: Long) {
        /** 最近一次输出的本机时间。 */
        var lastLocalMillis: Long = localMillis
    }

    private val clocks = HashMap<String, Clock>()

    /**
     * 把指定设备的内核事件时间换算为本机时间。
     *
     * @param deviceKey 设备标识
     * @param deviceMillis 内核事件时间
     * @return 本机时钟下的时间，永不超过该设备上一次的输出
     * @author Joker.X
     */
    fun toLocal(deviceKey: String, deviceMillis: Long): Long {
        val clock = clocks[deviceKey]
        if (clock == null) {
            val created = Clock(deviceMillis, localClock())
            clocks[deviceKey] = created
            return created.localMillis
        }
        val local = clock.localMillis + (deviceMillis - clock.deviceMillis)
        val clamped = local.coerceAtLeast(clock.lastLocalMillis)
        clock.lastLocalMillis = clamped
        return clamped
    }

    /** 清空全部锚点。 */
    fun clear() {
        clocks.clear()
    }
}

/**
 * 触摸坐标换算。
 *
 * 触摸设备按面板原始坐标上报，这里按轴向最大值归一化后再依据当前屏幕旋转映射到屏幕坐标。
 *
 * @author Joker.X
 */
internal object TouchCoordinateMapper {

    /**
     * 把原始坐标换算为屏幕坐标。
     *
     * @param rawX 原始横坐标
     * @param rawY 原始纵坐标
     * @param device 设备能力
     * @param screenWidth 当前屏幕宽度
     * @param screenHeight 当前屏幕高度
     * @param rotation 当前屏幕旋转方向
     * @return 屏幕坐标
     * @author Joker.X
     */
    fun map(
        rawX: Int,
        rawY: Int,
        device: TouchDeviceInfo,
        screenWidth: Int,
        screenHeight: Int,
        rotation: Int,
    ): Offset {
        val nx = (rawX.toFloat() / device.maxX.coerceAtLeast(1)).coerceIn(0f, 1f)
        val ny = (rawY.toFloat() / device.maxY.coerceAtLeast(1)).coerceIn(0f, 1f)
        val width = screenWidth.toFloat()
        val height = screenHeight.toFloat()
        return when (rotation) {
            // 竖屏面板旋转到横屏时，面板坐标系相对屏幕坐标系旋转 90 度
            Surface.ROTATION_90 -> Offset(ny * width, (1f - nx) * height)
            Surface.ROTATION_180 -> Offset((1f - nx) * width, (1f - ny) * height)
            Surface.ROTATION_270 -> Offset((1f - ny) * width, nx * height)
            else -> Offset(nx * width, ny * height)
        }
    }
}
