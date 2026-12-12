package com.joker.defthand.feature.ai.impl.runtime.action
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * AI 可执行动作。
 *
 * 坐标一律为 0..1 归一化值，端侧按屏幕尺寸换算，避免模型感知像素。
 *
 * @author Joker.X
 */
sealed interface AiAction {

    /**
     * 点击当轮编号元素。
     *
     * @param index 元素编号
     * @author Joker.X
     */
    data class TapElement(val index: Int) : AiAction

    /**
     * 按归一化坐标点击。
     *
     * @param x 归一化横坐标
     * @param y 归一化纵坐标
     * @author Joker.X
     */
    data class TapPoint(val x: Float, val y: Float) : AiAction

    /**
     * 滑动。
     *
     * @param x1 起点归一化横坐标
     * @param y1 起点归一化纵坐标
     * @param x2 终点归一化横坐标
     * @param y2 终点归一化纵坐标
     * @param durationMs 滑动时长毫秒
     * @author Joker.X
     */
    data class Swipe(
        val x1: Float,
        val y1: Float,
        val x2: Float,
        val y2: Float,
        val durationMs: Long,
    ) : AiAction

    /**
     * 输入文本。
     *
     * 指定 [index] 时先点击该元素聚焦再输入，适配搜索框需要先点击弹键盘的场景；
     * 不指定时直接向当前焦点输入框写入。
     *
     * @param text 文本内容
     * @param index 目标输入框编号，可为空
     * @author Joker.X
     */
    data class InputText(val text: String, val index: Int? = null) : AiAction

    /** 系统返回。 */
    data object Back : AiAction

    /** 回到桌面。 */
    data object Home : AiAction

    /**
     * 启动应用。
     *
     * @param target 应用包名或名称
     * @author Joker.X
     */
    data class LaunchApp(val target: String) : AiAction

    /**
     * 连点序列。
     *
     * 对一串元素编号按顺序快速点击，用于抓取会瞬时消失的控件（Toast、工具条等）。
     *
     * @param indices 元素编号列表
     * @param delayMs 相邻点击间隔毫秒
     * @author Joker.X
     */
    data class ClickSequence(val indices: List<Int>, val delayMs: Long = 100L) : AiAction

    /**
     * 探索定位。
     *
     * 当当前元素表找不到目标时，按关键词重新采集并定位，返回候选供模型按编号点击。
     *
     * @param query 目标描述
     * @author Joker.X
     */
    data class AskExplorer(val query: String) : AiAction

    /**
     * 等待。
     *
     * @param ms 等待毫秒
     * @author Joker.X
     */
    data class Wait(val ms: Long) : AiAction

    /**
     * 任务完成。
     *
     * @param summary 完成说明
     * @author Joker.X
     */
    data class Done(val summary: String) : AiAction

    /**
     * 任务失败。
     *
     * @param reason 失败原因
     * @author Joker.X
     */
    data class Failed(val reason: String) : AiAction

    /**
     * 模型输出无法解析。
     *
     * @param raw 原始输出
     * @author Joker.X
     */
    data class Invalid(val raw: String) : AiAction
}