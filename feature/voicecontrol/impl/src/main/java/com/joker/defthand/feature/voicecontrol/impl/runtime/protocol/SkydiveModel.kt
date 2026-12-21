package com.joker.defthand.feature.voicecontrol.impl.runtime.protocol

import org.json.JSONObject

/**
 * 画面像素坐标。
 *
 * 采用普通类保留对象引用同一性，用于校验双击动作的光标未被替换。
 *
 * @property x 横坐标
 * @property y 纵坐标
 * @author Joker.X
 */
internal class SkydivePoint(val x: Double, val y: Double)

/**
 * 已发布的画面信息。
 *
 * @property frameId 本地查看器使用的画面序号
 * @property deviceFrame 设备画面标识
 * @property width 画面宽度
 * @property height 画面高度
 * @property inputWindow 输入窗口标识，可能为缺失哨兵、null 或数值
 * @author Joker.X
 */
internal data class SkydivePicture(
    val frameId: Long,
    val deviceFrame: Long,
    val width: Double,
    val height: Double,
    val inputWindow: Any?,
) {

    /**
     * 读取安全整数输入窗口。
     * @return 输入窗口安全整数，非法时为 null
     */
    fun safeInputWindow(): Long? = jsSafeLong(inputWindow)
}

/**
 * 编辑器按键解码结果。
 *
 * @property key 解码后的按键
 * @property held 虚拟修饰键集合，null 表示非修饰键变更
 * @author Joker.X
 */
internal data class SkydiveEditorKey(
    val key: String? = null,
    val held: List<String>? = null,
)

/**
 * 桌面指令解码结果。
 *
 * @property command 文本指令
 * @property noop 是否为空操作
 * @author Joker.X
 */
internal data class SkydiveDesktopCommand(
    val command: String? = null,
    val noop: Boolean = false,
)

/**
 * 桌面指令动作。
 * @author Joker.X
 */
internal sealed interface SkydiveAction {

    /**
     * 仅更新光标。
     * @property point 目标坐标
     * @author Joker.X
     */
    data class CursorOnly(val point: SkydivePoint) : SkydiveAction

    /**
     * 调用设备动作。
     * @property method 动作方法名
     * @property params 动作参数
     * @property cursor 动作完成后的光标位置
     * @author Joker.X
     */
    data class Method(
        val method: String,
        val params: JSONObject,
        val cursor: SkydivePoint? = null,
    ) : SkydiveAction
}

/**
 * 待配对的双击信息。
 *
 * @property picture 首次点击使用的画面
 * @property stamp 画面采集时间戳
 * @property revision 命令序列版本
 * @property origin 首次点击时的光标对象
 * @property at 首次点击时间
 * @property paused 是否作为双击间隔休眠
 * @author Joker.X
 */
internal data class SkydiveTap(
    val picture: SkydivePicture,
    val stamp: Long,
    val revision: Long,
    val origin: SkydivePoint,
    val at: Long,
    val paused: Boolean = false,
)

/**
 * 单条命令执行结果。
 *
 * @property tap 待配对的双击信息
 * @property yielded 是否让出会话显示
 * @property invalid 是否为无效命令
 * @property interrupted 是否被中断
 * @property noop 是否为空操作
 * @author Joker.X
 */
internal data class SkydiveCommandResult(
    val tap: SkydiveTap? = null,
    val yielded: Boolean = false,
    val invalid: Boolean = false,
    val interrupted: Boolean = false,
    val noop: Boolean = false,
)
