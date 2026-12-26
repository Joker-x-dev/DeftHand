package com.joker.defthand.core.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.After
import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 无障碍宿主解绑测试。
 *
 * 覆盖按实例身份解绑能力的语义：旧实例销毁只能释放自己注册的能力，
 * 不能清掉新实例的窗口宿主、手势执行者与快照来源。
 *
 * @author Joker.X
 */
class A11yRuntimeDetachTest {

    /** 每个用例结束后清理进程级运行时状态，避免用例相互影响。 */
    @After
    fun tearDown() {
        A11yRuntime.bindWindowHost(null)
        A11yRuntime.bindSystemChannel(null)
        A11yRuntime.bindGesturePerformer(null)
        A11ySnapshotSourceRegistry.register(null)
    }

    /** 解绑宿主后其注册的通道、窗口宿主、手势与快照能力一并失效。 */
    @Test
    fun `解绑宿主后注册的能力全部失效`() {
        val host = FakeA11yHost()
        A11yRuntime.bindGesturePerformer(FakePerformer(host))
        A11yRuntime.bindWindowHost(host)
        A11yRuntime.bindSystemChannel(host)
        A11ySnapshotSourceRegistry.register(host)

        assertTrue(A11yRuntime.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK))

        A11yRuntime.detachHost(host)

        assertFalse(A11yRuntime.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK))
        assertNull(A11yRuntime.windowHost)
        assertNull(A11yRuntime.service)
        assertNull(A11ySnapshotSourceRegistry.current)
    }

    /** 旧实例的解绑不能影响新实例注册的能力。 */
    @Test
    fun `旧实例解绑不影响新实例`() {
        val old = FakeA11yHost()
        val fresh = FakeA11yHost()
        A11yRuntime.bindGesturePerformer(FakePerformer(fresh))
        A11yRuntime.bindWindowHost(fresh)
        A11yRuntime.bindSystemChannel(fresh)
        A11ySnapshotSourceRegistry.register(fresh)

        A11yRuntime.detachHost(old)

        assertTrue(A11yRuntime.windowHost === fresh)
        assertTrue(A11yRuntime.service === fresh)
        assertTrue(A11ySnapshotSourceRegistry.current === fresh)
        assertTrue(A11yRuntime.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK))
    }

    /** 新宿主仅接管窗口与快照时，旧实例的解绑和销毁仍须释放旧通道及手势。 */
    @Test
    fun `宿主交接期间只回收旧实例持有的能力`() {
        val old = FakeA11yHost()
        val fresh = FakeA11yHost()
        A11yRuntime.bindSystemChannel(old)
        A11yRuntime.bindGesturePerformer(FakePerformer(old))
        A11yRuntime.bindWindowHost(fresh)
        A11ySnapshotSourceRegistry.register(fresh)

        // 系统解绑与服务销毁可能先后触发同一宿主的清理。
        A11yRuntime.detachHost(old)
        A11yRuntime.detachHost(old)

        assertNull(A11yRuntime.service)
        assertFalse(A11yRuntime.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK))
        assertTrue(A11yRuntime.windowHost === fresh)
        assertTrue(A11ySnapshotSourceRegistry.current === fresh)
    }

    /** 重复解绑保持幂等，不会误清后续状态。 */
    @Test
    fun `重复解绑保持幂等`() {
        val host = FakeA11yHost()
        A11yRuntime.bindWindowHost(host)

        A11yRuntime.detachHost(host)
        A11yRuntime.detachHost(host)

        assertNull(A11yRuntime.windowHost)
    }
}

/**
 * 测试用无障碍宿主。
 *
 * 仅承载身份与能力标记，不访问任何系统接口。
 *
 * @author Joker.X
 */
private class FakeA11yHost : A11yHost {

    override val channel: A11yChannel = A11yChannel.A11yMode

    override val rootNode: AccessibilityNodeInfo? = null

    override val windows: List<AccessibilityWindowInfo> = emptyList()

    override val context: Context get() = error("测试不访问上下文")

    override val running: StateFlow<Boolean> = MutableStateFlow(true)

    override suspend fun capture(): Bitmap? = null

    override fun onConnected() = Unit

    override fun onScreenForcedActive() = Unit

    override fun shutdownChannel(detach: Boolean) = Unit

    override fun addWindow(view: View, params: WindowManager.LayoutParams): Boolean = false

    override fun updateWindow(view: View, params: WindowManager.LayoutParams) = Unit

    override fun removeWindow(view: View) = Unit

    override fun snapshotNodeTree(): List<NodeTreeEntry> = emptyList()

    override fun snapshotNodeSnapshotJson(): String? = null
}

/**
 * 测试用手势执行者。
 *
 * @param host 所属通道宿主
 * @author Joker.X
 */
private class FakePerformer(override val host: A11yChannelHost) : A11yGesturePerformer {

    override fun performGlobalAction(action: Int): Boolean = true

    override fun dispatchGesture(gesture: GestureDescription): Boolean = true
}
