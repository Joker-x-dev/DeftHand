package com.joker.defthand.feature.ai.impl.runtime.action
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 统一动作执行接口。
 *
 * 屏蔽无障碍与特权通道差异，坐标参数为屏幕像素。
 *
 * @author Joker.X
 */
interface ActionExecutor {

    /**
     * 点击坐标。
     *
     * @param x 横坐标
     * @param y 纵坐标
     * @return 成功时为 true
     * @author Joker.X
     */
    suspend fun tap(x: Float, y: Float): Boolean

    /**
     * 长按坐标。
     *
     * @param x 横坐标
     * @param y 纵坐标
     * @return 成功时为 true
     * @author Joker.X
     */
    suspend fun longPress(x: Float, y: Float): Boolean

    /**
     * 滑动。
     *
     * @param x1 起点横坐标
     * @param y1 起点纵坐标
     * @param x2 终点横坐标
     * @param y2 终点纵坐标
     * @param durationMs 时长毫秒
     * @return 成功时为 true
     * @author Joker.X
     */
    suspend fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long): Boolean

    /**
     * 输入文本到当前焦点输入框。
     *
     * @param text 文本
     * @return 成功时为 true
     * @author Joker.X
     */
    suspend fun inputText(text: String): Boolean

    /**
     * 系统返回。
     *
     * @return 成功时为 true
     * @author Joker.X
     */
    suspend fun back(): Boolean

    /**
     * 回到桌面。
     *
     * @return 成功时为 true
     * @author Joker.X
     */
    suspend fun home(): Boolean

    /**
     * 启动应用。
     *
     * @param target 包名或应用名
     * @return 成功时为 true
     * @author Joker.X
     */
    suspend fun launchApp(target: String): Boolean

    /**
     * 点击坐标，可指定目标显示。
     *
     * @param x 横坐标
     * @param y 纵坐标
     * @param displayId 目标显示，默认主屏
     * @return 成功时为 true
     * @author Joker.X
     */
    suspend fun tap(x: Float, y: Float, displayId: Int): Boolean = tap(x, y)

    /**
     * 长按坐标，可指定目标显示。
     *
     * @param x 横坐标
     * @param y 纵坐标
     * @param displayId 目标显示，默认主屏
     * @return 成功时为 true
     * @author Joker.X
     */
    suspend fun longPress(x: Float, y: Float, displayId: Int): Boolean = longPress(x, y)

    /**
     * 滑动，可指定目标显示。
     *
     * @param x1 起点横坐标
     * @param y1 起点纵坐标
     * @param x2 终点横坐标
     * @param y2 终点纵坐标
     * @param durationMs 时长毫秒
     * @param displayId 目标显示，默认主屏
     * @return 成功时为 true
     * @author Joker.X
     */
    suspend fun swipe(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        durationMs: Long,
        displayId: Int,
    ): Boolean = swipe(x1, y1, x2, y2, durationMs)

    /**
     * 输入文本，可指定目标显示。
     *
     * @param text 文本
     * @param displayId 目标显示，默认主屏
     * @return 成功时为 true
     * @author Joker.X
     */
    suspend fun inputText(text: String, displayId: Int): Boolean = inputText(text)

    /**
     * 系统返回，可指定目标显示。
     *
     * @param displayId 目标显示，默认主屏
     * @return 成功时为 true
     * @author Joker.X
     */
    suspend fun back(displayId: Int): Boolean = back()

    /**
     * 回到桌面，可指定目标显示。
     *
     * 虚拟屏上没有桌面，调用方据此跳过该动作。
     *
     * @param displayId 目标显示，默认主屏
     * @return 成功时为 true
     * @author Joker.X
     */
    suspend fun home(displayId: Int): Boolean = home()

    /**
     * 启动应用，可指定目标显示。
     *
     * @param target 包名或应用名
     * @param displayId 目标显示，默认主屏
     * @return 成功时为 true
     * @author Joker.X
     */
    suspend fun launchApp(target: String, displayId: Int): Boolean = launchApp(target)
}