package com.joker.defthand.feature.ai.impl.runtime.display

import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.feature.ai.impl.runtime.screen.AiScreenSource
import com.joker.defthand.feature.ai.impl.runtime.screen.MainScreenSource
import com.joker.defthand.feature.ai.impl.runtime.screen.VirtualScreenSource
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 单次运行的屏幕目标会话。
 *
 * 受理时只记录设置中的「小窗打开」，不立即建屏。判定依据只有一条：本轮是否真的执行了界面操作动作。
 * 点击、长按、滑动、文本写入、全局动作与应用启动通过 [awaitForAction] 申请目标屏，首次申请时才按开关
 * 建立虚拟屏并拉起小窗；观察、读取、收尾等准备动作只通过 [observe] 读取当前目标，从不触发建屏。
 * 因此纯网页轮次（browser_use / fetch_url / web_search）与 release_gui、observe_screen 都不会创建
 * 虚拟屏，也不会启动小窗服务；已有小窗处于开启状态时，网页轮次同样不会复用或新建。
 *
 * 会话在运行进入终态时由 [release] 释放，虚拟屏与小窗一并关闭。
 *
 * @param display 虚拟屏建屏通道
 * @author Joker.X
 */
@Singleton
class AiRunScreenSession @Inject constructor(
    private val display: AiDisplayGateway,
) {

    /** 建屏与释放的互斥锁，避免并发解析与释放互相覆盖。 */
    private val mutex = Mutex()

    /** 本轮是否按小窗执行。 */
    @Volatile
    private var wantPip = false

    /** 本轮是否允许用户直接操作小窗。 */
    @Volatile
    private var wantOperable = false

    /** 本轮目标是否已解析。 */
    @Volatile
    private var prepared = false

    /** 当前目标界面，默认主屏。 */
    @Volatile
    private var target: AiScreenSource = MainScreenSource

    /** 当前目标界面，供同步读取。 */
    val current: AiScreenSource get() = target

    /** 当前是否指向虚拟屏。 */
    val virtual: Boolean get() = target.isVirtual

    /**
     * 记录本轮的小窗设置。
     *
     * 只保存开关与可操作性，首次界面动作申请目标屏时才真正建屏；连续运行之间互不继承上一次的目标。
     *
     * @param pipEnabled 设置中的小窗开关
     * @param operable 是否允许用户在小窗内直接操作
     * @author Joker.X
     */
    fun configure(pipEnabled: Boolean, operable: Boolean) {
        wantPip = pipEnabled
        wantOperable = operable
        prepared = false
        target = MainScreenSource
    }

    /**
     * 读取当前目标界面，不建屏。
     *
     * 观察、节点采集、尺寸读取与收尾工具都使用该入口：没有执行过界面动作时恒为主屏，
     * 执行过界面动作后返回已解析的目标屏，网页轮次因此不会因为观察而拉起小窗。
     *
     * @return 当前目标界面
     * @author Joker.X
     */
    fun observe(): AiScreenSource = target

    /**
     * 申请本轮界面动作的目标屏，必要时按设置建屏。
     *
     * 只有真正的界面操作动作可以调用该入口；重复调用复用已解析的目标。
     *
     * @return 目标界面；未开启小窗或建屏失败时为主屏
     * @author Joker.X
     */
    suspend fun awaitForAction(): AiScreenSource {
        if (prepared) return target
        return mutex.withLock {
            if (!prepared) {
                target = resolveTarget()
                prepared = true
            }
            target
        }
    }

    /**
     * 释放本轮屏幕目标。
     *
     * 关闭小窗并释放虚拟屏会话，目标复位为主屏；未建屏时这些动作都是空操作。
     *
     * @author Joker.X
     */
    suspend fun release() {
        mutex.withLock {
            prepared = false
            wantPip = false
            wantOperable = false
            target = MainScreenSource
            display.stopPip()
            runCatching { display.release() }
                .onFailure { AppLogger.d("释放小窗失败", it) }
        }
    }

    /**
     * 按记录的小窗开关解析本轮目标界面。
     *
     * @return 目标界面
     * @author Joker.X
     */
    private suspend fun resolveTarget(): AiScreenSource {
        if (!wantPip) return MainScreenSource
        // 已建屏说明上一次运行尚未收尾，沿用同一块虚拟屏。
        if (display.active) {
            display.setOperable(wantOperable)
            display.startPip()
            return VirtualScreenSource(display.displayId)
        }
        // 建屏依赖特权通道，服务未就绪时可能长时间不返回：加超时兜底并回退主屏，任务不中断。
        val created = runCatching {
            withTimeoutOrNull(PIP_ACQUIRE_TIMEOUT_MS) { display.acquire() }
        }.getOrNull() == true
        if (!created) {
            AppLogger.d("小窗建屏失败，回退主屏模式")
            runCatching { display.release() }
            return MainScreenSource
        }
        display.setOperable(wantOperable)
        display.startPip()
        AppLogger.d("小窗建屏完成", "displayId=", display.displayId)
        return VirtualScreenSource(display.displayId)
    }

    /** 顶层常量。 */
    private companion object {

        /** 建屏最长等待时长，超时按主屏继续执行。 */
        const val PIP_ACQUIRE_TIMEOUT_MS = 8_000L
    }
}
