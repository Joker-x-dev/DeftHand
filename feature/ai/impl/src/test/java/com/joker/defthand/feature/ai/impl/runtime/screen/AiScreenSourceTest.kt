package com.joker.defthand.feature.ai.impl.runtime.screen

import android.graphics.Bitmap
import android.view.accessibility.AccessibilityNodeInfo
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import com.joker.defthand.feature.ai.impl.runtime.browser.screenshot

/**
 * 感知源判定测试。
 *
 * 只校验「是否虚拟屏」这一分支：它决定动作走主屏通道还是虚拟屏注入，
 * 判错会把操作打到用户正在使用的界面上。
 *
 * @author Joker.X
 */
class AiScreenSourceTest {

    /**
     * 构造只关心屏号的测试源。
     *
     * @param displayId 目标屏号
     * @author Joker.X
     */
    private class FakeSource(override val displayId: Int) : AiScreenSource {
        override fun root(): AccessibilityNodeInfo? = null
        override suspend fun screenshot(): Bitmap? = null
    }

    @Test
    fun mainDisplayIsNotVirtual() {
        // 主屏屏号为 0，必须走既有通道。
        assertFalse(FakeSource(0).isVirtual)
    }

    @Test
    fun virtualDisplayIsVirtual() {
        assertTrue(FakeSource(1).isVirtual)
        assertTrue(FakeSource(7).isVirtual)
    }
}
