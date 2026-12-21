package com.joker.defthand.feature.voicecontrol.impl.runtime.protocol

import org.json.JSONArray
import org.json.JSONObject

/**
 * Skydive 桌面命令解码与手势键盘映射。
 *
 * 只在本地解析线上命令结构，不直接触发设备动作。
 * @author Joker.X
 */
internal object SkydiveDecoder {

    /** 桌面热键名称到修饰键组合的映射。 */
    private val shortcuts = mapOf(
        "select_all" to "ctrl+a",
        "undo" to "ctrl+z",
        "redo" to "ctrl+shift+z",
        "copy" to "ctrl+c",
        "cut" to "ctrl+x",
        "paste" to "ctrl+v",
    )

    /** 允许携带修饰键的按键正则。 */
    private val SINGLE_LETTER = Regex("""^[a-z]$""", RegexOption.IGNORE_CASE)

    /** 桌面命令按键名称正则。 */
    private val DESKTOP_KEY = Regex("""^[A-Za-z0-9_+]+$""")

    /** 单字符字母数字输入正则。 */
    private val CHARACTER_KEY = Regex("""^[A-Za-z0-9]$""")

    /** 数字坐标移动指令正则。 */
    private val MOVE_PATTERN = Regex("""^move\s*(\d+),(\d+)$""")

    /** 按键指令正则。 */
    private val KEY_PATTERN = Regex("""^key ([A-Za-z0-9_+]+)$""")

    /** 拖拽指令正则。 */
    private val DRAG_PATTERN = Regex("""^drag (\d+),(\d+)$""")

    /** 滚轮指令正则。 */
    private val SCROLL_PATTERN = Regex("""^scroll\s*(-?\d+)(?:,(-?\d+))?$""")

    /** 画笔工具正则。 */
    private val PEN_TOOL = Regex("""^pen[2-7]?$""")

    /** 标注坐标点正则。 */
    private val INK_POINT = Regex("""^(\d{1,5}),(\d{1,5})$""")

    /** 标注颜色正则。 */
    private val INK_COLOR = Regex("""^(#[0-9a-fA-F]{6}|[A-Za-z]{1,16})$""")

    /** 方向键名称正则。 */
    private val ARROW_PATTERN = Regex("""^(left|right|up|down)$""")

    /** 修饰键前后缀正则。 */
    private val MODIFIER_AFFIX = Regex("""^(left|right)_?|_?(left|right)$""")

    /** 方向键前后缀正则。 */
    private val ARROW_AFFIX = Regex("""^arrow_?|_?arrow$""")

    /** 正向删除键正则。 */
    private val FORWARD_DELETE = Regex("""^forward_?delete$""")

    /**
     * 解析指针坐标轴。
     *
     * @param value 轴对象，包含绝对坐标或相对偏移
     * @param origin 当前指针坐标
     * @return 解析后的非负安全整数坐标
     */
    fun axis(value: Any?, origin: Double?): Long {
        val obj = value as? JSONObject
        val absolute = if (obj == null) JsUndefined else obj.raw("absolute")
        val relative = if (obj == null) JsUndefined else obj.raw("relative")
        val absoluteValue = jsSafeLong(absolute)
        if (absoluteValue != null && absoluteValue >= 0 && relative === JsUndefined) return absoluteValue
        val relativeValue = jsSafeLong(relative)
        if (relativeValue != null && absolute === JsUndefined && origin != null) {
            val position = origin + relativeValue.toDouble()
            val positionValue = jsSafeLong(position)
            if (positionValue != null && positionValue >= 0) return positionValue
        }
        throw SkydiveInvalidCommand("Invalid or unanchored move axis")
    }

    /**
     * 解析标注命令。
     *
     * @param command 标注命令对象
     * @param frame 标注所在画面
     * @return 标注 RPC 参数，包含坐标、颜色、尺寸与文本
     */
    fun desktopInk(command: JSONObject, frame: SkydivePicture): JSONObject {
        if (command.raw("type") == "computer.annotations.clear") {
            return JSONObject().put("clear", true)
        }
        val tool = command.raw("tool")
        val writing = tool == "text1"
        val pen = tool is String && PEN_TOOL.matches(tool)
        val gesture = command.raw("gesture")
        val gestureInvalid = gesture !== JsUndefined && gesture != null && gesture != "stroke"
        val points = command.raw("points") as? JSONArray
        val text = command.raw("text")
        val size = command.raw("size")
        val sizePresent = size !== JsUndefined && size != null
        val sizeInvalid = sizePresent && (!jsFinite(size) || (size as Number).toDouble() <= 0.0)
        if ((!writing && !pen) || gestureInvalid || points == null || points.length() == 0 ||
            points.length() > 4096 || sizeInvalid
        ) {
            throw SkydiveInvalidCommand("Unsupported ink")
        }
        if (writing && (text !is String || text.trim().isEmpty() || text.length > 8192 || points.length() != 1)) {
            throw SkydiveInvalidCommand("Invalid ink text")
        }
        val xy = JSONArray()
        for (index in 0 until points.length()) {
            val value = points.opt(index)
            val match = (if (value is String) INK_POINT.matchEntire(value) else null)
                ?: throw SkydiveInvalidCommand("Invalid ink point")
            val x = match.groupValues[1].toInt()
            val y = match.groupValues[2].toInt()
            if (x >= frame.width || y >= frame.height) throw SkydiveInvalidCommand("Invalid ink point")
            xy.put(x)
            xy.put(y)
        }
        val color = command.raw("color")
        val tint = if (color is String && INK_COLOR.matches(color)) color else if (writing) "white" else "blue"
        val resolvedSize = if (sizePresent) (size as Number).toDouble() else if (writing) 24.0 else 4.0
        val result = JSONObject()
        result.put("xy", xy)
        result.put("color", tint)
        result.put("size", jsNumberValue(resolvedSize))
        if (writing) result.put("text", text as String)
        return result
    }

    /**
     * 归一化单个修饰键名称。
     *
     * @param key 原始修饰键名称
     * @return shift、option、ctrl 或 cmd，无法识别时返回 null
     */
    fun modifier(key: Any?): String? {
        if (key !is String) return null
        var name = key.lowercase()
        val match = MODIFIER_AFFIX.find(name)
        if (match != null) name = name.removeRange(match.range)
        return when (name) {
            "shift" -> "shift"
            "alt", "option" -> "option"
            "ctrl", "control" -> "ctrl"
            "cmd", "command", "meta", "super" -> "cmd"
            else -> null
        }
    }

    /**
     * 将按键组合转换为 Android 键名。
     *
     * @param raw 原始按键组合字符串
     * @param held 当前按住的虚拟修饰键
     * @return Android 键名，无法转换时返回 null
     */
    fun chord(raw: String, held: List<String>): String? {
        val parts = raw.lowercase().split("+")
        val key = parts.last()
        val modifierParts = parts.subList(0, parts.size - 1)
        val mods = LinkedHashSet<String?>()
        mods.addAll(held)
        for (part in modifierParts) mods.add(modifier(part))
        if (mods.contains(null) || mods.size != held.size + modifierParts.size) return null
        val shift = if (mods.remove("shift")) "shift+" else ""
        if (mods.size > 1) return null
        val mod = mods.firstOrNull()
        if (mod == "ctrl" || mod == "cmd") {
            if (key == "z") return "ctrl+" + shift + "z"
            if (shift.isEmpty() && Regex("""^[acxv]$""").matches(key)) return "ctrl+" + key
            if (shift.isEmpty() && key == "y") return "ctrl+shift+z"
        }
        if (mod == null && shift.isEmpty()) {
            if (key == "backspace" || key == "delete") return "BackSpace"
            if (FORWARD_DELETE.matches(key)) return "Delete"
        }
        val directionMatch = ARROW_AFFIX.find(key)
        val direction = if (directionMatch == null) key else key.removeRange(directionMatch.range)
        val arrow = if (ARROW_PATTERN.matches(direction)) direction else null
        if (arrow != null && mod == "cmd") {
            val edge = if (arrow == "left" || arrow == "up") "Home" else "End"
            return (if (arrow == "up" || arrow == "down") "ctrl+" else "") + shift + edge
        }
        if (mod == "option" && arrow != "left" && arrow != "right") return null
        val motion = arrow ?: if (key == "home" || key == "end") key else null
        if (motion == null || mod == "cmd") return null
        return (if (mod != null) "ctrl+" else "") + shift + motion.substring(0, 1).uppercase() + motion.substring(1)
    }

    /**
     * 解析编辑器按键或修饰键变更命令。
     *
     * @param body 原始命令对象
     * @param held 当前按住的虚拟修饰键
     * @return 按键或修饰键变化结果，无需处理返回 null
     */
    fun editorKey(body: JSONObject, held: List<String>): SkydiveEditorKey? {
        val type = body.raw("type")
        val name = body.raw("name")
        val key = body.raw("key")
        val character = body.raw("character")
        val button = body.raw("button")
        val keyProvided = key !== JsUndefined && key != null
        val characterProvided = character !== JsUndefined && character != null
        val nameProvided = name !== JsUndefined && name != null
        val buttonProvided = button !== JsUndefined && button != null
        if ((type == "computer.press" || type == "computer.hotkey") &&
            (buttonProvided || if (type == "computer.hotkey") keyProvided || characterProvided else nameProvided)
        ) {
            throw SkydiveInvalidCommand("Ambiguous key command")
        }
        if (type == "computer.hold" || (held.isNotEmpty() && type == "computer.release")) {
            if (buttonProvided || characterProvided) throw SkydiveInvalidCommand("Ambiguous key change")
            if (type == "computer.release" && !keyProvided) return SkydiveEditorKey(held = emptyList())
            val value = modifier(key)
            if (value == null || held.contains(value) != (type == "computer.release")) {
                throw SkydiveInvalidCommand("Invalid modifier transition")
            }
            val next = if (type == "computer.hold") held + value else held.filter { it != value }
            return SkydiveEditorKey(held = next)
        }
        if (type == "computer.press" && (keyProvided != characterProvided) && !buttonProvided) {
            if (held.isEmpty() && key is String && key.lowercase() == "alt+left") return null
            val value = if (keyProvided) key else character
            if (value is String && (keyProvided || SINGLE_LETTER.matches(value))) {
                val mapped = chord(value, held)
                if (mapped != null) return SkydiveEditorKey(key = mapped)
            }
            if (key is String && key.contains("+")) throw SkydiveInvalidCommand("Unsupported keyboard chord")
        }
        if (held.isNotEmpty()) throw SkydiveInvalidCommand("Unsupported input while holding a modifier")
        if (type == "computer.hotkey" && name is String) {
            val shortcut = shortcuts[name]
            if (shortcut != null) return SkydiveEditorKey(key = shortcut)
        }
        return null
    }

    /**
     * 解码桌面结构化命令为文本指令。
     *
     * @param command 桌面命令对象
     * @param cursor 当前指针位置
     * @param frame 当前画面
     * @return 文本指令或空操作结果
     */
    fun desktopCommand(command: JSONObject, cursor: SkydivePoint?, frame: SkydivePicture?): SkydiveDesktopCommand {
        return when (command.raw("type")) {
            "computer.move" -> {
                val x = axis(command.raw("x"), cursor?.x)
                val y = axis(command.raw("y"), cursor?.y)
                SkydiveDesktopCommand(command = "move " + x + "," + y)
            }
            "computer.click" -> {
                val x = command.raw("x")
                val y = command.raw("y")
                val button = command.raw("button")
                if (x === JsUndefined && y === JsUndefined && (button == "left" || button == "right")) {
                    SkydiveDesktopCommand(command = if (button == "right") "rightclick" else "click")
                } else {
                    throw SkydiveInvalidCommand("Unsupported or invalid desktop command")
                }
            }
            "computer.press" -> {
                val key = command.raw("key")
                val character = command.raw("character")
                val keyNull = key === JsUndefined || key == null
                if (keyNull && character is String && CHARACTER_KEY.matches(character)) {
                    SkydiveDesktopCommand(command = "key " + character)
                } else {
                    val characterNull = character === JsUndefined || character == null
                    if (!characterNull || key !is String || !DESKTOP_KEY.matches(key)) {
                        throw SkydiveInvalidCommand("Unsupported or invalid desktop command")
                    }
                    SkydiveDesktopCommand(command = "key " + key)
                }
            }
            "computer.scroll" -> {
                val dx = jsSafeLong(command.raw("dx"))
                val dy = jsSafeLong(command.raw("dy"))
                if (dx == null || dy == null) throw SkydiveInvalidCommand("Unsupported or invalid desktop command")
                if (dx == 0L && dy == 0L) {
                    SkydiveDesktopCommand(noop = true)
                } else {
                    val pictureFrame = frame ?: throw SkydiveException("Cannot read frame")
                    val scale = Math.max(
                        1.0,
                        Math.max(
                            Math.abs(dx.toDouble()) / (pictureFrame.width - 1),
                            Math.abs(dy.toDouble()) / (pictureFrame.height - 1),
                        ),
                    )
                    SkydiveDesktopCommand(
                        command = "scroll " + Math.round(dy.toDouble() / scale) + "," + Math.round(dx.toDouble() / scale),
                    )
                }
            }
            else -> throw SkydiveInvalidCommand("Unsupported or invalid desktop command")
        }
    }

    /**
     * 校验并解析画面内坐标。
     *
     * @param x 横坐标
     * @param y 纵坐标
     * @param frame 当前画面
     * @return 画面内坐标
     */
    fun point(x: Any?, y: Any?, frame: SkydivePicture?): SkydivePoint {
        val xd = jsNumber(x)
        val yd = jsNumber(y)
        if (xd == null || yd == null || !xd.isFinite() || !yd.isFinite()) {
            throw SkydiveInvalidCommand("Point outside picture")
        }
        if (frame == null || xd < 0 || yd < 0 || xd >= frame.width || yd >= frame.height) {
            throw SkydiveInvalidCommand("Point outside picture")
        }
        return SkydivePoint(xd, yd)
    }

    /**
     * 解码文本指令为设备动作参数。
     *
     * @param command 文本指令
     * @param cursor 当前指针位置
     * @param frame 当前画面
     * @param wheel 是否支持滚轮动作
     * @return 光标移动或设备方法调用
     */
    fun action(command: Any?, cursor: SkydivePoint?, frame: SkydivePicture?, wheel: Boolean): SkydiveAction {
        if (command !is String || command.length > 8192 || command.any { it == 13.toChar() || it == 10.toChar() }) {
            throw SkydiveInvalidCommand("Invalid command")
        }
        MOVE_PATTERN.matchEntire(command)?.let { match ->
            return SkydiveAction.CursorOnly(point(match.groupValues[1].toDouble(), match.groupValues[2].toDouble(), frame))
        }
        if (command.startsWith("text ") && command.length > 5) {
            return SkydiveAction.Method("type_text", JSONObject().put("text", command.substring(5)))
        }
        KEY_PATTERN.matchEntire(command)?.let { match ->
            return SkydiveAction.Method("press_key", JSONObject().put("key", match.groupValues[1]))
        }
        val current = cursor ?: throw SkydiveInvalidCommand("Move inside the picture before using the pointer")
        if (command == "click" || command == "rightclick") {
            return SkydiveAction.Method(
                "click",
                JSONObject()
                    .put("x", jsNumberValue(current.x))
                    .put("y", jsNumberValue(current.y))
                    .put("mouse_button", if (command == "click") "left" else "right"),
            )
        }
        DRAG_PATTERN.matchEntire(command)?.let { match ->
            val end = point(match.groupValues[1].toDouble(), match.groupValues[2].toDouble(), frame)
            return SkydiveAction.Method(
                "drag",
                JSONObject()
                    .put("from_x", jsNumberValue(current.x))
                    .put("from_y", jsNumberValue(current.y))
                    .put("to_x", jsNumberValue(end.x))
                    .put("to_y", jsNumberValue(end.y)),
                cursor = end,
            )
        }
        SCROLL_PATTERN.matchEntire(command)?.let { match ->
            val dy = match.groupValues[1].toDouble()
            val dx = if (match.groupValues[2].isEmpty()) 0.0 else match.groupValues[2].toDouble()
            val pictureFrame = frame ?: throw SkydiveException("Cannot read frame")
            if ((dx == 0.0 && dy == 0.0) || Math.abs(dx) >= pictureFrame.width || Math.abs(dy) >= pictureFrame.height) {
                throw SkydiveInvalidCommand("Invalid scroll distance")
            }
            if (wheel) {
                return SkydiveAction.Method(
                    "skydive_scroll",
                    JSONObject()
                        .put("x", jsNumberValue(current.x))
                        .put("y", jsNumberValue(current.y))
                        .put("dx", jsNumberValue(dx))
                        .put("dy", jsNumberValue(dy)),
                )
            }
            fun start(position: Double, delta: Double, size: Double): Double =
                Math.max(0.0, Math.max(-delta, Math.min(position, size - 1 - delta)))
            val x = start(current.x, dx, pictureFrame.width)
            val y = start(current.y, dy, pictureFrame.height)
            return SkydiveAction.Method(
                "drag",
                JSONObject()
                    .put("from_x", jsNumberValue(x))
                    .put("from_y", jsNumberValue(y))
                    .put("to_x", jsNumberValue(x + dx))
                    .put("to_y", jsNumberValue(y + dy)),
            )
        }
        throw SkydiveInvalidCommand("Unsupported Skydive command")
    }
}
