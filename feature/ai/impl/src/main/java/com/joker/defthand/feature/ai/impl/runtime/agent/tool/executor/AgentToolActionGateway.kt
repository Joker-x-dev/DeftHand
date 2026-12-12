package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 工具动作执行接口。
 *
 * 执行器只依赖本接口完成设备动作与读取，生产实现委托无障碍通道，单元测试使用假实现，
 * 使点击、长按、滑动、输入、按键与等待等行为可以脱离全局无害运行期对象验证。
 *
 * 所有方法允许在后台线程调用，实现方负责切换线程。
 *
 * @author Joker.X
 */
internal interface AgentToolActionGateway {

    /**
     * 无障碍通道是否已连接。
     *
     * @return 已连接时为 true
     * @author Joker.X
     */
    fun accessibilityConnected(): Boolean

    /**
     * 读取屏幕像素尺寸。
     *
     * @return 屏幕尺寸，读取失败时为 null
     * @author Joker.X
     */
    suspend fun screenSize(): AgentToolSize?

    /**
     * 采集当前界面的节点列表。
     *
     * @return 节点列表；通道不可用时为 null
     * @author Joker.X
     */
    suspend fun currentNodes(): List<AgentToolNode>?

    /**
     * 读取当前界面签名。
     *
     * @return 界面签名；通道不可用时为 null
     * @author Joker.X
     */
    suspend fun currentSignature(): String?

    /**
     * 点击坐标。
     *
     * @param point 屏幕像素坐标
     * @return 手势已派发时为 true
     * @author Joker.X
     */
    suspend fun tap(point: AgentToolPoint): Boolean

    /**
     * 长按坐标。
     *
     * @param point 屏幕像素坐标
     * @param durationMs 按压时长
     * @return 手势已派发时为 true
     * @author Joker.X
     */
    suspend fun longPress(point: AgentToolPoint, durationMs: Long): Boolean

    /**
     * 从一个坐标滑动到另一个坐标。
     *
     * @param from 起点
     * @param to 终点
     * @param durationMs 滑动时长
     * @return 手势已派发时为 true
     * @author Joker.X
     */
    suspend fun swipe(from: AgentToolPoint, to: AgentToolPoint, durationMs: Long): Boolean

    /**
     * 向输入框写入文本。
     *
     * @param text 文本内容
     * @param mode 写入方式
     * @param target 目标输入节点，null 表示当前输入焦点
     * @return 写入结果
     * @author Joker.X
     */
    suspend fun inputText(
        text: String,
        mode: AgentTextMode,
        target: AgentToolNode?,
    ): AgentTextInputResult

    /**
     * 触发输入法回车。
     *
     * @return 已触发时为 true
     * @author Joker.X
     */
    suspend fun pressEnter(): Boolean

    /**
     * 把剪贴板文本粘贴到当前输入框。
     *
     * @return 粘贴结果
     * @author Joker.X
     */
    suspend fun pasteClipboard(): AgentClipboardPaste

    /**
     * 执行系统全局动作。
     *
     * @param action 全局动作
     * @return 已执行时为 true
     * @author Joker.X
     */
    suspend fun performGlobalAction(action: AgentGlobalAction): Boolean

    /**
     * 读取剪贴板文本。
     *
     * @return 读取结果
     * @author Joker.X
     */
    suspend fun readClipboard(): AgentClipboardRead

    /**
     * 写入剪贴板。
     *
     * @param text 文本内容
     * @return 写入成功时为 true
     * @author Joker.X
     */
    suspend fun writeClipboard(text: String): Boolean

    /**
     * 读取目标包名的窗口可见性。
     *
     * @param packageName 目标包名
     * @return 可见性
     * @author Joker.X
     */
    suspend fun packageVisible(packageName: String): AgentPackageVisibility

    /**
     * 暂停指定时长。
     *
     * @param durationMs 暂停时长
     * @author Joker.X
     */
    suspend fun pause(durationMs: Long)
}