package com.joker.defthand.feature.ai.impl.runtime.screen

import android.graphics.Bitmap
import android.view.Display
import android.view.accessibility.AccessibilityNodeInfo
import com.joker.defthand.core.accessibility.A11yRuntime
import com.joker.defthand.feature.ai.impl.runtime.display.AiDisplaySession

/**
 * 感知与动作的目标界面。
 *
 * 默认模式指向主屏，行为与既有实现一致；小窗模式指向虚拟屏，画面取自本地帧缓冲，
 * 节点树能读到则增强、读不到则由节点为空的既有回退转向识别。
 *
 * @author Joker.X
 */
interface AiScreenSource {

    /** 目标显示标识。 */
    val displayId: Int

    /** 目标显示上的应用窗口根节点。 */
    fun root(): AccessibilityNodeInfo?

    /** 目标显示上的当前画面。 */
    suspend fun screenshot(): Bitmap?

    /** 是否指向虚拟屏。 */
    val isVirtual: Boolean get() = displayId != Display.DEFAULT_DISPLAY
}

/**
 * 主屏感知源。
 *
 * 走无障碍通道读取主屏节点与截图，与默认模式完全一致。
 *
 * @author Joker.X
 */
object MainScreenSource : AiScreenSource {

    override val displayId: Int get() = Display.DEFAULT_DISPLAY

    override fun root(): AccessibilityNodeInfo? = A11yRuntime.getRoot()

    override suspend fun screenshot(): Bitmap? = A11yRuntime.screenshot()
}

/**
 * 虚拟屏感知源。
 *
 * 画面取自小窗会话的帧缓冲，不依赖无障碍截图；节点树按屏号读取，
 * 读不到时返回空，由感知层按元素质量转识别。
 *
 * @param displayId 虚拟屏屏号
 * @author Joker.X
 */
class VirtualScreenSource(
    override val displayId: Int,
) : AiScreenSource {

    override fun root(): AccessibilityNodeInfo? = A11yRuntime.rootOn(displayId)

    override suspend fun screenshot(): Bitmap? = AiDisplaySession.latestFrame()
}
