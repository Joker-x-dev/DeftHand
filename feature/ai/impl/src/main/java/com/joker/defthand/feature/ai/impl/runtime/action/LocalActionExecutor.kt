package com.joker.defthand.feature.ai.impl.runtime.action

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.Display
import android.view.KeyEvent
import com.joker.defthand.core.accessibility.A11yTextInput
import com.joker.defthand.core.automation.privilege.privilegeContextFlow
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.accessibility.A11yRuntime
import com.joker.defthand.feature.ai.impl.runtime.display.AiDisplaySession
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 本地动作执行器。
 *
 * 优先走特权注入，不可用时回退无障碍手势与节点动作；文本输入依赖焦点节点。
 *
 * @author Joker.X
 */
class LocalActionExecutor @Inject constructor() : ActionExecutor {

    /** 长按默认时长。 */
    private companion object {
        const val LONG_PRESS_MS = 500L

        /** 查找可编辑节点的最大递归深度。 */
    }

    /**
     * 点击坐标。
     *
     * @param x 横坐标
     * @param y 纵坐标
     * @return 成功时为 true
     * @author Joker.X
     */
    override suspend fun tap(x: Float, y: Float): Boolean = withContext(Dispatchers.Default) {
        privilegeContextFlow.value?.tap(x, y) ?: dispatchTap(x, y, 0L)
    }

    /**
     * 长按坐标。
     *
     * @param x 横坐标
     * @param y 纵坐标
     * @return 成功时为 true
     * @author Joker.X
     */
    override suspend fun longPress(x: Float, y: Float): Boolean = withContext(Dispatchers.Default) {
        privilegeContextFlow.value?.tap(x, y, LONG_PRESS_MS) ?: dispatchTap(x, y, LONG_PRESS_MS)
    }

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
    override suspend fun swipe(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        durationMs: Long,
    ): Boolean = withContext(Dispatchers.Default) {
        val duration = durationMs.coerceIn(100L, 3000L)
        privilegeContextFlow.value?.swipe(x1, y1, x2, y2, duration) ?: dispatchSwipe(x1, y1, x2, y2, duration)
    }

    /**
     * 输入文本到当前焦点输入框。
     *
     * 优先使用已聚焦的可编辑节点；没有焦点时回退到界面内首个可编辑节点，
     * 先请求焦点再写入，避免「点击后焦点未就绪」导致输入失败。
     *
     * @param text 文本
     * @return 成功时为 true
     * @author Joker.X
     */
    override suspend fun inputText(text: String): Boolean = A11yTextInput.input(text)

    /**
     * 系统返回。
     *
     * @return 成功时为 true
     * @author Joker.X
     */
    override suspend fun back(): Boolean = withContext(Dispatchers.Default) {
        A11yRuntime.performActionBack()
    }

    /**
     * 回到桌面。
     *
     * @return 成功时为 true
     * @author Joker.X
     */
    override suspend fun home(): Boolean = withContext(Dispatchers.Default) {
        if (privilegeContextFlow.value?.keyevent(KeyEvent.KEYCODE_HOME) == true) return@withContext true
        A11yRuntime.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
    }

    /**
     * 启动应用。
     *
     * @param target 包名或应用名
     * @return 成功时为 true
     * @author Joker.X
     */
    override suspend fun launchApp(target: String): Boolean = withContext(Dispatchers.IO) {
        val context = AppRuntimeContext.application
        // 目标为本应用自身时不启动，避免模型误把当前前台包名当作目标而空转。
        if (target.trim() == context.packageName) return@withContext false
        val packageManager = context.packageManager
        val launchIntent = packageManager.getLaunchIntentForPackage(target)
            ?: resolveByLabel(target)?.let { packageManager.getLaunchIntentForPackage(it) }
            ?: return@withContext false
        launchIntent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        return@withContext runCatching {
            context.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    /**
     * 按应用名称匹配包名。
     *
     * 走带缓存的 [InstalledAppRegistry]，避免每次都枚举全部已安装应用。
     *
     * @param label 应用名称
     * @return 匹配到的包名，未匹配时为 null
     * @author Joker.X
     */
    private fun resolveByLabel(label: String): String? = InstalledAppRegistry.resolve(label)

    /**
     * 点击坐标，可指定目标显示。
     *
     * 目标为主屏时沿用现有通道，目标为虚拟屏时改为向该屏注入触摸。
     *
     * @param x 横坐标
     * @param y 纵坐标
     * @param displayId 目标显示
     * @return 成功时为 true
     * @author Joker.X
     */
    override suspend fun tap(x: Float, y: Float, displayId: Int): Boolean =
        if (displayId == Display.DEFAULT_DISPLAY) {
            tap(x, y)
        } else {
            AiDisplaySession.tap(x.toInt(), y.toInt())
        }

    /**
     * 长按坐标，可指定目标显示。
     *
     * @param x 横坐标
     * @param y 纵坐标
     * @param displayId 目标显示
     * @return 成功时为 true
     * @author Joker.X
     */
    override suspend fun longPress(x: Float, y: Float, displayId: Int): Boolean =
        if (displayId == Display.DEFAULT_DISPLAY) {
            longPress(x, y)
        } else {
            AiDisplaySession.tap(x.toInt(), y.toInt())
        }

    /**
     * 滑动，可指定目标显示。
     *
     * @param x1 起点横坐标
     * @param y1 起点纵坐标
     * @param x2 终点横坐标
     * @param y2 终点纵坐标
     * @param durationMs 时长毫秒
     * @param displayId 目标显示
     * @return 成功时为 true
     * @author Joker.X
     */
    override suspend fun swipe(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        durationMs: Long,
        displayId: Int,
    ): Boolean = if (displayId == Display.DEFAULT_DISPLAY) {
        swipe(x1, y1, x2, y2, durationMs)
    } else {
        AiDisplaySession.swipe(x1.toInt(), y1.toInt(), x2.toInt(), y2.toInt(), durationMs)
    }

    /**
     * 输入文本，可指定目标显示。
     *
     * 虚拟屏上没有输入法，改走剪贴板粘贴。
     *
     * @param text 文本
     * @param displayId 目标显示
     * @return 成功时为 true
     * @author Joker.X
     */
    override suspend fun inputText(text: String, displayId: Int): Boolean =
        if (displayId == Display.DEFAULT_DISPLAY) {
            inputText(text)
        } else {
            AiDisplaySession.inputText(text)
        }

    /**
     * 系统返回，可指定目标显示。
     *
     * @param displayId 目标显示
     * @return 成功时为 true
     * @author Joker.X
     */
    override suspend fun back(displayId: Int): Boolean =
        if (displayId == Display.DEFAULT_DISPLAY) back() else AiDisplaySession.back()

    /**
     * 回到桌面，可指定目标显示。
     *
     * 虚拟屏上没有桌面，直接视为不可执行。
     *
     * @param displayId 目标显示
     * @return 虚拟屏返回 false
     * @author Joker.X
     */
    override suspend fun home(displayId: Int): Boolean =
        if (displayId == Display.DEFAULT_DISPLAY) home() else false

    /**
     * 启动应用，可指定目标显示。
     *
     * @param target 包名或应用名
     * @param displayId 目标显示
     * @return 成功时为 true
     * @author Joker.X
     */
    override suspend fun launchApp(target: String, displayId: Int): Boolean =
        if (displayId == Display.DEFAULT_DISPLAY) {
            launchApp(target)
        } else {
            val packageName = resolveByLabel(target) ?: target
            AiDisplaySession.startApp(packageName)
        }

    /**
     * 派发点击手势。
     *
     * @param x 横坐标
     * @param y 纵坐标
     * @param duration 按压时长
     * @return 成功时为 true
     * @author Joker.X
     */
    private fun dispatchTap(x: Float, y: Float, duration: Long): Boolean {
        val gesture = GestureDescription.Builder().addStroke(
            GestureDescription.StrokeDescription(Path().apply { moveTo(x, y) }, 0, duration.coerceAtLeast(1L))
        )
        return A11yRuntime.dispatchGesture(gesture.build())
    }

    /**
     * 派发滑动手势。
     *
     * @param x1 起点横坐标
     * @param y1 起点纵坐标
     * @param x2 终点横坐标
     * @param y2 终点纵坐标
     * @param duration 时长毫秒
     * @return 成功时为 true
     * @author Joker.X
     */
    private fun dispatchSwipe(x1: Float, y1: Float, x2: Float, y2: Float, duration: Long): Boolean {
        val gesture = GestureDescription.Builder().addStroke(
            GestureDescription.StrokeDescription(
                Path().apply {
                    moveTo(x1, y1)
                    lineTo(x2, y2)
                },
                0,
                duration,
            )
        )
        return A11yRuntime.dispatchGesture(gesture.build())
    }
}