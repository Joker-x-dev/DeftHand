package com.joker.defthand.feature.rule.impl.runtime.engine

import android.graphics.Bitmap
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.joker.defthand.core.accessibility.A11yChannel
import com.joker.defthand.core.accessibility.A11yChannelHost
import kotlinx.coroutines.CoroutineScope

/**
 * 规则执行通道的统一实现接口。
 *
 * 无障碍模式与自动化模式在节点读取、截图与生命周期管理上接口一致，规则引擎只面向本接口，
 * 由 [A11yRuntime] 决定当前使用哪一个实现。
 *
 * @author Joker.X
 */
interface A11yCommonImpl : A11yChannelHost {

    /**
     * 截取当前屏幕。
     *
     * @return 屏幕截图，失败时返回 null
     * @author Joker.X
     */
    suspend fun screenshot(): Bitmap?

    /** 当前活跃窗口的根节点。 */
    val windowNodeInfo: AccessibilityNodeInfo?

    /** 当前全部窗口。 */
    val windowInfos: List<AccessibilityWindowInfo>

    /** 服务级协程作用域。 */
    val scope: CoroutineScope

    /** 服务是否刚刚启动，用于容忍启动初期的节点读取阻塞。 */
    var justStarted: Boolean

    /** 当前执行通道。 */
    val mode: A11yChannel

    /** 该通道对应的规则引擎。 */
    val ruleEngine: A11yRuleEngine

    /**
     * 关闭服务。
     *
     * @param temp 是否为局部关闭，局部关闭不会同步关闭执行通道开关
     * @author Joker.X
     */
    fun shutdown(temp: Boolean = false)

    /** 当前执行通道。 */
    override val channel: A11yChannel
        get() = mode

    /** 当前活跃窗口的根节点。 */
    override val rootNode: AccessibilityNodeInfo?
        get() = windowNodeInfo

    /** 当前全部窗口。 */
    override val windows: List<AccessibilityWindowInfo>
        get() = windowInfos

    /**
     * 截取当前屏幕。
     *
     * @return 屏幕截图，失败时为 null
     * @author Joker.X
     */
    override suspend fun capture(): Bitmap? = screenshot()

    /** 通道连接完成后的回调。 */
    override fun onConnected() {
        ruleEngine.onA11yConnected()
    }

    /** 亮屏后强制刷新顶层活动。 */
    override fun onScreenForcedActive() {
        ruleEngine.onScreenForcedActive()
    }

    /**
     * 关闭通道。
     *
     * @param detach 是否为局部关闭
     * @author Joker.X
     */
    override fun shutdownChannel(detach: Boolean) = shutdown(detach)
}
