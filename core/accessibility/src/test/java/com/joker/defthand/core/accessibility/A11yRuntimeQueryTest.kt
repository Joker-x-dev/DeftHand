package com.joker.defthand.core.accessibility

import android.graphics.Bitmap
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.Test

/**
 * 无障碍运行时查询入口测试。
 *
 * 覆盖查询结果与通道连接状态的对应关系：通道未连接时结果无效，
 * 通道连接后查询经执行器完成并返回结果。
 *
 * @author Joker.X
 */
class A11yRuntimeQueryTest {

    /** 通道未连接时查询返回已关闭。 */
    @Test
    fun `通道未连接时查询返回已关闭`() = runBlocking {
        A11yRuntime.bindSystemChannel(null)
        assertEquals(A11yQueryResult.Closed, A11yRuntime.query { 1 })
    }

    /** 通道连接后查询返回完成结果。 */
    @Test
    fun `通道连接后查询返回完成结果`() = runBlocking {
        A11yRuntime.bindSystemChannel(FakeChannelHost)
        try {
            assertEquals(A11yQueryResult.Completed(42), A11yRuntime.query { 42 })
        } finally {
            A11yRuntime.bindSystemChannel(null)
        }
    }

    /**
     * 测试用通道宿主。
     *
     * 只提供通道标识，不读取任何系统能力，保证测试不依赖 Android 框架实现。
     *
     * @author Joker.X
     */
    private object FakeChannelHost : A11yChannelHost {

        /** 测试使用的执行通道。 */
        override val channel: A11yChannel = A11yChannel.A11yMode

        /** 测试宿主没有根节点。 */
        override val rootNode: AccessibilityNodeInfo? = null

        /** 测试宿主没有窗口。 */
        override val windows: List<AccessibilityWindowInfo> = emptyList()

        /**
         * 测试宿主不执行截图。
         *
         * @return 始终为 null
         * @author Joker.X
         */
        override suspend fun capture(): Bitmap? = null

        /** 连接回调无需处理。 */
        override fun onConnected() = Unit

        /** 亮屏回调无需处理。 */
        override fun onScreenForcedActive() = Unit

        /**
         * 关闭回调无需处理。
         *
         * @param detach 是否为局部关闭
         * @author Joker.X
         */
        override fun shutdownChannel(detach: Boolean) = Unit
    }
}
