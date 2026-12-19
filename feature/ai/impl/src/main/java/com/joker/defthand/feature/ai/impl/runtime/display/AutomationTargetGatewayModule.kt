package com.joker.defthand.feature.ai.impl.runtime.display

import android.graphics.Bitmap
import android.view.KeyEvent
import com.joker.defthand.feature.ai.api.runtime.AutomationTargetGateway
import com.joker.defthand.feature.ai.impl.service.AiPipWindowService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 基于现有虚拟屏与小窗能力的自动化目标网关。
 *
 * 复用 [AiDisplaySession] 的建屏、应用启动、触摸注入与帧缓冲，以及 [AiPipWindowService] 的悬浮窗宿主；
 * 创建目标失败时直接释放，不回退主屏。
 *
 * @author Joker.X
 */
internal object AndroidAutomationTargetGateway : AutomationTargetGateway {

    /** 当前是否持有虚拟屏会话。 */
    override val active: Boolean get() = AiDisplaySession.active

    /** 当前虚拟屏屏号。 */
    override val displayId: Int get() = AiDisplaySession.currentDisplayId

    /** 当前虚拟屏逻辑宽度。 */
    override val displayWidth: Int get() = AiDisplaySession.displayWidth

    /** 当前虚拟屏逻辑高度。 */
    override val displayHeight: Int get() = AiDisplaySession.displayHeight

    /** 建屏、启动目标应用、启停悬浮窗并确认画面来源。 */
    override suspend fun acquireForApp(packageName: String, operable: Boolean): Boolean {
        if (packageName.isBlank()) return false
        if (AiDisplaySession.active && AiDisplaySession.targetPackage.value != packageName) {
            // 已存在其他目标的小窗时先完整释放，禁止复用旧屏。
            runCatching { AiDisplaySession.release() }
        }
        if (!AiDisplaySession.active) {
            if (!AiDisplaySession.acquire()) return false
        }
        if (!AiDisplaySession.startApp(packageName)) {
            runCatching { AiDisplaySession.release() }
            return false
        }
        AiDisplaySession.setOperable(operable)
        AiPipWindowService.start()
        return AiDisplaySession.active && AiDisplaySession.targetPackage.value == packageName
    }

    /** 释放虚拟屏与悬浮窗。 */
    override suspend fun release() {
        runCatching { AiDisplaySession.release() }
    }

    /** 切换用户是否可直接操作小窗。 */
    override fun setOperable(operable: Boolean) = AiDisplaySession.setOperable(operable)

    /** 注入点击。 */
    override suspend fun tap(x: Int, y: Int): Boolean = AiDisplaySession.tap(x, y)

    /** 注入长按。 */
    override suspend fun longPress(x: Int, y: Int): Boolean = AiDisplaySession.longPress(x, y, 500L)

    /** 注入滑动。 */
    override suspend fun swipe(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Long): Boolean =
        AiDisplaySession.swipe(x1, y1, x2, y2, durationMs)

    /** 输入文本。 */
    override suspend fun inputText(text: String): Boolean = AiDisplaySession.inputText(text)

    /** 注入返回键。 */
    override suspend fun back(): Boolean = AiDisplaySession.back()

    /** 注入协议按键。 */
    override suspend fun pressKey(key: String): Boolean {
        val keyCode = when (key.lowercase()) {
            "back", "esc", "escape", "browser_back", "browserback", "alt+left" -> KeyEvent.KEYCODE_BACK
            "enter", "return" -> KeyEvent.KEYCODE_ENTER
            "space" -> KeyEvent.KEYCODE_SPACE
            "tab" -> KeyEvent.KEYCODE_TAB
            "delete", "backspace" -> KeyEvent.KEYCODE_DEL
            "forward_delete" -> KeyEvent.KEYCODE_FORWARD_DEL
            "home" -> KeyEvent.KEYCODE_HOME
            "search" -> KeyEvent.KEYCODE_SEARCH
            else -> {
                if (key.length == 1) {
                    val char = key[0]
                    when {
                        char in 'a'..'z' -> KeyEvent.KEYCODE_A + (char - 'a')
                        char in '0'..'9' -> KeyEvent.KEYCODE_0 + (char - '0')
                        else -> -1
                    }
                } else {
                    -1
                }
            }
        }
        if (keyCode < 0) return false
        return AiDisplaySession.pressKey(keyCode)
    }

    /** 取缩放后的小窗画面。 */
    override fun latestFrameScaled(maxEdge: Int): Bitmap? = AiDisplaySession.latestFrameScaled(maxEdge)
}

/**
 * 自动化目标网关装配。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal object AutomationTargetGatewayModule {

    /**
     * 提供自动化目标网关。
     *
     * @return 基于虚拟屏与小窗的目标网关
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAutomationTargetGateway(): AutomationTargetGateway = AndroidAutomationTargetGateway
}
