package com.joker.defthand.core.automation.privilege

import android.os.Build
import android.app.ActivityManager
import android.app.IActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import priv.kit.core.binder.PrivilegeBinderWrapper

/**
 * 特权 ActivityManager。
 *
 * 用于读取任务栈顶界面与注册任务栈监听：这两个能力让规则引擎在无障碍事件之前
 * 就能知道顶层应用变化，是切应用判定的主要来源。
 *
 * @author Joker.X
 */
class CompatActivityManager {

    /** 系统 Activity 管理 Binder。 */
    val value: IActivityManager = IActivityManager.Stub.asInterface(
        requireNotNull(PrivilegeBinderWrapper.fromSystemService(Context.ACTIVITY_SERVICE)) {
            "无法获取 activity 系统服务"
        },
    )

    /**
     * 读取任务栈。
     *
     * @param maxNum 最多返回的任务数
     * @return 任务列表
     * @author Joker.X
     */
    fun getTasks(maxNum: Int = 1): List<ActivityManager.RunningTaskInfo> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            value.getTasks(maxNum)
        } else {
            value.getTasks(maxNum, 0)
        }

    /**
     * 启动服务。
     *
     * @param intent 目标服务
     * @param requireForeground 是否要求前台服务
     * @param callingPackage 调用方包名，特权场景下使用 shell
     * @param callingFeatureId 调用方特性标识
     * @param userId 目标用户
     * @return 启动的服务组件
     * @author Joker.X
     */
    fun startService(
        intent: Intent,
        requireForeground: Boolean,
        callingPackage: String,
        callingFeatureId: String?,
        userId: Int = currentUserId,
    ): ComponentName? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        value.startService(
            null,
            intent,
            intent.type,
            requireForeground,
            callingPackage,
            callingFeatureId,
            userId,
        )
    } else {
        value.startService(
            null,
            intent,
            intent.type,
            requireForeground,
            callingPackage,
            userId,
        )
    }
}
