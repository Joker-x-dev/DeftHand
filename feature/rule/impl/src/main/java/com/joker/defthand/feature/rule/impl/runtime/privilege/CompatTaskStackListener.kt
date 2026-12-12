package com.joker.defthand.feature.rule.impl.runtime.privilege

import android.app.ActivityManager
import android.app.ITaskStackListener
import android.content.ComponentName
import android.os.Parcel
import android.view.Display
import com.joker.defthand.core.automation.privilege.privilegeContextFlow
import com.joker.defthand.core.automation.privilege.toHidden
import com.joker.defthand.feature.rule.impl.runtime.engine.A11yState
import com.joker.defthand.feature.rule.impl.runtime.engine.ActivityScene
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import com.joker.defthand.core.foundation.util.AndroidTargetCompat

/**
 * 任务栈监听。
 *
 * 特权服务上报的顶层任务变化比无障碍事件更及时，是顶层应用判定的主要来源；
 * 与无障碍事件共同写入 [A11yState] 并按来源去抖。
 *
 * @author Joker.X
 */
object CompatTaskStackListener : ITaskStackListener.Stub() {

    /**
     * 系统在部分机型上会传入不兼容的 Parcel，直接吞掉异常避免监听线程崩溃。
     *
     * @param code 事务码
     * @param data 入参
     * @param reply 出参
     * @param flags 标志
     * @return 是否已处理
     * @author Joker.X
     */
    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean = try {
        super.onTransact(code, data, reply, flags)
    } catch (_: Throwable) {
        true
    }

    override fun onTaskStackChanged(): Unit = A11yState.withTopActivityLock {
        if (!RuleSettingsState.storeFlow.value.enableAutomator) return@withTopActivityLock
        val cpn = privilegeContextFlow.value?.topCpn() ?: return@withTopActivityLock
        if (lastFront.first > 0 && lastFront.second == cpn && System.currentTimeMillis() - lastFront.first > 200) {
            lastFront = defaultFront
            return@withTopActivityLock
        }
        A11yState.updateTopActivity(
            appId = cpn.packageName,
            activityId = cpn.className,
            scene = ActivityScene.TaskStack,
        )
    }

    private val defaultFront = 0L to ComponentName("", "")
    private var lastFront = defaultFront

    /**
     * 复用任务栈上报结果更新顶层活动。
     *
     * @param componentName 顶层组件
     * @author Joker.X
     */
    private fun onTaskMovedToFrontCompat(componentName: ComponentName? = null): Unit =
        A11yState.withTopActivityLock {
            if (!RuleSettingsState.storeFlow.value.enableAutomator) return@withTopActivityLock
            val cpn = componentName ?: privilegeContextFlow.value?.topCpn() ?: return@withTopActivityLock
            lastFront = System.currentTimeMillis() to cpn
            A11yState.updateTopActivity(
                appId = cpn.packageName,
                activityId = cpn.className,
                scene = ActivityScene.TaskStack,
            )
        }

    override fun onTaskMovedToFront(taskId: Int): Unit = A11yState.withTopActivityLock {
        if (!RuleSettingsState.storeFlow.value.enableAutomator) return@withTopActivityLock
        val taskInfo = privilegeContextFlow.value?.topTask() ?: return@withTopActivityLock
        @Suppress("DEPRECATION")
        if (taskInfo.id != taskId) return@withTopActivityLock
        onTaskMovedToFrontCompat(taskInfo.topActivity)
    }

    override fun onTaskMovedToFront(taskInfo: ActivityManager.RunningTaskInfo) {
        if (AndroidTargetCompat.Q && taskInfo.toHidden.displayId != Display.DEFAULT_DISPLAY) {
            return
        }
        onTaskMovedToFrontCompat(taskInfo.topActivity)
    }
}
